package com.teemo.testpapergeneration.config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.*;
import org.springframework.web.filter.CorsFilter;
@Configuration
public class CorsConfig {
    @Value("${app.cors-origins:}") private String origins = "";
    @Bean public CorsFilter corsFilter() { return build(origins); }
    public static CorsFilter build(String origins) {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        CorsConfiguration config = new CorsConfiguration();
        for (String origin : origins.split(",")) {
            if (origin.trim().isEmpty()) continue;
            if (origin.contains("*")) throw new IllegalArgumentException("CORS_ALLOWED_ORIGINS 禁止通配符");
            java.net.URI uri = java.net.URI.create(origin.trim());
            if (uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                    || (uri.getPath() != null && !uri.getPath().isEmpty())
                    || !("http".equals(uri.getScheme()) || "https".equals(uri.getScheme())))
                throw new IllegalArgumentException("CORS_ALLOWED_ORIGINS 应为协议、主机和可选端口");
            config.addAllowedOrigin(origin.trim());
        }
        config.addAllowedHeader("Content-Type"); config.addAllowedHeader("Accept");
        for (String method : new String[]{"GET", "POST", "PUT", "DELETE", "OPTIONS"}) config.addAllowedMethod(method);
        config.setAllowCredentials(true);
        source.registerCorsConfiguration("/**", config);
        return new CorsFilter(source);
    }
}
