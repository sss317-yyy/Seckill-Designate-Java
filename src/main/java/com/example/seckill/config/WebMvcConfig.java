package com.example.seckill.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final MonitoringInterceptor monitoringInterceptor;

    public WebMvcConfig(MonitoringInterceptor monitoringInterceptor) {
        this.monitoringInterceptor = monitoringInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(monitoringInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/monitoring/**");
    }
}
