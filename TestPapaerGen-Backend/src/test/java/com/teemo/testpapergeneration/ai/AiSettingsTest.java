package com.teemo.testpapergeneration.ai;

import com.alibaba.fastjson.JSONObject;
import com.teemo.testpapergeneration.component.AiAdminInterceptor;
import com.teemo.testpapergeneration.config.CorsConfig;
import com.teemo.testpapergeneration.entity.QuestionBank;
import com.teemo.testpapergeneration.mapper.QuestionBankMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.http.MediaType;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.beans.Introspector;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AiSettingsTest {
    @TempDir Path directory;
    private AiSettingsManager manager(AiConfig live, EncryptedConfigStore store) {
        AiSettingsManager manager = new AiSettingsManager(live, new MockEnvironment(), store);
        manager.initialize(); return manager;
    }
    private JSONObject patch(String json) { return JSONObject.parseObject(json); }

    @Test void restartRestoresEncryptedConfigAndAuditWithoutExposingKey() throws Exception {
        AiConfig config = new AiConfig(); EncryptedConfigStore store = new EncryptedConfigStore(directory, "");
        AiSettingsManager manager = manager(config, store);
        manager.update(patch("{\"enabled\":true,\"apiKey\":\"test-secret-123456\",\"timeoutMs\":4321,\"temperature\":0.8}"), "admin", null);
        assertEquals(4321, config.getTimeoutMs());
        assertFalse(new String(Files.readAllBytes(store.file()), StandardCharsets.ISO_8859_1).contains("test-secret-123456"));
        assertFalse(manager.view().toJSONString().contains("test-secret-123456"));
        assertFalse(manager.view().containsKey("apiKey"));
        AiConfig restarted = new AiConfig(); AiSettingsManager again = manager(restarted, store);
        assertEquals("test-secret-123456", restarted.getApiKey()); assertTrue(restarted.isEnabled());
        assertEquals("磁盘", again.view().getJSONObject("fields").getJSONObject("timeoutMs").getString("source"));
        assertEquals("admin", again.view().getJSONArray("history").getJSONObject(0).getString("actor"));
    }
    @Test void failedWriteLeavesLiveValuesAndAuditUnchanged() throws Exception {
        AiConfig config = new AiConfig();
        EncryptedConfigStore broken = new EncryptedConfigStore(directory, "") {
            @Override public void save(JSONObject document) throws Exception { throw new java.io.IOException("read only"); }
        };
        AiSettingsManager manager = manager(config, broken);
        assertThrows(AiException.class, () -> manager.update(patch("{\"model\":\"changed\"}"), "admin", null));
        assertEquals("gpt-3.5-turbo", config.getModel()); assertEquals(0, manager.view().getJSONArray("history").size());
        assertNull(manager.view().getJSONObject("fields").getJSONObject("model").getString("overrides"));
    }
    @Test void resetOneAndAllPersistAcrossRestarts() throws Exception {
        EncryptedConfigStore store = new EncryptedConfigStore(directory, "");
        AiConfig config = new AiConfig(); AiSettingsManager manager = manager(config, store);
        manager.update(patch("{\"model\":\"custom\",\"temperature\":1.2}"), "admin", null);
        manager.update(null, "admin", Collections.singletonList("model"));
        AiConfig second = new AiConfig(); AiSettingsManager again = manager(second, store);
        assertEquals("gpt-3.5-turbo", second.getModel()); assertEquals(1.2, second.getTemperature());
        again.update(null, "admin", AiSettingsSchema.KEYS);
        AiConfig third = new AiConfig(); manager(third, store);
        assertEquals(0.3, third.getTemperature());
    }
    @Test void corruptFileIsPreservedAndStartupFallsBack() throws Exception {
        EncryptedConfigStore store = new EncryptedConfigStore(directory, "");
        Files.write(store.file(), "broken".getBytes(StandardCharsets.UTF_8));
        AiConfig config = new AiConfig(); AiSettingsManager manager = manager(config, store);
        assertFalse(manager.view().getString("warning").isEmpty()); assertFalse(Files.exists(store.file()));
        try (java.util.stream.Stream<Path> files = Files.list(directory)) { assertTrue(files.anyMatch(p -> p.getFileName().toString().startsWith("ai-settings.broken-"))); }
        assertEquals("gpt-3.5-turbo", config.getModel());
    }
    @Test void configurationInsideGitWorkspaceIsRejected() throws Exception {
        Files.createDirectory(directory.resolve(".git"));
        EncryptedConfigStore store = new EncryptedConfigStore(directory.resolve("config"), "");
        assertThrows(Exception.class, () -> store.save(patch("{}")));
        assertFalse(Files.exists(store.file()));
    }
    @Test void externalMasterKeyAndTamperDetection() throws Exception {
        byte[] key = new byte[32]; new java.security.SecureRandom().nextBytes(key);
        EncryptedConfigStore store = new EncryptedConfigStore(directory, Base64.getEncoder().encodeToString(key));
        store.save(patch("{\"value\":\"secret\"}")); assertFalse(Files.exists(directory.resolve("master.key")));
        assertEquals("secret", store.read().getString("value"));
        byte[] bytes = Files.readAllBytes(store.file()); bytes[bytes.length - 1] ^= 1; Files.write(store.file(), bytes);
        assertThrows(Exception.class, store::read);
    }
    @Test void everyConfigPropertyIsRegistered() throws Exception {
        Set<String> fields = new HashSet<>();
        for (java.beans.PropertyDescriptor p : Introspector.getBeanInfo(AiConfig.class).getPropertyDescriptors()) if (p.getWriteMethod() != null) fields.add(p.getName());
        assertEquals(fields, new HashSet<>(AiSettingsSchema.KEYS));
    }
    @Test void validationIsAtomicAndPlaceholderExpansionIsSinglePass() throws Exception {
        AiConfig config = new AiConfig();
        assertThrows(AiException.class, () -> AiSettingsSchema.apply(config, patch("{\"model\":\"new\",\"temperature\":3}")));
        assertThrows(AiException.class, () -> AiSettingsSchema.apply(config, patch("{\"baseUrl\":\"https://user:secret@example.com\"}")));
        assertThrows(AiException.class, () -> AiSettingsSchema.apply(config, patch("{\"promptTemplate\":\"{unknown}\"}")));
        assertEquals("gpt-3.5-turbo", config.getModel());
        QuestionBank q = new QuestionBank(); q.setTopic("题干中含 {answer} 与 $1"); q.setAnswer("答案"); q.setTopic_type("选择题");
        assertEquals("选择题:题干中含 {answer} 与 $1:答案", AiSettingsSchema.prompt("{topicType}:{topic}:{answer}", q));
    }
    @Test void productionAdminGateReturnsHttp403ForEveryAdminEndpoint() throws Exception {
        AiAnalysisService service = mock(AiAnalysisService.class);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new AiAnalysisController(service)).addInterceptors(new AiAdminInterceptor()).build();
        for (String path : new String[]{"config", "config/reset", "test", "models", "preview"}) {
            mvc.perform(post("/aiAnalysis/" + path).sessionAttr("user_role", "teacher").contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/aiAnalysis/config")).andExpect(status().isForbidden());
        verifyZeroInteractions(service);
    }
    @Test void corsRejectsWildcardAndUnknownOrigins() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> CorsConfig.build("*"));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new AiAnalysisController(mock(AiAnalysisService.class)))
                .addFilters(CorsConfig.build("https://school.example")).build();
        mvc.perform(options("/aiAnalysis/config").header("Origin", "https://evil.example").header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
        mvc.perform(options("/aiAnalysis/config").header("Origin", "https://school.example").header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin", "https://school.example"));
    }
    @Test void sourceTracksEnvironmentThenRuntimeThenDisk() throws Exception {
        AiConfig config = new AiConfig(); config.setModel("environment-model");
        AiSettingsManager manager = new AiSettingsManager(config, new MockEnvironment().withProperty("AI_MODEL", "environment-model"), new EncryptedConfigStore(directory, ""));
        manager.initialize();
        assertEquals("环境变量", manager.view().getJSONObject("fields").getJSONObject("model").getString("source"));
        manager.update(patch("{\"model\":\"runtime-model\"}"), "admin", null);
        assertTrue(manager.view().getJSONObject("fields").getJSONObject("model").getString("source").startsWith("运行内修改"));
        manager.update(null, "admin", Collections.singletonList("model")); assertEquals("environment-model", config.getModel());
    }
}
