package com.teemo.testpapergeneration.exam.ws;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

import java.util.ArrayList;
import java.util.List;

/**
 * 局域网实时通知端点：/ws/exam。
 * 握手复用 HttpSession（浏览器同源请求自动携带 Cookie）。
 * <p>
 * 默认只允许同源连接；确需跨来源时通过 app.cors.allowed-origins 显式放开，
 * 与 HTTP 接口的跨域策略保持一致。
 */
@Configuration
@EnableWebSocket
public class ExamWebSocketConfig implements WebSocketConfigurer {

    private final ExamWebSocketHandler handler;

    @Value("${app.cors.allowed-origins:}")
    private String allowedOrigins;

    public ExamWebSocketConfig(ExamWebSocketHandler handler) {
        this.handler = handler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        List<String> origins = new ArrayList<String>();
        if (allowedOrigins != null) {
            for (String item : allowedOrigins.split(",")) {
                String origin = item.trim();
                if (!origin.isEmpty()) {
                    origins.add(origin);
                }
            }
        }
        if (origins.isEmpty()) {
            registry.addHandler(handler, "/ws/exam")
                    .addInterceptors(new ExamHandshakeInterceptor());
        } else {
            registry.addHandler(handler, "/ws/exam")
                    .addInterceptors(new ExamHandshakeInterceptor())
                    .setAllowedOrigins(origins.toArray(new String[0]));
        }
    }
}
