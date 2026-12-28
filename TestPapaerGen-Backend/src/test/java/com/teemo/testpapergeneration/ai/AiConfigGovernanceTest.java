package com.teemo.testpapergeneration.ai;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.teemo.testpapergeneration.entity.QuestionBank;
import com.teemo.testpapergeneration.mapper.QuestionBankMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 任务包 B2 / B3 的配置治理与持久化测试。
 * 覆盖：加密落盘、重启保持、来源标注、恢复默认、变更历史、提示词预览、损坏降级。
 */
class AiConfigGovernanceTest {

    private Path dir;
    private AiConfig config;
    private AiConfigService service;
    private QuestionBankMapper mapper;

    @BeforeEach
    void setup() throws Exception {
        dir = Files.createTempDirectory("ai-config-governance-test");
        config = new AiConfig();
        mapper = mock(QuestionBankMapper.class);
        service = new AiConfigService(config, new AiConfigStore(dir, null), mapper);
        service.init();
    }

    private Map<String, String> changes(String... pairs) {
        Map<String, String> map = new LinkedHashMap<String, String>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1]);
        }
        return map;
    }

    private JSONObject field(JSONObject view, String key) {
        JSONArray fields = view.getJSONArray("fields");
        for (int i = 0; i < fields.size(); i++) {
            JSONObject item = fields.getJSONObject(i);
            if (key.equals(item.getString("key"))) {
                return item;
            }
        }
        throw new AssertionError("字段不存在：" + key);
    }

    @Test
    void savePersistsEncryptedFileWithoutPlainText() throws Exception {
        service.update(changes("apiKey", "sk-plain-secret-9999", "model", "deepseek-chat",
                "temperature", "0.7"), "admin");

        Path file = dir.resolve(AiConfigStore.CONFIG_FILE);
        assertTrue(Files.exists(file));
        String raw = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        assertTrue(raw.startsWith(AiConfigStore.MAGIC), "配置文件必须带加密头");
        assertFalse(raw.contains("sk-plain-secret-9999"), "密钥不得明文落盘");
        assertFalse(raw.contains("deepseek-chat"), "配置内容整体加密，不应出现明文参数值");
    }

    @Test
    void restartKeepsValuesAndKey() throws Exception {
        service.update(changes("apiKey", "sk-restart-secret-1111", "model", "deepseek-chat",
                "timeoutMs", "30000"), "admin");

        AiConfig reloaded = new AiConfig();
        AiConfigService restarted = new AiConfigService(reloaded, new AiConfigStore(dir, null), mapper);
        restarted.init();

        assertEquals("deepseek-chat", reloaded.getModel());
        assertEquals(30000L, reloaded.getTimeoutMs());
        assertEquals("sk-restart-secret-1111", reloaded.getApiKey());
        JSONObject view = restarted.view();
        assertEquals("disk", field(view, "model").getString("source"));
        assertEquals("磁盘持久化", field(view, "model").getString("sourceLabel"));
    }

    @Test
    void runtimeSourceIsVisibleBeforeRestart() throws Exception {
        service.update(changes("model", "deepseek-chat"), "admin");
        JSONObject item = field(service.view(), "model");
        assertEquals("runtime", item.getString("source"));
        assertTrue(item.getBooleanValue("persisted"));
        assertTrue(item.getBooleanValue("overridden"));
    }

    @Test
    void resetRestoresBaselineAndRemovesDiskConfig() throws Exception {
        String baselineModel = config.getModel();
        service.update(changes("model", "deepseek-chat", "temperature", "0.9"), "admin");

        service.reset(Arrays.asList("model", "temperature"), false, "admin");

        assertEquals(baselineModel, config.getModel());
        assertEquals(0.3D, config.getTemperature(), 0.0001D);
        assertFalse(Files.exists(dir.resolve(AiConfigStore.CONFIG_FILE)));
        assertEquals("config", field(service.view(), "model").getString("source"));
    }

    @Test
    void resetAllClearsEverything() throws Exception {
        service.update(changes("model", "deepseek-chat", "maxTokens", "4000"), "admin");
        service.reset(null, true, "admin");
        assertEquals("gpt-3.5-turbo", config.getModel());
        assertEquals(800, config.getMaxTokens());
        assertFalse(Files.exists(dir.resolve(AiConfigStore.CONFIG_FILE)));
    }

    @Test
    void historyRecordsChangesButNeverSecretValue() throws Exception {
        service.update(changes("apiKey", "sk-history-secret-2222", "model", "deepseek-chat"), "admin");
        JSONArray history = service.history();
        assertTrue(history.size() >= 1);
        String text = history.toJSONString();
        assertTrue(text.contains("deepseek-chat"));
        assertTrue(text.contains("已更换"));
        assertFalse(text.contains("sk-history-secret-2222"));
    }

    @Test
    void invalidRangesAreRejectedWithoutChangingValue() {
        assertThrows(AiException.class, () -> service.update(changes("temperature", "3.0"), "admin"));
        assertThrows(AiException.class, () -> service.update(changes("timeoutMs", "10"), "admin"));
        assertThrows(AiException.class, () -> service.update(changes("maxTokens", "0"), "admin"));
        assertEquals(0.3D, config.getTemperature(), 0.0001D);
        assertEquals(15000L, config.getTimeoutMs());
    }

    @Test
    void unknownPromptPlaceholderIsRejected() {
        assertThrows(AiException.class, () -> service.update(
                changes("promptTemplate", "请解析{topic}，参考{unknownSlot}"), "admin"));
    }

    @Test
    void corruptConfigIsQuarantinedAndStartupContinues() throws Exception {
        Files.write(dir.resolve(AiConfigStore.CONFIG_FILE),
                "TPG1:this-is-not-valid-cipher".getBytes(StandardCharsets.UTF_8));

        AiConfig fresh = new AiConfig();
        AiConfigStore store = new AiConfigStore(dir, null);
        AiConfigService restarted = new AiConfigService(fresh, store, mapper);
        restarted.init();

        assertNotNull(store.getLastWarning(), "损坏时必须给出可读告警");
        assertTrue(store.getLastWarning().contains("损坏"));
        boolean quarantined = false;
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.corrupt-*")) {
            quarantined = stream.iterator().hasNext();
        }
        assertTrue(quarantined, "坏文件必须另存保留现场");
        assertEquals("gpt-3.5-turbo", fresh.getModel());
    }

    @Test
    void promptPreviewMatchesActualRenderer() throws Exception {
        QuestionBank question = new QuestionBank();
        question.setId(7);
        question.setTopic_type("选择题");
        question.setTopic("以下哪个是质数？");
        question.setAnswer("C");
        when(mapper.getAnyQuestion()).thenReturn(question);

        String template = "请为{topicType}生成解析。题目：{topic}；答案：{answer}";
        JSONObject preview = service.previewPrompt(template, null);

        assertEquals(PromptTemplate.render(template, question), preview.getString("rendered"));
        assertEquals(7, preview.getJSONObject("question").getIntValue("id"));
        assertTrue(preview.getString("rendered").contains("以下哪个是质数？"));
        assertEquals(0, preview.getJSONArray("unknownPlaceholders").size());
    }

    @Test
    void defaultViewShowsConfigSourceAndDefaults() {
        JSONObject view = service.view();
        assertEquals(AiConfigField.values().length, view.getJSONArray("fields").size());
        JSONObject model = field(view, "model");
        assertEquals("config", model.getString("source"));
        assertEquals("gpt-3.5-turbo", model.getString("defaultValue"));
        JSONObject key = field(view, "apiKey");
        assertEquals("", key.getString("value"));
        assertTrue(key.getBooleanValue("secret"));
    }
}
