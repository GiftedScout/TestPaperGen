package com.teemo.testpapergeneration.config;

import com.teemo.testpapergeneration.ai.AiConfigService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationFailedEvent;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 启动诊断（任务包 B4）。
 * <p>
 * 成功时打印同源访问地址、前端产物位置与 AI 参数生效来源，便于接手人确认环境；
 * 失败时把端口占用、数据库不可达等常见原因翻译成中文下一步提示，避免只抛堆栈。
 */
@Component
public class StartupReporter {

    private static final Logger log = LoggerFactory.getLogger(StartupReporter.class);

    private final AiConfigService aiConfigService;

    @Value("${server.port:8080}")
    private int port;

    @Value("${server.servlet.context-path:}")
    private String contextPath;

    @Value("${app.web.dist-dir:./frontend-dist}")
    private String distDir;

    @Autowired
    public StartupReporter(AiConfigService aiConfigService) {
        this.aiConfigService = aiConfigService;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        String path = contextPath == null ? "" : contextPath;
        log.info("服务已启动：http://localhost:{}{}", port, path);
        log.info("同源访问：前端页面与接口共用上述地址（局域网内可用本机 IP 替换 localhost）");
        Path external = Paths.get(distDir).toAbsolutePath().normalize();
        log.info("前端产物目录：{}（存在={}；也可放在 classpath:/static/）",
                external, Files.isDirectory(external));
        log.info("AI 参数来源：{}", aiConfigService.sourceSummary());
    }

    @EventListener(ApplicationFailedEvent.class)
    public void onFailed(ApplicationFailedEvent event) {
        Throwable error = event.getException();
        String message = flatten(error);
        if (message.contains("already in use") || message.contains("Port") && message.contains("use")) {
            log.error("[启动失败] 端口 {} 已被占用。下一步：① 用环境变量 SERVER_PORT 指定其他可用端口；"
                    + "② 或结束占用该端口的进程后重试。原始信息：{}", port, message);
            return;
        }
        if (message.contains("Communications link failure")
                || message.contains("CannotGetJdbcConnectionException")
                || message.contains("Connection refused")) {
            log.error("[启动失败] 无法连接数据库。下一步：① 确认 MySQL 已启动；② 检查 DB_URL / DB_USERNAME / DB_PASSWORD；"
                    + "③ 确认数据库已按 database/base 与 migrations 脚本初始化。原始信息：{}", message);
            return;
        }
        log.error("[启动失败] {}。请检查上方堆栈中的具体依赖或配置项。", message);
    }

    private String flatten(Throwable error) {
        StringBuilder sb = new StringBuilder();
        Throwable current = error;
        int depth = 0;
        while (current != null && depth < 8) {
            if (current.getMessage() != null) {
                if (sb.length() > 0) {
                    sb.append(" <- ");
                }
                sb.append(current.getMessage());
            }
            current = current.getCause();
            depth++;
        }
        return sb.toString();
    }
}
