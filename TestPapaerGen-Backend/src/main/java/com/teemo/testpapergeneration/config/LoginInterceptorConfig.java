package com.teemo.testpapergeneration.config;

import com.teemo.testpapergeneration.component.LoginHandlerInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * Web 层配置：登录拦截、静态资源托管与首页转发。
 * <p>
 * 同源部署（任务包 B4）：前端构建产物既可以放进 classpath:/static/，
 * 也可以通过环境变量 WEB_DIST_DIR 指向外部目录（默认 ./frontend-dist）。
 * 资源前缀统一为根路径，与前端 publicPath 保持一致，避免白屏或 404。
 * <p>
 * 改用 WebMvcConfigurer 而非 WebMvcConfigurationSupport，
 * 保留 Spring Boot 对 Jackson、静态资源等自动配置，减少隐性行为差异。
 */
@Configuration
public class LoginInterceptorConfig implements WebMvcConfigurer {

    @Value("${app.web.dist-dir:./frontend-dist}")
    private String distDir;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        List<String> locations = new ArrayList<String>();
        Path external = Paths.get(distDir).toAbsolutePath().normalize();
        if (Files.isDirectory(external)) {
            locations.add(external.toUri().toString());
        }
        locations.add("classpath:/static/");
        String[] array = locations.toArray(new String[0]);
        registry.addResourceHandler("/**").addResourceLocations(array);
        registry.addResourceHandler("/static/**").addResourceLocations(array);
    }

    /** hash 路由下刷新页面只会请求 /，统一转发到前端入口 */
    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("forward:/index.html");
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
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
                        // 静态资源与前端入口
                        "/",
                        "/index.html",
                        "/static/**",
                        "/*.html",
                        "/*.css",
                        "/*.js",
                        "/favicon.*"
                );
    }
}
