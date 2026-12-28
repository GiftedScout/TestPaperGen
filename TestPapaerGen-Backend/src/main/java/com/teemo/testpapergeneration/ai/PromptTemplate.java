package com.teemo.testpapergeneration.ai;

import com.teemo.testpapergeneration.entity.QuestionBank;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 提示词模板渲染。
 * <p>
 * 生成解析（{@link OpenAiCompatibleClient}）与配置页预览共用同一份渲染逻辑，
 * 保证"预览文本与实际发送给模型的一致"（任务包 B 的 B-4 验收项）。
 */
public final class PromptTemplate {

    /** 模板支持的占位符，必须与渲染逻辑、前端说明保持一致 */
    public static final List<String> PLACEHOLDERS =
            Arrays.asList("topicType", "topic", "answer");

    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{([a-zA-Z][a-zA-Z0-9]*)\\}");

    private PromptTemplate() {
    }

    /** 渲染模板：替换已知占位符，未知占位符原样保留 */
    public static String render(String template, QuestionBank question) {
        String prompt = template == null ? "" : template;
        prompt = prompt.replace("{topicType}", nullToEmpty(question == null ? null : question.getTopic_type()));
        prompt = prompt.replace("{topic}", nullToEmpty(question == null ? null : question.getTopic()));
        prompt = prompt.replace("{answer}", nullToEmpty(question == null ? null : question.getAnswer()));
        return prompt;
    }

    /** 提取模板中出现的全部占位符名（去重，按出现顺序） */
    public static List<String> extract(String template) {
        List<String> found = new ArrayList<String>();
        if (template == null) {
            return found;
        }
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(template);
        while (matcher.find()) {
            String name = matcher.group(1);
            if (!found.contains(name)) {
                found.add(name);
            }
        }
        return found;
    }

    /** 返回模板中不被支持的占位符 */
    public static List<String> unknownPlaceholders(String template) {
        List<String> unknown = new ArrayList<String>();
        for (String name : extract(template)) {
            if (!PLACEHOLDERS.contains(name)) {
                unknown.add(name);
            }
        }
        return unknown;
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
