package com.teemo.testpapergeneration.ai;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 配置持久化存储。
 * <p>
 * 文件位置优先级：{@code ai.config-dir} 配置 &gt; 环境变量 {@code AI_CONFIG_DIR} &gt;
 * 用户主目录 {@code ~/.testpapergen}。默认位置不在 git 工作区内。
 * <p>
 * 安全与可靠要求（任务包 B3）：
 * <ul>
 *   <li>整份配置用 AES/GCM 加密后落盘，密钥来自环境变量 {@code AI_CONFIG_SECRET}
 *       或同目录自动生成的 {@code secret.key}，明文密钥不写文件、不写日志；</li>
 *   <li>写入先写临时文件并 fsync，再原子替换，避免写到一半断电损坏；</li>
 *   <li>文件损坏时另存为 {@code *.corrupt-时间戳} 保留现场，调用方降级启动；</li>
 *   <li>写入失败抛出 {@link AiConfigStoreException}，由上层回滚内存值。</li>
 * </ul>
 */
@Component
public class AiConfigStore {

    private static final Logger log = LoggerFactory.getLogger(AiConfigStore.class);

    /** 加密文件头，用于识别文件是否需要解密 */
    static final String MAGIC = "TPG1:";

    static final String CONFIG_FILE = "ai-config.json";
    static final String SECRET_FILE = "secret.key";
    static final String HISTORY_FILE = "ai-config-history.json";

    /** 变更历史保留条数 */
    private static final int MAX_HISTORY = 100;

    private final Path directory;
    private final String secretFromConfig;
    private final SecureRandom secureRandom = new SecureRandom();
    private volatile String lastWarning;
    private volatile SecretKeySpec cachedKey;

    @Autowired
    public AiConfigStore(@Value("${ai.config-dir:}") String configuredDir,
                         @Value("${ai.config-secret:}") String secret) {
        this(resolveDirectory(configuredDir), secret);
    }

    /** 供单测直接指定目录与密钥 */
    public AiConfigStore(Path directory, String secretFromConfig) {
        this.directory = directory.toAbsolutePath();
        this.secretFromConfig = secretFromConfig;
    }

    /** 目录解析：配置 &gt; 环境变量 &gt; 用户主目录 */
    public static Path resolveDirectory(String configuredDir) {
        if (configuredDir != null && !configuredDir.trim().isEmpty()) {
            return Paths.get(configuredDir.trim()).toAbsolutePath();
        }
        String envDir = System.getenv("AI_CONFIG_DIR");
        if (envDir != null && !envDir.trim().isEmpty()) {
            return Paths.get(envDir.trim()).toAbsolutePath();
        }
        return Paths.get(System.getProperty("user.home"), ".testpapergen").toAbsolutePath();
    }

    public String getDirectory() {
        return directory.toString();
    }

    /** 最近一次加载告警（损坏、密钥缺失等），供启动日志展示；无异常返回 null */
    public String getLastWarning() {
        return lastWarning;
    }

    public boolean exists() {
        return Files.exists(directory.resolve(CONFIG_FILE));
    }

    /**
     * 读取磁盘配置。文件不存在返回 null；
     * 文件损坏时隔离坏文件并返回 null（降级启动，不阻断服务）。
     */
    public synchronized StoredConfig load() {
        Path file = directory.resolve(CONFIG_FILE);
        if (!Files.exists(file)) {
            return null;
        }
        try {
            String raw = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            String json = decryptIfNeeded(raw);
            StoredConfig stored = JSON.parseObject(json, StoredConfig.class);
            if (stored == null) {
                throw new IllegalStateException("配置内容为空");
            }
            if (stored.getValues() == null) {
                stored.setValues(new LinkedHashMap<String, String>());
            }
            return stored;
        } catch (Exception e) {
            quarantine(file, e);
            return null;
        }
    }

