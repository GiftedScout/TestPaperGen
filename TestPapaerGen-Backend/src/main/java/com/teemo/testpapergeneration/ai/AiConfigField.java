package com.teemo.testpapergeneration.ai;

/**
 * AI 调用链上可配置参数的元数据。
 * <p>
 * 任务包 B 要求「运行时真正生效的每一个参数」都能在界面看到并修改，
 * 因此这里集中列出字段、分组、类型与约束，避免以后新增参数只能改配置文件。
 * 实际读写仍落在 {@link AiConfig} 上，本枚举只描述元数据。
 */
public enum AiConfigField {

    ENABLED("enabled", "启用 AI", "基础", "boolean",
            "关闭时使用 Mock 占位解析，不调用真实模型"),

    PROVIDER("provider", "提供商标识", "基础", "string",
            "当前仅支持 openai-compatible（任何兼容 OpenAI chat/completions 协议的服务）"),

    BASE_URL("baseUrl", "接口地址", "连接", "string",
            "OpenAI 兼容接口地址，需包含版本段，例如 https://api.deepseek.com/v1"),

    MODEL("model", "模型名称", "连接", "string",
            "服务商提供的模型名，可拉取模型列表后选择"),

    API_KEY("apiKey", "API Key", "连接", "secret",
            "只写后端内存与加密配置文件；界面脱敏回显，日志不记录"),

    TIMEOUT_MS("timeoutMs", "请求超时（毫秒）", "生成", "int",
            "连接与读取超时，允许 1000 - 120000"),

    MAX_TOKENS("maxTokens", "单次生成 token 上限", "生成", "int",
            "允许 1 - 32000；提示词要求 200 字以内，留余量防截断"),

    TEMPERATURE("temperature", "采样温度", "生成", "double",
            "允许 0 - 2；越低越稳定"),

    MAX_ANALYSIS_LENGTH("maxAnalysisLength", "解析长度上限（字符）", "生成", "int",
            "允许 100 - 20000；超过上限的返回不落库"),

    PROMPT_TEMPLATE("promptTemplate", "提示词模板", "提示词", "text",
            "占位符：{topicType} 题型、{topic} 题干、{answer} 答案");

    private final String key;
    private final String label;
    private final String group;
    private final String type;
    private final String description;

    AiConfigField(String key, String label, String group, String type, String description) {
        this.key = key;
        this.label = label;
        this.group = group;
        this.type = type;
        this.description = description;
    }

    public String getKey() {
        return key;
    }

    public String getLabel() {
        return label;
    }

    public String getGroup() {
        return group;
    }

    public String getType() {
        return type;
    }

    public String getDescription() {
        return description;
    }

    /** 是否为敏感字段（不回显明文、不写日志、变更历史只记「已更换」） */
    public boolean isSecret() {
        return "secret".equals(type);
    }

    public static AiConfigField findByKey(String key) {
        for (AiConfigField field : values()) {
            if (field.key.equals(key)) {
                return field;
            }
        }
        return null;
    }
}
