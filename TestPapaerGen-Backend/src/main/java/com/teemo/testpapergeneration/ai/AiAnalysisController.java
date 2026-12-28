package com.teemo.testpapergeneration.ai;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.teemo.testpapergeneration.entity.QuestionBank;
import com.teemo.testpapergeneration.utils.MyJsonResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpSession;
import java.util.ArrayList;
import java.util.List;

/**
 * AI 解析模块接口。
 * <p>
 * 全部接口位于登录拦截范围内（未登录不可访问），符合安全性需求。
 * 统一返回 {code, msg, data} 的 JSON 对象（application/json），
 * 避免 text/plain 与浏览器 Accept: application/json 冲突导致的 406。
 * <p>
 * 配置治理接口（/config、/config/reset、/config/history、/prompt/preview、/test、/models）
 * 仅管理员可调用，非管理员返回 code=403（任务包 B2 的安全底线）。
 * 详细说明见 docs/05-接口文档.md。
 */
@RestController
@RequestMapping(value = "/aiAnalysis", produces = MediaType.APPLICATION_JSON_VALUE)
public class AiAnalysisController {

    private final AiAnalysisService aiAnalysisService;

    @Autowired
    public AiAnalysisController(AiAnalysisService aiAnalysisService) {
        this.aiAnalysisService = aiAnalysisService;
    }

    /**
     * 生成并保存单题解析。
     * POST /aiAnalysis/generate   body: {"questionId": 1}
     */
    @PostMapping(value = "/generate")
    public JSONObject generate(@RequestBody String payload) {
        try {
            JSONObject json = JSONObject.parseObject(payload);
            Integer questionId = json.getInteger("questionId");
            QuestionBank question = aiAnalysisService.generateAndSave(questionId);
            return ok(MyJsonResponse.default_200_response, question);
        } catch (AiException e) {
            return error(e.getMessage());
        } catch (Exception e) {
            return error("解析生成失败，请稍后重试");
        }
    }

    /**
     * 批量生成解析（顺序执行，单题失败不影响其他题）。
     * POST /aiAnalysis/batchGenerate   body: {"questionIds": [1, 2, 3]}
     */
    @PostMapping(value = "/batchGenerate")
    public JSONObject batchGenerate(@RequestBody String payload) {
        try {
            JSONObject json = JSONObject.parseObject(payload);
            JSONArray idArray = json.getJSONArray("questionIds");
            List<Integer> questionIds = new ArrayList<Integer>();
            if (idArray != null) {
                for (int i = 0; i < idArray.size(); i++) {
                    questionIds.add(idArray.getInteger(i));
                }
            }
            if (questionIds.isEmpty()) {
                return error("参数错误：questionIds 不能为空");
            }
            return ok(MyJsonResponse.default_200_response, aiAnalysisService.batchGenerate(questionIds));
        } catch (Exception e) {
            return error("批量解析生成失败，请稍后重试");
        }
    }

    /**
     * 查询单题解析。
     * GET /aiAnalysis/{id}
     */
    @GetMapping(value = "/{id}")
    public JSONObject getAnalysis(@PathVariable("id") Integer id) {
        try {
            return ok(MyJsonResponse.default_200_response, aiAnalysisService.getAnalysis(id));
        } catch (AiException e) {
            return error(e.getMessage());
        } catch (Exception e) {
            return error("查询失败，请稍后重试");
        }
    }

    /**
     * 手动修改解析。
     * PUT /aiAnalysis/{id}   body: {"analysis": "..."}
     */
    @PutMapping(value = "/{id}")
    public JSONObject updateAnalysis(@PathVariable("id") Integer id, @RequestBody String payload) {
        try {
            JSONObject json = JSONObject.parseObject(payload);
            Integer status = aiAnalysisService.updateAnalysis(id, json.getString("analysis"));
            JSONObject ret = new JSONObject();
            ret.put("updateStatus", status);
            return ok(MyJsonResponse.default_200_response, ret);
        } catch (AiException e) {
            return error(e.getMessage());
        } catch (Exception e) {
            return error("保存失败，请稍后重试");
        }
    }

    /**
     * 查询模块运行状态（不返回 apiKey 明文，登录用户可见）。
     * GET /aiAnalysis/status
     */
    @GetMapping(value = "/status")
    public JSONObject status() {
        return ok(MyJsonResponse.default_200_response, aiAnalysisService.status());
    }

    /**
     * 管理员参数视图：调用链上全部参数、来源与默认值。
     * GET /aiAnalysis/config
     */
    @GetMapping(value = "/config")
    public JSONObject config(HttpSession session) {
        if (!isAdmin(session)) {
            return forbidden("仅管理员可查看 AI 参数");
        }
        return ok(MyJsonResponse.default_200_response, aiAnalysisService.configView());
    }

    /**
     * 管理员保存 AI 参数（全量字段），保存即生效并加密持久化。
     * POST /aiAnalysis/config
     * body: 任意 ai.* 字段，例如 {"enabled":true,"apiKey":"sk-...","temperature":0.3}
     */
    @PostMapping(value = "/config")
    public JSONObject saveConfig(@RequestBody(required = false) String payload, HttpSession session) {
        if (!isAdmin(session)) {
            return forbidden("仅管理员可配置 AI 参数");
        }
        try {
            JSONObject json = parseBody(payload);
            JSONObject view = aiAnalysisService.updateRuntimeConfig(json, operator(session));
            return ok("AI 配置已保存并立即生效（已加密持久化，重启后保持）", view);
        } catch (AiException e) {
            return error(e.getMessage());
        } catch (Exception e) {
            return error("配置保存失败，请检查参数格式");
        }
    }

