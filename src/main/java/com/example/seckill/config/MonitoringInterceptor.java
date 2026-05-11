package com.example.seckill.config;

import com.example.seckill.service.MonitoringService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class MonitoringInterceptor implements HandlerInterceptor {

    private final MonitoringService monitoringService;

    public MonitoringInterceptor(MonitoringService monitoringService) {
        this.monitoringService = monitoringService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        request.setAttribute("startTime", System.currentTimeMillis());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        Long startTime = (Long) request.getAttribute("startTime");
        if (startTime != null) {
            long responseTime = System.currentTimeMillis() - startTime;
            String endpoint = request.getRequestURI();
            boolean success = response.getStatus() >= 200 && response.getStatus() < 300;
            
            if (!endpoint.startsWith("/api/monitoring")) {
                monitoringService.recordRequest(endpoint, success, responseTime);
            }
        }
        
        String token = request.getHeader("Authorization");
        if (token != null && token.startsWith("Bearer ")) {
            token = token.substring(7);
            monitoringService.recordOnlineUser(token);
        }
    }
}
