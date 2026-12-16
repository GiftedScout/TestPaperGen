package com.teemo.testpapergeneration.config;

import com.teemo.testpapergeneration.component.LoginHandlerInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurationSupport;

import java.nio.charset.StandardCharsets;
import java.util.List;


@Configuration
public class LoginInterceptorConfig extends WebMvcConfigurationSupport {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        //添加资源映射
        registry.addResourceHandler("/**").addResourceLocations("classpath:/static/");
        registry.addResourceHandler("/static/**").addResourceLocations("classpath:/static/");
    }

    /**
     * 旧接口多数只声明 text/plain 或未声明 produces，StringHttpMessageConverter 默认按
     * ISO-8859-1 编码，导致中文提示变成 ?。统一改为 UTF-8，避免登录失败、重复注册等
     * 提示在页面上不可读；显式 charset 的接口不受影响。
     */
    @Override
    protected void extendMessageConverters(List<HttpMessageConverter<?>> converters) {
        for (HttpMessageConverter<?> converter : converters) {
            if (converter instanceof StringHttpMessageConverter) {
                ((StringHttpMessageConverter) converter).setDefaultCharset(StandardCharsets.UTF_8);
            }
        }
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new com.teemo.testpapergeneration.component.AiAdminInterceptor())
                .addPathPatterns("/aiAnalysis/config", "/aiAnalysis/config/**", "/aiAnalysis/test", "/aiAnalysis/models", "/aiAnalysis/preview");
        registry.addInterceptor(new LoginHandlerInterceptor())
                .addPathPatterns("/**")
                .excludePathPatterns(
                        // 测试
                        "/hello",
                        // 登录相关
                        "/getLoginStatus",
                        "/login",
                        "/permission_denied",
                        "/registered",
                        // 静态资源
                        "/",
                        "/static/**",
                        "/*.html",
                        "/*.css",
                        "/*.js",
                        "/favicon.*"
                );
    }
}
