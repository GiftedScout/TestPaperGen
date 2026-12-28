package com.teemo.testpapergeneration.ai;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.teemo.testpapergeneration.entity.QuestionBank;
import com.teemo.testpapergeneration.mapper.QuestionBankMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * AI 参数治理服务（任务包 B2 / B3）。
 * <p>
 * 职责：
 * <ul>
 *   <li>维护运行时配置与磁盘持久化的双层状态，并标注每个参数的来源；</li>
 *   <li>保存时先落盘再确认成功，落盘失败回滚内存，绝不做「看起来保存成功」；</li>
 *   <li>支持单项/整页恢复默认，恢复后重启仍是默认值；</li>
 *   <li>记录变更历史（密钥只记「已更换」）；</li>
 *   <li>提示词按真实题目预览，渲染逻辑与正式调用共用 {@link PromptTemplate}。</li>
 * </ul>
 */
@Service
public class AiConfigService {

    private static final Logger log = LoggerFactory.getLogger(AiConfigService.class);

    private final AiConfig config;
    private final AiConfigStore store;
    private final QuestionBankMapper questionBankMapper;

    /** 启动基线：application.yml + 环境变量绑定后的值，作为「默认值」与来源判定依据 */
    private final Map<String, String> baseline = new LinkedHashMap<String, String>();

    /** 磁盘中显式保存过的字段（只有被管理员改过并落盘的项） */
    private final Map<String, String> diskValues = new LinkedHashMap<String, String>();

    /** 本次运行内被修改过的字段 */
    private final Set<String> runtimeTouched = new LinkedHashSet<String>();

    private volatile String diskUpdatedAt;

    @Autowired
    public AiConfigService(AiConfig config, AiConfigStore store, QuestionBankMapper questionBankMapper) {
        this.config = config;
        this.store = store;
        this.questionBankMapper = questionBankMapper;
    }

    /**
     * 启动初始化：先记录 yml+env 基线，再应用磁盘配置。
     * 磁盘损坏时 {@link AiConfigStore#load()} 返回 null，服务以降级方式继续启动。
     */
    @PostConstruct
    public void init() {
        for (AiConfigField field : AiConfigField.values()) {
            baseline.put(field.getKey(), read(field));
        }
        AiConfigStore.StoredConfig stored = store.load();
        if (stored != null) {
            for (Map.Entry<String, String> entry : stored.getValues().entrySet()) {
                AiConfigField field = AiConfigField.findByKey(entry.getKey());
                if (field == null || entry.getValue() == null) {
                    continue;
                }
                try {
                    String normalized = normalize(field, entry.getValue(), false);
                    write(field, normalized);
                    diskValues.put(field.getKey(), normalized);
                } catch (AiException e) {
                    log.warn("磁盘中的 AI 参数 {} 不合法，已忽略：{}", field.getKey(), e.getMessage());
                }
            }
            diskUpdatedAt = stored.getUpdatedAt();
        }
        log.info("AI 配置已加载：目录={}，来源={}", store.getDirectory(), sourceSummary());
        if (store.getLastWarning() != null) {
            log.warn(store.getLastWarning());
        }
    }

    // ---------- 查询 ----------

    /** 精简状态：登录用户可见，不含提示词全文与任何明文密钥 */
    public JSONObject status() {
        JSONObject json = new JSONObject();
        json.put("enabled", config.isEnabled());
        json.put("provider", config.getProvider());
        json.put("baseUrl", config.getBaseUrl());
        json.put("model", config.getModel());
        json.put("timeoutMs", config.getTimeoutMs());
        json.put("apiKeyConfigured", !isBlank(config.getApiKey()));
        json.put("apiKeyMasked", maskKey(config.getApiKey()));
        json.put("storage", storageSummary());
        return json;
    }

    /** 管理员视图：全部参数 + 来源 + 默认值 + 约束，不含明文密钥 */
    public JSONObject view() {
        JSONArray fields = new JSONArray();
        for (AiConfigField field : AiConfigField.values()) {
            fields.add(fieldView(field));
        }
        JSONObject json = new JSONObject();
        json.put("fields", fields);
        json.put("groups", groups());
        json.put("promptPlaceholders", PromptTemplate.PLACEHOLDERS);
        json.put("configDir", store.getDirectory());
        json.put("configFilePresent", store.exists());
        json.put("updatedAt", diskUpdatedAt);
        json.put("lastWarning", store.getLastWarning());
        json.put("storage", storageSummary());
        json.put("providers", new String[]{"openai-compatible"});
        json.put("apiKeyConfigured", !isBlank(config.getApiKey()));
        json.put("apiKeyMasked", maskKey(config.getApiKey()));
        json.put("enabled", config.isEnabled());
        json.put("baseUrl", config.getBaseUrl());
        json.put("model", config.getModel());
        json.put("timeoutMs", config.getTimeoutMs());
        json.put("defaultsVersion", 1);
        return json;
    }

