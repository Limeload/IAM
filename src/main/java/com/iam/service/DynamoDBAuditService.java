package com.iam.service;

import com.iam.lambda.DynamoDBAuditLogger;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class DynamoDBAuditService {

    @Value("${audit.enabled:true}")
    private boolean auditEnabled;

    private final DynamoDBAuditLogger dynamoDBAuditLogger;

    public void logEvent(Long userId, String username, String action, String resource,
                        String status, HttpServletRequest request, String details) {
        if (!auditEnabled) {
            return;
        }

        String ipAddress = getClientIpAddress(request);
        String userAgent = request != null ? request.getHeader("User-Agent") : null;

        dynamoDBAuditLogger.logAuditEvent(userId, username, action, resource, status, 
                ipAddress, userAgent, details);
    }

    private String getClientIpAddress(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }

        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            return xForwardedFor.split(",")[0].trim();
        }

        String xRealIp = request.getHeader("X-Real-IP");
        if (xRealIp != null && !xRealIp.isEmpty()) {
            return xRealIp;
        }

        return request.getRemoteAddr();
    }
}

