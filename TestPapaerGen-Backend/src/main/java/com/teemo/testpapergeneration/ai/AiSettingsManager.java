package com.teemo.testpapergeneration.ai;

import com.alibaba.fastjson.*;
import org.springframework.core.env.*;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Autowired;
import javax.annotation.PostConstruct;
import java.nio.file.Paths;
import java.util.*;
import org.slf4j.LoggerFactory;

@Component
public class AiSettingsManager {
    private final AiConfig live;
    private final ConfigurableEnvironment environment;
    private final EncryptedConfigStore store;
    private AiConfig defaults;
    private JSONObject overrides = new JSONObject(true);
    private JSONArray audit = new JSONArray();
    private final Map<String, String> baseSources = new LinkedHashMap<>();
    private final Set<String> runtime = new HashSet<>();
    private String warning = "";
    private boolean blocked;

    @Autowired
    public AiSettingsManager(AiConfig live, ConfigurableEnvironment environment) {
        this(live, environment, new EncryptedConfigStore(Paths.get(environment.getProperty("app.ai-config-dir",
            System.getProperty("user.home") + "/.testpapergen")), environment.getProperty("app.ai-master-key", "")));
    }
    public AiSettingsManager(AiConfig live, ConfigurableEnvironment environment, EncryptedConfigStore store) {
        this.live = live; this.environment = environment; this.store = store;
    }
    @PostConstruct
    public synchronized void initialize() {
        defaults = live.snapshot();
        for (String key : AiSettingsSchema.KEYS) {
            String source = "配置文件 / 内置默认";
            String property = AiSettingsSchema.propertyName(key);
            String envKey = property.toUpperCase(Locale.ROOT).replace('-', '_').replace('.', '_');
            if (environment.getProperty(envKey) != null || environment.getProperty(property.replace("-", "").toUpperCase(Locale.ROOT).replace('.', '_')) != null) source = "环境变量";
            else for (PropertySource<?> ps : environment.getPropertySources()) {
                if (ps.getName().equals("configurationProperties")) continue;
                if (ps.containsProperty(property)) { source = ps.getName().contains("system") ? "环境变量 / 系统属性" : "配置文件"; break; }
            }
            baseSources.put(key, source);
        }
        try {
            JSONObject document = store.read();
            if (document != null) {
                JSONObject loaded = document.getJSONObject("overrides");
                if (loaded == null || document.getIntValue("version") != 1) throw new Exception("invalid document");
                AiConfig next = AiSettingsSchema.apply(defaults, loaded);
                overrides = loaded; audit = document.getJSONArray("audit") == null ? new JSONArray() : document.getJSONArray("audit");
                live.replaceWith(next);
            }
        } catch (Exception e) {
            warning = "持久化配置读取失败，已使用启动默认配置。请检查配置文件或加密主密钥。";
            try { store.quarantine(); } catch (Exception ignored) { blocked = true; warning += " 坏文件保留原位，修复目录权限前暂停保存。"; }
            LoggerFactory.getLogger(getClass()).warn(warning);
        }
        Map<String, String> sources = new LinkedHashMap<>();
        for (String key : AiSettingsSchema.KEYS) sources.put(key, overrides.containsKey(key) ? "磁盘" : baseSources.get(key));
        LoggerFactory.getLogger(getClass()).info("AI 配置来源（不含值）：{}", sources);
    }
    public synchronized JSONObject view() {
        JSONObject values = AiSettingsSchema.values(live.snapshot());
        boolean configured = !values.getString("apiKey").isEmpty(); values.remove("apiKey");
        JSONObject metadata = new JSONObject(true);
        for (String key : AiSettingsSchema.KEYS) {
            JSONObject field = new JSONObject(true);
            field.put("source", runtime.contains(key) ? "运行内修改（已持久化）" : overrides.containsKey(key) ? "磁盘" : baseSources.get(key));
            field.put("overrides", overrides.containsKey(key) ? baseSources.get(key) : null);
            field.put("type", key.equals("enabled") ? "boolean" : key.equals("apiKey") ? "secret" :
                    Arrays.asList("timeoutMs", "maxTokens", "temperature", "maxAnalysisLength", "maxAttempts").contains(key) ? "number" : "text");
            metadata.put(key, field);
        }
        values.put("fields", metadata); values.put("apiKeyConfigured", configured);
        values.put("apiKeyMasked", configured ? "********" : "");
        values.put("placeholders", AiSettingsSchema.PLACEHOLDERS);
        values.put("history", JSON.parseArray(audit.toJSONString())); values.put("warning", warning);
        return values;
    }
    public synchronized JSONObject update(JSONObject patch, String actor, List<String> reset) throws AiException {
        if (blocked) throw new AiException("配置目录不可写；请修复权限后重启，原配置未更改");
        JSONObject candidate = new JSONObject(new LinkedHashMap<String, Object>(overrides));
        if (reset != null) for (String key : reset) {
            if (!AiSettingsSchema.KEYS.contains(key)) throw new AiException("未知配置字段：" + key);
            candidate.remove(key);
        }
        if (patch != null) for (String key : patch.keySet()) {
            Object value = patch.get(key);
            if (Arrays.asList("apiKey", "baseUrl", "model").contains(key) && value != null && value.toString().trim().isEmpty()) continue;
            candidate.put(key, value);
        }
        AiConfig next = AiSettingsSchema.apply(defaults, candidate);
        JSONObject before = AiSettingsSchema.values(live.snapshot()), after = AiSettingsSchema.values(next);
        JSONArray changes = new JSONArray();
        for (String key : AiSettingsSchema.KEYS) if (!Objects.equals(before.get(key), after.get(key)) || (reset != null && reset.contains(key))) {
            JSONObject change = new JSONObject(); change.put("field", key);
            change.put("old", key.equals("apiKey") ? "已更换" : before.get(key));
            change.put("new", key.equals("apiKey") ? "已更换" : after.get(key)); changes.add(change);
        }
        JSONObject event = new JSONObject(); event.put("time", new Date()); event.put("actor", actor == null ? "admin" : actor); event.put("changes", changes);
        JSONArray history = JSON.parseArray(audit.toJSONString()); history.add(0, event);
        while (history.size() > 50) history.remove(history.size() - 1);
        JSONObject document = new JSONObject(); document.put("version", 1); document.put("overrides", candidate); document.put("audit", history);
        try { store.save(document); }
        catch (Exception e) { throw new AiException("配置保存失败：请检查目录权限、磁盘空间、原子写入支持及主密钥；运行配置未更改"); }
        live.replaceWith(next); overrides = candidate; audit = history; warning = "";
        if (reset != null) runtime.removeAll(reset);
        if (patch != null) for (String key : patch.keySet()) if (candidate.containsKey(key)) runtime.add(key);
        return view();
    }
}