    /** 变更历史（最新在前） */
    public JSONArray history() {
        List<AiChangeRecord> all = store.readHistory();
        JSONArray array = new JSONArray();
        for (int i = all.size() - 1; i >= 0; i--) {
            array.add(all.get(i));
        }
        return array;
    }

    /** 生效中的全部参数值（含明文密钥，仅供后端内部使用） */
    public Map<String, String> effectiveValues() {
        Map<String, String> values = new LinkedHashMap<String, String>();
        for (AiConfigField field : AiConfigField.values()) {
            values.put(field.getKey(), read(field));
        }
        return values;
    }

    /** 启动日志用：每个字段的生效来源摘要（密钥只显示是否配置） */
    public String sourceSummary() {
        StringBuilder sb = new StringBuilder();
        for (AiConfigField field : AiConfigField.values()) {
            if (sb.length() > 0) {
                sb.append("；");
            }
            sb.append(field.getKey()).append("=").append(sourceLabel(sourceOf(field)));
            if (field.isSecret()) {
                sb.append(!isBlank(config.getApiKey()) ? "(已配置)" : "(未配置)");
            }
        }
        return sb.toString();
    }

    // ---------- 修改 ----------

    /**
     * 更新若干参数并持久化。
     *
     * @param changes  key 为参数字段名，value 为空字符串表示保持原值
     * @param operator 操作者用户名
     */
    public synchronized JSONObject update(Map<String, String> changes, String operator) throws AiException {
        if (changes == null || changes.isEmpty()) {
            return view();
        }
        Map<String, String> oldValues = effectiveValues();
        Map<String, String> next = new LinkedHashMap<String, String>(oldValues);
        List<AiConfigField> touched = new ArrayList<AiConfigField>();

        for (Map.Entry<String, String> entry : changes.entrySet()) {
            AiConfigField field = AiConfigField.findByKey(entry.getKey());
            if (field == null) {
                continue;
            }
            String normalized = normalize(field, entry.getValue(), true);
            if (normalized == null) {
                continue;
            }
            next.put(field.getKey(), normalized);
            touched.add(field);
        }
        if (touched.isEmpty()) {
            return view();
        }
        validateCombination(next);

        // 只把本次实际改动的项写入磁盘，未改动项继续沿用原来源
        Map<String, String> nextDisk = new LinkedHashMap<String, String>(diskValues);
        List<AiChangeRecord.Item> items = new ArrayList<AiChangeRecord.Item>();
        for (AiConfigField field : touched) {
            String oldValue = oldValues.get(field.getKey());
            String newValue = next.get(field.getKey());
            if (oldValue == null ? newValue == null : oldValue.equals(newValue)) {
                continue;
            }
            nextDisk.put(field.getKey(), newValue);
            if (field.isSecret()) {
                items.add(new AiChangeRecord.Item(field.getKey(), field.getLabel(),
                        isBlank(oldValue) ? "未配置" : "已更换", "已更换"));
            } else {
                items.add(new AiChangeRecord.Item(field.getKey(), field.getLabel(),
                        safeText(oldValue), safeText(newValue)));
            }
        }
        if (items.isEmpty()) {
            return view();
        }

        Map<String, String> memoryBackup = effectiveValues();
        Map<String, String> diskBackup = new LinkedHashMap<String, String>(diskValues);
        apply(next);
        try {
            store.save(nextDisk);
        } catch (AiConfigStoreException e) {
            apply(memoryBackup);
            throw new AiException(AiException.Category.CONFIG, e.getMessage(), e);
        }
        diskValues.clear();
        diskValues.putAll(nextDisk);
        for (AiConfigField field : touched) {
            runtimeTouched.add(field.getKey());
        }
        diskUpdatedAt = nowText();
        record(operator, "update", items);
        return view();
    }