    /**
     * 保存配置（全量覆盖）。空 map 视为清空，直接删除配置文件。
     * 写入失败抛异常，调用方必须回滚内存。
     */
    public synchronized void save(Map<String, String> values) throws AiConfigStoreException {
        if (values == null || values.isEmpty()) {
            clear();
            return;
        }
        try {
            ensureDirectory();
            StoredConfig stored = new StoredConfig();
            stored.setVersion(1);
            stored.setUpdatedAt(nowText());
            stored.setValues(new LinkedHashMap<String, String>(values));
            String plain = JSON.toJSONString(stored);
            writeAtomically(directory.resolve(CONFIG_FILE), encrypt(plain));
        } catch (Exception e) {
            throw new AiConfigStoreException("配置写入失败：" + readable(e), e);
        }
    }

    /** 删除持久化配置（恢复默认后调用） */
    public synchronized void clear() throws AiConfigStoreException {
        try {
            Files.deleteIfExists(directory.resolve(CONFIG_FILE));
        } catch (IOException e) {
            throw new AiConfigStoreException("配置文件删除失败：" + readable(e), e);
        }
    }

    /** 追加变更历史（不含密钥明文），保留最近 MAX_HISTORY 条 */
    public synchronized void appendHistory(List<AiChangeRecord> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        try {
            ensureDirectory();
            List<AiChangeRecord> all = new ArrayList<AiChangeRecord>(readHistory());
            all.addAll(records);
            while (all.size() > MAX_HISTORY) {
                all.remove(0);
            }
            String json = JSON.toJSONString(all);
            writeAtomically(directory.resolve(HISTORY_FILE), json);
        } catch (Exception e) {
            // 历史记录失败不影响配置保存，只记录告警
            log.warn("AI 配置变更历史写入失败：{}", readable(e));
        }
    }

    /** 读取变更历史（按时间倒序），失败返回空列表 */
    public synchronized List<AiChangeRecord> readHistory() {
        Path file = directory.resolve(HISTORY_FILE);
        if (!Files.exists(file)) {
            return new ArrayList<AiChangeRecord>();
        }
        try {
            String json = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            List<AiChangeRecord> list = JSON.parseArray(json, AiChangeRecord.class);
            return list == null ? new ArrayList<AiChangeRecord>() : list;
        } catch (Exception e) {
            log.warn("AI 配置变更历史读取失败：{}", readable(e));
            return new ArrayList<AiChangeRecord>();
        }
    }

    // ---------- 加密 ----------

