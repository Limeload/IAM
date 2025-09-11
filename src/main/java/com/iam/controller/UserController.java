package com.iam.controller;

import com.iam.model.User;
import com.iam.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> getCurrentUser(
            @org.springframework.security.core.annotation.AuthenticationPrincipal 
            org.springframework.security.core.userdetails.UserDetails userDetails) {
        User user = userService.findByUsername(userDetails.getUsername());
        Set<String> permissions = userService.getUserPermissions(user.getUsername());
        
        Map<String, Object> response = Map.of(
            "id", user.getId(),
            "username", user.getUsername(),
            "email", user.getEmail(),
            "enabled", user.getEnabled(),
            "permissions", permissions
        );
        
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{username}/permissions")
    @PreAuthorize("hasAuthority('users:read')")
    public ResponseEntity<Set<String>> getUserPermissions(@PathVariable String username) {
        Set<String> permissions = userService.getUserPermissions(username);
        return ResponseEntity.ok(permissions);
    }

    @GetMapping("/{username}/has-permission")
    @PreAuthorize("hasAuthority('users:read')")
    public ResponseEntity<Map<String, Boolean>> hasPermission(
            @PathVariable String username,
            @RequestParam String permission) {
        boolean hasPermission = userService.hasPermission(username, permission);
        return ResponseEntity.ok(Map.of("hasPermission", hasPermission));
    }
}