    /**
     * 恢复默认（application.yml + 环境变量基线）。
     *
     * @param keys  要恢复的字段；all=true 时忽略
     * @param all   是否整页恢复
     * @param operator 操作者
     */
    public synchronized JSONObject reset(List<String> keys, boolean all, String operator) throws AiException {
        List<AiConfigField> targets = new ArrayList<AiConfigField>();
        if (all) {
            for (AiConfigField field : AiConfigField.values()) {
                targets.add(field);
            }
        } else if (keys != null) {
            for (String key : keys) {
                AiConfigField field = AiConfigField.findByKey(key);
                if (field != null) {
                    targets.add(field);
                }
            }
        }
        if (targets.isEmpty()) {
            throw new AiException(AiException.Category.CONFIG, "请指定要恢复默认的参数");
        }

        Map<String, String> oldValues = effectiveValues();
        Map<String, String> next = new LinkedHashMap<String, String>(oldValues);
        List<AiChangeRecord.Item> items = new ArrayList<AiChangeRecord.Item>();
        Map<String, String> nextDisk = new LinkedHashMap<String, String>(diskValues);
        for (AiConfigField field : targets) {
            String oldValue = oldValues.get(field.getKey());
            String defaultValue = baseline.get(field.getKey());
            next.put(field.getKey(), defaultValue);
            nextDisk.remove(field.getKey());
            if (field.isSecret()) {
                items.add(new AiChangeRecord.Item(field.getKey(), field.getLabel(),
                        isBlank(oldValue) ? "未配置" : "已更换", isBlank(defaultValue) ? "未配置" : "已更换"));
            } else {
                items.add(new AiChangeRecord.Item(field.getKey(), field.getLabel(),
                        safeText(oldValue), safeText(defaultValue)));
            }
        }
        validateCombination(next);

        Map<String, String> memoryBackup = effectiveValues();
        apply(next);
        try {
            if (nextDisk.isEmpty()) {
                store.clear();
            } else {
                store.save(nextDisk);
            }
        } catch (AiConfigStoreException e) {
            apply(memoryBackup);
            throw new AiException(AiException.Category.CONFIG, e.getMessage(), e);
        }
        diskValues.clear();
        diskValues.putAll(nextDisk);
        // 恢复默认是「回到基线」，来源应回落为配置文件/环境变量，而不是继续标记运行内修改
        for (AiConfigField field : targets) {
            runtimeTouched.remove(field.getKey());
        }
        diskUpdatedAt = nextDisk.isEmpty() ? null : nowText();
        record(operator, all ? "reset-all" : "reset", items);
        return view();
    }

    // ---------- 提示词 ----------

    /**
     * 用真实题目预览提示词最终文本。
     * 不传 questionId 时取题库第一题作为样例。
     */
    public JSONObject previewPrompt(String template, Integer questionId) throws AiException {
        String current = isBlank(template) ? config.getPromptTemplate() : template;
        JSONObject result = new JSONObject();
        result.put("template", current);
        result.put("placeholders", PromptTemplate.extract(current));
        result.put("unknownPlaceholders", PromptTemplate.unknownPlaceholders(current));

        QuestionBank question = questionId == null ? questionBankMapper.getAnyQuestion() : loadQuestion(questionId);
        if (question == null) {
            result.put("rendered", PromptTemplate.render(current, null));
            result.put("question", null);
            result.put("notice", "题库为空，已用空题目渲染；占位符会替换为空字符串");
            return result;
        }
        JSONObject q = new JSONObject();
        q.put("id", question.getId());
        q.put("topicType", question.getTopic_type());
        q.put("topic", question.getTopic());
        q.put("answer", question.getAnswer());
        result.put("question", q);
        result.put("rendered", PromptTemplate.render(current, question));
        return result;
    }

    // ---------- 内部 ----------

    private QuestionBank loadQuestion(Integer questionId) throws AiException {
        List<QuestionBank> list = questionBankMapper.getQuestionBankById(questionId);
        if (list == null || list.isEmpty()) {
            throw new AiException(AiException.Category.CONFIG, "题目不存在，id=" + questionId);
        }
        return list.get(0);
    }

    private String read(AiConfigField field) {
        switch (field) {
            case ENABLED:
                return String.valueOf(config.isEnabled());
            case PROVIDER:
                return safeText(config.getProvider());
            case BASE_URL:
                return safeText(config.getBaseUrl());
            case MODEL:
                return safeText(config.getModel());
            case API_KEY:
                return safeText(config.getApiKey());
            case TIMEOUT_MS:
                return String.valueOf(config.getTimeoutMs());
            case MAX_TOKENS:
                return String.valueOf(config.getMaxTokens());
            case TEMPERATURE:
                return String.valueOf(config.getTemperature());
            case MAX_ANALYSIS_LENGTH:
                return String.valueOf(config.getMaxAnalysisLength());
            case PROMPT_TEMPLATE:
                return safeText(config.getPromptTemplate());
            default:
                return "";
        }
    }

