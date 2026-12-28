package com.teemo.testpapergeneration.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.util.ArrayList;
import java.util.List;

/**
 * 跨域配置。
 * <p>
 * 同源部署后浏览器不再跨域，默认不放开任何来源；只有显式配置
 * {@code app.cors.allowed-origins}（逗号分隔）时才启用。
 * 这修正了原实现「通配来源 + 允许携带凭证」并存的错误配置。
 */
@Configuration
public class CorsConfig {

    @Value("${app.cors.allowed-origins:}")
    private String allowedOrigins;

    @Bean
    public CorsFilter corsFilter() {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        List<String> origins = parseOrigins(allowedOrigins);
        if (!origins.isEmpty()) {
            CorsConfiguration configuration = new CorsConfiguration();
            for (String origin : origins) {
                configuration.addAllowedOrigin(origin);
            }
            configuration.addAllowedHeader("*");
            configuration.addAllowedMethod("*");
            configuration.setAllowCredentials(true);
            source.registerCorsConfiguration("/**", configuration);
        }
        return new CorsFilter(source);
    }

    private List<String> parseOrigins(String raw) {
        List<String> result = new ArrayList<String>();
        if (raw == null) {
            return result;
        }
        for (String item : raw.split(",")) {
            String origin = item.trim();
            if (!origin.isEmpty()) {
                result.add(origin);
            }
        }
        return result;
    }
}