    private String decryptIfNeeded(String raw) throws Exception {
        if (raw == null) {
            throw new IllegalArgumentException("配置文件为空");
        }
        String content = raw.trim();
        if (!content.startsWith(MAGIC)) {
            // 非本程序格式：视为损坏，避免把未知内容当明文配置读入
            throw new IllegalArgumentException("配置文件格式无法识别（缺少加密头）");
        }
        byte[] payload = Base64.getDecoder().decode(content.substring(MAGIC.length()));
        if (payload.length <= 12) {
            throw new IllegalArgumentException("配置文件内容不完整");
        }
        byte[] iv = new byte[12];
        System.arraycopy(payload, 0, iv, 0, 12);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, loadOrCreateKey(), new GCMParameterSpec(128, iv));
        byte[] plain = cipher.doFinal(payload, 12, payload.length - 12);
        return new String(plain, StandardCharsets.UTF_8);
    }

    private String encrypt(String plain) throws Exception {
        byte[] iv = new byte[12];
        secureRandom.nextBytes(iv);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, loadOrCreateKey(), new GCMParameterSpec(128, iv));
        byte[] cipherText = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
        byte[] payload = new byte[iv.length + cipherText.length];
        System.arraycopy(iv, 0, payload, 0, iv.length);
        System.arraycopy(cipherText, 0, payload, iv.length, cipherText.length);
        return MAGIC + Base64.getEncoder().encodeToString(payload);
    }

    /** 密钥来源：配置/环境变量 &gt; 目录内 secret.key &gt; 自动生成 */
    private SecretKeySpec loadOrCreateKey() throws Exception {
        SecretKeySpec cached = cachedKey;
        if (cached != null) {
            return cached;
        }
        synchronized (this) {
            if (cachedKey != null) {
                return cachedKey;
            }
            byte[] keyBytes = null;
            if (secretFromConfig != null && !secretFromConfig.trim().isEmpty()) {
                keyBytes = decodeKey(secretFromConfig.trim(), "ai.config-secret");
            } else {
                String env = System.getenv("AI_CONFIG_SECRET");
                if (env != null && !env.trim().isEmpty()) {
                    keyBytes = decodeKey(env.trim(), "AI_CONFIG_SECRET");
                }
            }
            if (keyBytes == null) {
                Path keyFile = directory.resolve(SECRET_FILE);
                if (Files.exists(keyFile)) {
                    String text = new String(Files.readAllBytes(keyFile), StandardCharsets.UTF_8).trim();
                    keyBytes = decodeKey(text, SECRET_FILE);
                } else {
                    ensureDirectory();
                    keyBytes = new byte[32];
                    secureRandom.nextBytes(keyBytes);
                    writeAtomically(keyFile, Base64.getEncoder().encodeToString(keyBytes));
                    restrictPermissions(keyFile);
                }
            }
            cachedKey = new SecretKeySpec(keyBytes, "AES");
            return cachedKey;
        }
    }

    private byte[] decodeKey(String text, String source) {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(text);
        } catch (IllegalArgumentException e) {
            bytes = text.getBytes(StandardCharsets.UTF_8);
        }
        if (bytes.length != 16 && bytes.length != 24 && bytes.length != 32) {
            throw new IllegalStateException("密钥长度不合法（" + source + "），需要 Base64 编码的 16/24/32 字节");
        }
        return bytes;
    }

    private void restrictPermissions(Path file) {
        try {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        } catch (Exception ignored) {
            // Windows 不支持 POSIX 权限，尽力而为
        }
    }

    // ---------- 文件 ----------

    private void ensureDirectory() throws IOException {
        if (!Files.exists(directory)) {
            Files.createDirectories(directory);
            restrictPermissions(directory);
        }
    }

    /** 原子写入：临时文件 + fsync + 原子替换 */
    private void writeAtomically(Path target, String content) throws IOException {
        ensureDirectory();
        Path tmp = Files.createTempFile(directory, target.getFileName().toString() + "-", ".tmp");
        try {
            Files.write(tmp, content.getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.TRUNCATE_EXISTING);
            try (java.nio.channels.FileChannel channel =
                         java.nio.channels.FileChannel.open(tmp, StandardOpenOption.WRITE)) {
                channel.force(true);
            }
            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
        restrictPermissions(target);
    }

    /** 坏文件隔离：另存为 *.corrupt-时间戳，保留现场并给出可读告警 */
    private void quarantine(Path file, Exception cause) {
        String stamp = new SimpleDateFormat("yyyyMMddHHmmss").format(new Date());
        Path target = file.resolveSibling(file.getFileName().toString() + ".corrupt-" + stamp);
        String message;
        try {
            Files.move(file, target, StandardCopyOption.REPLACE_EXISTING);
            message = "AI 配置文件损坏，已隔离为 " + target + "，本次以默认配置启动（原因："
                    + readable(cause) + "）";
        } catch (Exception moveError) {
            message = "AI 配置文件损坏且无法隔离（" + readable(moveError) + "），本次以默认配置启动";
        }
        lastWarning = message;
        log.error(message);
    }

    private String readable(Throwable e) {
        if (e == null) {
            return "未知错误";
        }
        String msg = e.getMessage();
        if (msg == null || msg.trim().isEmpty()) {
            return e.getClass().getSimpleName();
        }
        return msg.length() > 200 ? msg.substring(0, 200) + "..." : msg;
    }

    private String nowText() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
    }

    /** 磁盘配置结构 */
    public static class StoredConfig {
        private int version = 1;
        private String updatedAt;
        private Map<String, String> values = new LinkedHashMap<String, String>();

        public int getVersion() {
            return version;
        }

        public void setVersion(int version) {
            this.version = version;
        }

        public String getUpdatedAt() {
            return updatedAt;
        }

        public void setUpdatedAt(String updatedAt) {
            this.updatedAt = updatedAt;
        }

        public Map<String, String> getValues() {
            return values;
        }

        public void setValues(Map<String, String> values) {
            this.values = values;
        }
    }
}