    private void write(AiConfigField field, String value) {
        switch (field) {
            case ENABLED:
                config.setEnabled(Boolean.parseBoolean(value));
                break;
            case PROVIDER:
                config.setProvider(value);
                break;
            case BASE_URL:
                config.setBaseUrl(value);
                break;
            case MODEL:
                config.setModel(value);
                break;
            case API_KEY:
                config.setApiKey(value == null ? "" : value);
                break;
            case TIMEOUT_MS:
                config.setTimeoutMs(Long.parseLong(value.trim()));
                break;
            case MAX_TOKENS:
                config.setMaxTokens(Integer.parseInt(value.trim()));
                break;
            case TEMPERATURE:
                config.setTemperature(Double.parseDouble(value.trim()));
                break;
            case MAX_ANALYSIS_LENGTH:
                config.setMaxAnalysisLength(Integer.parseInt(value.trim()));
                break;
            case PROMPT_TEMPLATE:
                config.setPromptTemplate(value);
                break;
            default:
                break;
        }
    }

    private void apply(Map<String, String> values) {
        for (AiConfigField field : AiConfigField.values()) {
            String value = values.get(field.getKey());
            if (value != null) {
                write(field, value);
            }
        }
    }

    /**
     * 校验并归一化单个参数。
     *
     * @param allowBlank true 时空字符串返回 null 表示「保持原值」
     */
    private String normalize(AiConfigField field, String raw, boolean allowBlank) throws AiException {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            if (allowBlank) {
                return null;
            }
            if (field.isSecret()) {
                return "";
            }
            throw new AiException(AiException.Category.CONFIG, field.getLabel() + "不能为空");
        }
        switch (field) {
            case ENABLED:
                if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
                    throw new AiException(AiException.Category.CONFIG, "启用开关只能是 true 或 false");
                }
                return String.valueOf(Boolean.parseBoolean(value));
            case PROVIDER:
                if (!"openai-compatible".equals(value)) {
                    throw new AiException(AiException.Category.CONFIG,
                            "当前仅支持 openai-compatible 提供商标识");
                }
                return value;
            case BASE_URL:
                if (!value.matches("^https?://.+")) {
                    throw new AiException(AiException.Category.CONFIG, "接口地址必须以 http:// 或 https:// 开头");
                }
                return trimTrailingSlash(value);
            case MODEL:
                return value;
            case API_KEY:
                return raw == null ? "" : raw.trim();
            case TIMEOUT_MS:
                return String.valueOf(parseIntInRange(field, value, 1000, 120000));
            case MAX_TOKENS:
                return String.valueOf(parseIntInRange(field, value, 1, 32000));
            case TEMPERATURE:
                return String.valueOf(parseDoubleInRange(field, value, 0D, 2D));
            case MAX_ANALYSIS_LENGTH:
                return String.valueOf(parseIntInRange(field, value, 100, 20000));
            case PROMPT_TEMPLATE:
                String template = raw == null ? "" : raw.trim();
                List<String> unknown = PromptTemplate.unknownPlaceholders(template);
                if (!unknown.isEmpty()) {
                    throw new AiException(AiException.Category.CONFIG,
                            "提示词包含不支持的占位符：" + unknown + "；可用占位符：" + PromptTemplate.PLACEHOLDERS);
                }
                if (!template.contains("{topic}")) {
                    throw new AiException(AiException.Category.CONFIG, "提示词必须包含 {topic} 占位符");
                }
                return template;
            default:
                return value;
        }
    }

    /** 组合约束：启用 AI 时密钥与模型必须有值 */
    private void validateCombination(Map<String, String> values) throws AiException {
        if (!Boolean.parseBoolean(values.get("enabled"))) {
            return;
        }
        if (isBlank(values.get("apiKey"))) {
            throw new AiException(AiException.Category.CONFIG, "启用 AI 前请先填写 API Key");
        }
        if (isBlank(values.get("model"))) {
            throw new AiException(AiException.Category.CONFIG, "启用 AI 时模型名称不能为空");
        }
    }

    private JSONObject fieldView(AiConfigField field) {
        String value = read(field);
        String source = sourceOf(field);
        JSONObject item = new JSONObject();
        item.put("key", field.getKey());
        item.put("label", field.getLabel());
        item.put("group", field.getGroup());
        item.put("type", field.getType());
        item.put("description", field.getDescription());
        item.put("value", field.isSecret() ? "" : value);
        item.put("displayValue", field.isSecret() ? maskKey(value) : value);
        item.put("defaultValue", field.isSecret() ? maskKey(baseline.get(field.getKey()))
                : safeText(baseline.get(field.getKey())));
        item.put("source", source);
        item.put("sourceLabel", sourceLabel(source));
        item.put("persisted", diskValues.containsKey(field.getKey()));
        item.put("overridden", "runtime".equals(source) || "disk".equals(source) || "env".equals(source));
        item.put("editable", true);
        item.put("secret", field.isSecret());
        if ("text".equals(field.getType())) {
            item.put("placeholders", PromptTemplate.PLACEHOLDERS);
        }
        return item;
    }

    private JSONArray groups() {
        JSONArray array = new JSONArray();
        for (AiConfigField field : AiConfigField.values()) {
            String group = field.getGroup();
            if (!array.contains(group)) {
                array.add(group);
            }
        }
        return array;
    }

    /** 来源判定：运行内修改 &gt; 磁盘 &gt; 环境变量 &gt; 配置文件 */
    private String sourceOf(AiConfigField field) {
        if (runtimeTouched.contains(field.getKey())) {
            return "runtime";
        }
        if (diskValues.containsKey(field.getKey())) {
            return "disk";
        }
        if (envValue(field) != null) {
            return "env";
        }
        return "config";
    }

    private String envValue(AiConfigField field) {
        String name = "AI_" + camelToSnake(field.getKey());
        String value = System.getenv(name);
        return value == null ? null : value;
    }

    private String sourceLabel(String source) {
        if ("runtime".equals(source)) {
            return "本次运行内修改";
        }
        if ("disk".equals(source)) {
            return "磁盘持久化";
        }
        if ("env".equals(source)) {
            return "环境变量";
        }
        return "配置文件";
    }

    private JSONObject storageSummary() {
        JSONObject json = new JSONObject();
        json.put("dir", store.getDirectory());
        json.put("filePresent", store.exists());
        json.put("encrypted", true);
        json.put("updatedAt", diskUpdatedAt);
        return json;
    }

    private void record(String operator, String action, List<AiChangeRecord.Item> items) {
        if (items.isEmpty()) {
            return;
        }
        AiChangeRecord record = new AiChangeRecord();
        record.setTime(nowText());
        record.setOperator(isBlank(operator) ? "unknown" : operator);
        record.setAction(action);
        record.setChanges(items);
        store.appendHistory(java.util.Collections.singletonList(record));
    }

    private int parseIntInRange(AiConfigField field, String value, int min, int max) throws AiException {
        int parsed;
        try {
            parsed = Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new AiException(AiException.Category.CONFIG, field.getLabel() + "必须是整数");
        }
        if (parsed < min || parsed > max) {
            throw new AiException(AiException.Category.CONFIG,
                    field.getLabel() + "必须在 " + min + " - " + max + " 之间");
        }
        return parsed;
    }

    private double parseDoubleInRange(AiConfigField field, String value, double min, double max) throws AiException {
        double parsed;
        try {
            parsed = Double.parseDouble(value);
        } catch (NumberFormatException e) {
            throw new AiException(AiException.Category.CONFIG, field.getLabel() + "必须是数字");
        }
        if (parsed < min || parsed > max) {
            throw new AiException(AiException.Category.CONFIG,
                    field.getLabel() + "必须在 " + min + " - " + max + " 之间");
        }
        return parsed;
    }

    private String trimTrailingSlash(String value) {
        String result = value;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    private String camelToSnake(String name) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isUpperCase(c)) {
                sb.append('_');
            }
            sb.append(Character.toUpperCase(c));
        }
        return sb.toString();
    }

    /** 脱敏展示：sk-****abcd；短串一律 **** */
    public static String maskKey(String key) {
        if (isBlank(key)) {
            return "";
        }
        String k = key.trim();
        if (k.length() <= 8) {
            return "****";
        }
        return k.substring(0, 3) + "****" + k.substring(k.length() - 4);
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private String safeText(String s) {
        return s == null ? "" : s;
    }

    private String nowText() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
    }
}
