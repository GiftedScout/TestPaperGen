package com.teemo.testpapergeneration.ai;

import com.alibaba.fastjson.JSONObject;
import com.teemo.testpapergeneration.entity.QuestionBank;
import org.springframework.beans.BeanWrapperImpl;
import java.net.URI;
import java.util.*;
import java.util.regex.*;

/** The UI schema, validation and persistence all use this single field registry. */
public final class AiSettingsSchema {
    public static final List<String> KEYS = Collections.unmodifiableList(Arrays.asList(
        "enabled", "provider", "baseUrl", "model", "apiKey", "timeoutMs", "maxTokens",
        "temperature", "maxAnalysisLength", "promptTemplate", "systemPrompt", "maxAttempts"));
    public static final List<String> PLACEHOLDERS = Arrays.asList("topicType", "topic", "answer");
    private AiSettingsSchema() {}

    public static JSONObject values(AiConfig config) {
        JSONObject result = new JSONObject(true);
        BeanWrapperImpl bean = new BeanWrapperImpl(config);
        for (String key : KEYS) result.put(key, bean.getPropertyValue(key));
        return result;
    }

    public static AiConfig apply(AiConfig base, JSONObject patch) throws AiException {
        AiConfig next = base.snapshot();
        BeanWrapperImpl bean = new BeanWrapperImpl(next);
        for (String key : patch.keySet()) {
            if (!KEYS.contains(key)) throw new AiException("未知配置字段：" + key);
            Object value = patch.get(key);
            if (value == null) throw new AiException(key + "：值不能为空");
            // Backward-compatible blank credential/address/model means keep current value.
            if (Arrays.asList("apiKey", "baseUrl", "model").contains(key) && value.toString().trim().isEmpty()) continue;
            try { bean.setPropertyValue(key, value); }
            catch (Exception e) { throw new AiException(key + "：参数格式错误"); }
        }
        validate(next);
        return next;
    }

    public static void validate(AiConfig c) throws AiException {
        validateUrl(c.getBaseUrl());
        if (!"openai-compatible".equals(c.getProvider())) throw new AiException("provider：仅支持 openai-compatible");
        if (c.getModel() == null || c.getModel().trim().isEmpty()) throw new AiException("model：模型名不能为空");
        range("timeoutMs", c.getTimeoutMs(), 100, 120000);
        range("maxTokens", c.getMaxTokens(), 1, 32768);
        range("temperature", c.getTemperature(), 0, 2);
        range("maxAnalysisLength", c.getMaxAnalysisLength(), 1, 100000);
        range("maxAttempts", c.getMaxAttempts(), 1, 5);
        if (c.isEnabled() && c.getApiKey().trim().isEmpty()) throw new AiException("apiKey：启用 AI 前请先填写密钥");
        if (c.getSystemPrompt() == null || c.getSystemPrompt().trim().isEmpty() || c.getSystemPrompt().length() > 10000)
            throw new AiException("systemPrompt：请输入 1–10000 字符");
        validatePrompt(c.getPromptTemplate());
    }

    public static void validateUrl(String value) throws AiException {
        try {
            URI uri = new URI(value);
            if (!("https".equals(uri.getScheme()) || "http".equals(uri.getScheme())) || uri.getHost() == null
                    || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null) throw new Exception();
        } catch (Exception e) { throw new AiException("baseUrl：请输入 http/https 地址，不含凭据、查询参数或片段"); }
    }

    private static void range(String key, double value, double min, double max) throws AiException {
        if (!Double.isFinite(value) || value < min || value > max) throw new AiException(key + "：允许范围 " + min + "–" + max);
    }

    public static void validatePrompt(String template) throws AiException {
        if (template == null || template.trim().isEmpty() || template.length() > 20000)
            throw new AiException("promptTemplate：请输入 1–20000 字符");
        Matcher m = Pattern.compile("\\{([^{}]+)\\}").matcher(template);
        while (m.find()) if (!PLACEHOLDERS.contains(m.group(1))) throw new AiException("promptTemplate：占位符仅支持 " + PLACEHOLDERS);
    }

    public static String prompt(String template, QuestionBank question) throws AiException {
        validatePrompt(template);
        Map<String, String> values = new HashMap<>();
        values.put("topicType", question.getTopic_type()); values.put("topic", question.getTopic()); values.put("answer", question.getAnswer());
        Matcher m = Pattern.compile("\\{(topicType|topic|answer)\\}").matcher(template);
        StringBuffer output = new StringBuffer();
        while (m.find()) m.appendReplacement(output, Matcher.quoteReplacement(Optional.ofNullable(values.get(m.group(1))).orElse("")));
        m.appendTail(output);
        return output.toString();
    }

    public static String propertyName(String key) { return "ai." + key.replaceAll("([A-Z])", "-$1").toLowerCase(Locale.ROOT); }
}
