package com.teemo.testpapergeneration.ai;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.teemo.testpapergeneration.entity.QuestionBank;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

/**
 * OpenAI 兼容协议的大模型客户端。
 * <p>
 * 请求：POST {baseUrl}/chat/completions，Authorization: Bearer {apiKey}
 * 响应：解析 choices[0].message.content
 * 超时：连接与读取均使用 {@link AiConfig#getTimeoutMs()}（需求约束 15s）
 */
@Component
public class OpenAiCompatibleClient implements AiClient {

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleClient.class);

    /** 单次解析最多尝试次数：兼容中转网关偶发返回空内容 */
    private static final int MAX_ATTEMPTS = 3;

    private final AiConfig aiConfig;

    @Autowired
    public OpenAiCompatibleClient(AiConfig aiConfig) {
        this.aiConfig = aiConfig;
    }

    /**
     * 每次调用按当前生效的超时参数构造 RestTemplate，
     * 保证管理员修改超时后无需重启即可生效（任务包 B2 的「保存即生效」）。
     */
    private RestTemplate restTemplate() {
        int timeout = (int) Math.max(1000L, Math.min(120000L, aiConfig.getTimeoutMs()));
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeout);
        factory.setReadTimeout(timeout);
        return new RestTemplate(factory);
    }

    @Override
    public String generateAnalysis(QuestionBank question) throws AiException {
        if (aiConfig.getApiKey() == null || aiConfig.getApiKey().trim().isEmpty()) {
            throw new AiException(AiException.Category.CONFIG,
                    "AI 接口未配置 apiKey，请在「AI 配置」页填写或通过环境变量 AI_API_KEY 注入");
        }
        AiException lastError = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return requestAnalysis(question);
            } catch (AiException e) {
                lastError = e;
                log.warn("AI 解析生成失败（第 {}/{} 次，{}）：{}", attempt, MAX_ATTEMPTS,
                        e.getCategory(), e.getMessage());
                // 鉴权/地址类错误重试无意义，直接返回
                if (!retryable(e.getCategory()) || attempt == MAX_ATTEMPTS) {
                    break;
                }
                sleepQuietly(500L * attempt);
            }
        }
        throw lastError;
    }

    @Override
    public String suggestAnswer(QuestionBank question) throws AiException {
        if (aiConfig.getApiKey() == null || aiConfig.getApiKey().trim().isEmpty()) {
            throw new AiException(AiException.Category.CONFIG, "AI 接口未配置 apiKey，无法执行答案反推");
        }
        JSONObject body = new JSONObject();
        body.put("model", aiConfig.getModel());
        body.put("temperature", 0);
        body.put("max_tokens", 200);
        JSONArray messages = new JSONArray();
        JSONObject systemMessage = new JSONObject();
        systemMessage.put("role", "system");
        systemMessage.put("content", "你是一名严谨的高校教师，只输出符合要求的 JSON，不要输出任何解释或 Markdown 标记。");
        JSONObject userMessage = new JSONObject();
        userMessage.put("role", "user");
        userMessage.put("content", buildSuggestPrompt(question));
        messages.add(systemMessage);
        messages.add(userMessage);
        body.put("messages", messages);

        String responseBody = post(aiConfig.getBaseUrl(), aiConfig.getApiKey(),
                "/chat/completions", body.toJSONString());
        try {
            JSONObject json = JSONObject.parseObject(responseBody);
            JSONArray choices = json.getJSONArray("choices");
            if (choices == null || choices.isEmpty()) {
                throw new AiException("大模型返回格式异常：缺少 choices 字段");
            }
            JSONObject message = choices.getJSONObject(0).getJSONObject("message");
            String content = message == null ? null : message.getString("content");
            if (content == null || content.trim().isEmpty()) {
                throw new AiException("大模型返回内容为空，无法得到建议答案");
            }
            return content.trim();
        } catch (AiException e) {
            throw e;
        } catch (Exception e) {
            throw new AiException("大模型返回格式解析失败：" + e.getMessage(), e);
        }
    }

    private String buildSuggestPrompt(QuestionBank question) {
        return "请为下面题目反推标准答案。"
                + "题型：" + nullToEmpty(question.getTopic_type()) + "；"
                + "题干：" + nullToEmpty(question.getTopic()) + "；"
                + "现有答案（可能是占位符 AAAA，不可作为依据）：" + nullToEmpty(question.getAnswer()) + "。"
                + "输出要求：只输出 JSON，格式为 {\"answer\":\"...\",\"confidence\":0.0}；"
                + "选择题 answer 只能是选项字母（如 A 或 ABD）；判断题只能是“对”或“错”；"
                + "填空题按空位顺序作答，多空用 | 分隔；confidence 为 0 到 1 之间的小数，表示你的把握程度。";
    }

    /** 一次完整的模型调用：构造请求 -> 发送 -> 解析 choices[0].message.content */
    private String requestAnalysis(QuestionBank question) throws AiException {
        // 1、构造请求体
        JSONObject body = new JSONObject();
        body.put("model", aiConfig.getModel());
        body.put("temperature", aiConfig.getTemperature());
        body.put("max_tokens", aiConfig.getMaxTokens());
        JSONArray messages = new JSONArray();
        JSONObject systemMessage = new JSONObject();
        systemMessage.put("role", "system");
        systemMessage.put("content", "你是一名严谨的高校教师，擅长编写简明准确的试题解析。");
        JSONObject userMessage = new JSONObject();
        userMessage.put("role", "user");
        userMessage.put("content", buildPrompt(question));
        messages.add(systemMessage);
        messages.add(userMessage);
        body.put("messages", messages);

        // 2、发送请求
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(aiConfig.getApiKey());
        HttpEntity<String> entity = new HttpEntity<String>(body.toJSONString(), headers);
        String responseBody;
        try {
            responseBody = restTemplate().postForObject(
                    aiConfig.getBaseUrl() + "/chat/completions", entity, String.class);
        } catch (HttpStatusCodeException e) {
            throw httpError(e.getStatusCode().value(), e.getResponseBodyAsString());
        } catch (RestClientException e) {
            throw networkError("大模型接口调用", e);
        }

        // 3、解析响应，格式不稳定时抛出 AiException，由上层给出友好提示
        try {
            JSONObject json = JSONObject.parseObject(responseBody);
            JSONArray choices = json.getJSONArray("choices");
            if (choices == null || choices.isEmpty()) {
                throw new AiException("大模型返回格式异常：缺少 choices 字段");
            }
            JSONObject choice = choices.getJSONObject(0);
            String content = choice.getJSONObject("message") == null ? null
                    : choice.getJSONObject("message").getString("content");
            String finishReason = choice.getString("finish_reason");
            if (content == null || content.trim().isEmpty()) {
                throw new AiException(AiException.Category.EMPTY,
                        "大模型返回内容为空（finish_reason=" + finishReason
                                + "），可能是网关限流或模型不支持该请求，请重试或更换模型。原始响应："
                                + brief(responseBody));
            }
            return content.trim();
        } catch (AiException e) {
            throw e;
        } catch (Exception e) {
            throw new AiException(AiException.Category.EMPTY, "大模型返回格式解析失败：" + e.getMessage(), e);
        }
    }

    /** 按配置模板填充提示词；渲染逻辑与配置页预览共用 {@link PromptTemplate} */
    private String buildPrompt(QuestionBank question) {
        return PromptTemplate.render(aiConfig.getPromptTemplate(), question);
    }

    /**
     * 连通性测试：发一次最小 chat 请求（max_tokens=1），验证地址、密钥、模型三者可用。
     * 与正式生成共用同一个 RestTemplate 超时约束（15s）。
     */
    public String ping(String baseUrl, String apiKey, String model) throws AiException {
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 1);
        body.put("temperature", 0);
        JSONArray messages = new JSONArray();
        JSONObject userMessage = new JSONObject();
        userMessage.put("role", "user");
        userMessage.put("content", "ping");
        messages.add(userMessage);
        body.put("messages", messages);

        String responseBody = post(baseUrl, apiKey, "/chat/completions", body.toJSONString());
        try {
            JSONObject json = JSONObject.parseObject(responseBody);
            JSONArray choices = json.getJSONArray("choices");
            if (choices == null || choices.isEmpty()) {
                return "connected";
            }
            String content = choices.getJSONObject(0).getJSONObject("message").getString("content");
            return content == null ? "connected" : content;
        } catch (Exception e) {
            return "connected";
        }
    }

    /**
     * 拉取模型列表（GET {baseUrl}/models），返回 [{id, ownedBy}]。
     */
    public JSONArray listModels(String baseUrl, String apiKey) throws AiException {
        String url = trimTrailingSlash(baseUrl) + "/models";
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(apiKey);
        String responseBody;
        try {
            responseBody = restTemplate().exchange(url, HttpMethod.GET,
                    new HttpEntity<Void>(headers), String.class).getBody();
        } catch (HttpStatusCodeException e) {
            throw httpError(e.getStatusCode().value(), e.getResponseBodyAsString());
        } catch (RestClientException e) {
            throw networkError("连接模型服务", e);
        }

        JSONArray result = new JSONArray();
        try {
            JSONObject json = JSONObject.parseObject(responseBody);
            JSONArray data = json.getJSONArray("data");
            if (data != null) {
                for (int i = 0; i < data.size(); i++) {
                    JSONObject item = data.getJSONObject(i);
                    JSONObject model = new JSONObject();
                    model.put("id", item.getString("id"));
                    model.put("ownedBy", item.getString("owned_by"));
                    result.add(model);
                }
            }
        } catch (Exception e) {
            throw new AiException("模型列表解析失败：" + e.getMessage(), e);
        }
        return result;
    }

    private String post(String baseUrl, String apiKey, String path, String body) throws AiException {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(apiKey);
        HttpEntity<String> entity = new HttpEntity<String>(body, headers);
        try {
            return restTemplate().postForObject(trimTrailingSlash(baseUrl) + path, entity, String.class);
        } catch (HttpStatusCodeException e) {
            throw httpError(e.getStatusCode().value(), e.getResponseBodyAsString());
        } catch (RestClientException e) {
            throw networkError("接口调用", e);
        }
    }

    /** 把常见 HTTP 状态转成可区分、可执行的中文结论，原文附后便于排查 */
    private AiException httpError(int status, String body) {
        String hint;
        AiException.Category category;
        if (status == 401) {
            hint = "API Key 无效或未授权";
            category = AiException.Category.AUTH;
        } else if (status == 403) {
            hint = "无访问权限，请检查密钥权限或 IP 白名单";
            category = AiException.Category.AUTH;
        } else if (status == 404) {
            hint = "接口地址不存在，请确认 baseUrl 是否包含 /v1";
            category = AiException.Category.NOT_FOUND;
        } else if (status == 429) {
            hint = "请求过于频繁或额度不足";
            category = AiException.Category.RATE_LIMIT;
        } else if (status >= 500) {
            hint = "模型服务端异常";
            category = AiException.Category.SERVER;
        } else {
            hint = "接口返回错误";
            category = AiException.Category.UNKNOWN;
        }
        String detail = brief(body);
        String message = detail.isEmpty() ? hint + "（HTTP " + status + "）"
                : hint + "（HTTP " + status + "）：" + detail;
        return new AiException(category, message, null);
    }

    /** 区分读超时与一般网络不可达，便于界面给出不同结论 */
    private AiException networkError(String action, RestClientException e) {
        Throwable cause = e;
        while (cause != null) {
            if (cause instanceof java.net.SocketTimeoutException) {
                return new AiException(AiException.Category.TIMEOUT,
                        action + "超时：服务在 " + aiConfig.getTimeoutMs()
                                + "ms 内未响应，请检查网络或增大超时时间", e);
            }
            cause = cause.getCause();
        }
        return new AiException(AiException.Category.NETWORK,
                action + "失败（网络不可达或连接被拒绝）：" + e.getMessage(), e);
    }

    private String trimTrailingSlash(String s) {
        if (s == null) {
            return "";
        }
        String t = s.trim();
        while (t.endsWith("/")) {
            t = t.substring(0, t.length() - 1);
        }
        return t;
    }

    /** 截断错误响应，避免前端出现超长堆栈 */
    private String brief(String s) {
        if (s == null) {
            return "";
        }
        String t = s.replaceAll("\\s+", " ").trim();
        return t.length() > 200 ? t.substring(0, 200) + "..." : t;
    }

    private String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    /** 鉴权失败、地址错误、配置缺失重试没有意义；空返回、限流、5xx、网络抖动值得重试 */
    private boolean retryable(AiException.Category category) {
        return category != AiException.Category.AUTH
                && category != AiException.Category.NOT_FOUND
                && category != AiException.Category.CONFIG;
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
