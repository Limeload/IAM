package com.iam.service;

import com.iam.model.User;
import com.iam.repository.UserRepository;
import com.iam.util.JwtTokenUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class TokenService {

    private final JwtTokenUtil jwtTokenUtil;
    private final UserService userService;
    private final UserRepository userRepository;
    private final SessionService sessionService;
    private final AuditService auditService;

    @Transactional
    public Map<String, Object> generateTokenPair(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        Set<String> permissions = userService.getAuthorities(user);

        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", user.getId());
        claims.put("email", user.getEmail());
        claims.put("permissions", permissions);
        claims.put("permissionGroups", user.getPermissionGroups().stream()
                .map(pg -> pg.getName())
                .toList());

        String accessToken = jwtTokenUtil.generateToken(username, claims);
        String refreshToken = jwtTokenUtil.generateRefreshToken(username);

        sessionService.createSession(username, accessToken, refreshToken);

        Map<String, Object> response = new HashMap<>();
        response.put("accessToken", accessToken);
        response.put("refreshToken", refreshToken);
        response.put("tokenType", "Bearer");
        response.put("expiresIn", jwtTokenUtil.getExpirationDateFromToken(accessToken).getTime());

        auditService.logEvent(user.getId(), username, "TOKEN_GENERATED", 
                "token", "SUCCESS", null, "Token pair generated");

        return response;
    }

    @Transactional
    public Map<String, Object> refreshToken(String refreshToken) {
        String username = jwtTokenUtil.getUsernameFromToken(refreshToken);
        
        if (!jwtTokenUtil.validateToken(refreshToken, username)) {
            throw new IllegalArgumentException("Invalid refresh token");
        }

        if (sessionService.isTokenRevoked(refreshToken)) {
            throw new IllegalArgumentException("Refresh token has been revoked");
        }

        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        Set<String> permissions = userService.getAuthorities(user);

        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", user.getId());
        claims.put("email", user.getEmail());
        claims.put("permissions", permissions);
        claims.put("permissionGroups", user.getPermissionGroups().stream()
                .map(pg -> pg.getName())
                .toList());

        String newAccessToken = jwtTokenUtil.generateToken(username, claims);
        
        sessionService.updateSession(username, newAccessToken, refreshToken);

        Map<String, Object> response = new HashMap<>();
        response.put("accessToken", newAccessToken);
        response.put("tokenType", "Bearer");
        response.put("expiresIn", jwtTokenUtil.getExpirationDateFromToken(newAccessToken).getTime());

        auditService.logEvent(user.getId(), username, "TOKEN_REFRESHED", 
                "token", "SUCCESS", null, "Access token refreshed");

        return response;
    }

    @Transactional
    public Map<String, Object> rotateToken(String accessToken) {
        String username = jwtTokenUtil.getUsernameFromToken(accessToken);
        
        if (!jwtTokenUtil.validateToken(accessToken, username)) {
            throw new IllegalArgumentException("Invalid access token");
        }

        if (sessionService.isTokenRevoked(accessToken)) {
            throw new IllegalArgumentException("Access token has been revoked");
        }

        if (!jwtTokenUtil.shouldRotateToken(accessToken)) {
            throw new IllegalArgumentException("Token does not need rotation yet");
        }

        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        Set<String> permissions = userService.getAuthorities(user);

        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", user.getId());
        claims.put("email", user.getEmail());
        claims.put("permissions", permissions);
        claims.put("permissionGroups", user.getPermissionGroups().stream()
                .map(pg -> pg.getName())
                .toList());

        String newAccessToken = jwtTokenUtil.generateToken(username, claims);
        String newRefreshToken = jwtTokenUtil.generateRefreshToken(username);

        sessionService.revokeToken(accessToken);
        sessionService.createSession(username, newAccessToken, newRefreshToken);

        Map<String, Object> response = new HashMap<>();
        response.put("accessToken", newAccessToken);
        response.put("refreshToken", newRefreshToken);
        response.put("tokenType", "Bearer");
        response.put("expiresIn", jwtTokenUtil.getExpirationDateFromToken(newAccessToken).getTime());

        auditService.logEvent(user.getId(), username, "TOKEN_ROTATED", 
                "token", "SUCCESS", null, "Token rotated");

        return response;
    }

    @Transactional
    public void revokeToken(String token) {
        String username = jwtTokenUtil.getUsernameFromToken(token);
        User user = userRepository.findByUsername(username)
                .orElse(null);

        sessionService.revokeToken(token);
        
        if (user != null) {
            auditService.logEvent(user.getId(), username, "TOKEN_REVOKED", 
                    "token", "SUCCESS", null, "Token revoked");
        }
    }
}