    /**
     * 管理员恢复默认：单项或整页。
     * POST /aiAnalysis/config/reset
     * body: {"all": true} 或 {"keys": ["model", "temperature"]}
     */
    @PostMapping(value = "/config/reset")
    public JSONObject resetConfig(@RequestBody(required = false) String payload, HttpSession session) {
        if (!isAdmin(session)) {
            return forbidden("仅管理员可恢复 AI 参数默认值");
        }
        try {
            JSONObject json = parseBody(payload);
            boolean all = json.getBooleanValue("all");
            List<String> keys = new ArrayList<String>();
            JSONArray array = json.getJSONArray("keys");
            if (array != null) {
                for (int i = 0; i < array.size(); i++) {
                    keys.add(array.getString(i));
                }
            }
            JSONObject view = aiAnalysisService.resetConfig(keys, all, operator(session));
            return ok("已恢复默认值（重启后仍为默认）", view);
        } catch (AiException e) {
            return error(e.getMessage());
        } catch (Exception e) {
            return error("恢复默认失败，请稍后重试");
        }
    }

    /**
     * 管理员变更历史（密钥只记「已更换」）。
     * GET /aiAnalysis/config/history
     */
    @GetMapping(value = "/config/history")
    public JSONObject configHistory(HttpSession session) {
        if (!isAdmin(session)) {
            return forbidden("仅管理员可查看 AI 参数变更历史");
        }
        return ok(MyJsonResponse.default_200_response, aiAnalysisService.configHistory());
    }

    /**
     * 提示词预览：用真实题目渲染最终发给模型的文本。
     * POST /aiAnalysis/prompt/preview
     * body: {"promptTemplate": "...", "questionId": 1}，两者均可省略
     */
    @PostMapping(value = "/prompt/preview")
    public JSONObject previewPrompt(@RequestBody(required = false) String payload, HttpSession session) {
        if (!isAdmin(session)) {
            return forbidden("仅管理员可预览提示词");
        }
        try {
            JSONObject json = parseBody(payload);
            return ok(MyJsonResponse.default_200_response, aiAnalysisService.previewPrompt(
                    json.getString("promptTemplate"), json.getInteger("questionId")));
        } catch (AiException e) {
            return error(e.getMessage());
        } catch (Exception e) {
            return error("提示词预览失败，请稍后重试");
        }
    }

    /**
     * 连通性测试：不保存配置，用传入的地址/模型/密钥做一次最小请求。
     * POST /aiAnalysis/test   body: {"baseUrl":"...","model":"...","apiKey":"..."}
     * 返回 ok / category / error / suggestion，能区分密钥无效、地址不可达、限流等。
     */
    @PostMapping(value = "/test")
    public JSONObject testConnection(@RequestBody(required = false) String payload, HttpSession session) {
        if (!isAdmin(session)) {
            return forbidden("仅管理员可测试 AI 连接");
        }
        try {
            JSONObject json = parseBody(payload);
            return ok(MyJsonResponse.default_200_response, aiAnalysisService.testConnection(
                    json.getString("baseUrl"), json.getString("model"), json.getString("apiKey")));
        } catch (Exception e) {
            return error("连通性测试失败，请检查参数");
        }
    }

    /**
     * 拉取模型列表（OpenAI 兼容 /models）。
     * POST /aiAnalysis/models   body: {"baseUrl":"...","apiKey":"..."}
     */
    @PostMapping(value = "/models")
    public JSONObject listModels(@RequestBody(required = false) String payload, HttpSession session) {
        if (!isAdmin(session)) {
            return forbidden("仅管理员可拉取模型列表");
        }
        try {
            JSONObject json = parseBody(payload);
            return ok(MyJsonResponse.default_200_response,
                    aiAnalysisService.listModels(json.getString("baseUrl"), json.getString("apiKey")));
        } catch (AiException e) {
            return error(e.getMessage());
        } catch (Exception e) {
            return error("模型列表获取失败，请稍后重试");
        }
    }

    // ---------- 权限与响应构造 ----------

    private boolean isAdmin(HttpSession session) {
        Object role = session == null ? null : session.getAttribute("user_role");
        return role != null && "admin".equals(role.toString());
    }

    private String operator(HttpSession session) {
        Object username = session == null ? null : session.getAttribute("username");
        return username == null ? "unknown" : username.toString();
    }

    private JSONObject ok(String msg, Object data) {
        JSONObject json = new JSONObject();
        json.put("code", 200);
        json.put("msg", msg);
        json.put("data", data);
        return json;
    }

    private JSONObject error(String msg) {
        JSONObject json = new JSONObject();
        json.put("code", 500);
        json.put("msg", msg);
        json.put("data", null);
        return json;
    }

    private JSONObject forbidden(String msg) {
        JSONObject json = new JSONObject();
        json.put("code", 403);
        json.put("msg", msg);
        json.put("data", null);
        return json;
    }

    private JSONObject parseBody(String payload) {
        if (payload == null || payload.trim().isEmpty()) {
            return new JSONObject();
        }
        JSONObject json = JSONObject.parseObject(payload);
        if (json == null) {
            throw new IllegalArgumentException("请求体不是合法的 JSON 对象");
        }
        return json;
    }
}
