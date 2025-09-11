package com.iam.controller;

import com.iam.model.PermissionGroup;
import com.iam.repository.PermissionGroupRepository;
import com.iam.service.AuditService;
import com.iam.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/permission-groups")
@RequiredArgsConstructor
public class PermissionGroupController {

    private final PermissionGroupRepository permissionGroupRepository;
    private final UserService userService;
    private final AuditService auditService;

    @GetMapping
    public ResponseEntity<List<PermissionGroup>> getAllPermissionGroups() {
        return ResponseEntity.ok(permissionGroupRepository.findAll());
    }

    @PostMapping("/{groupId}/assign/{userId}")
    public ResponseEntity<Map<String, String>> assignPermissionGroup(
            @PathVariable Long groupId,
            @PathVariable Long userId,
            Authentication authentication,
            HttpServletRequest request) {
        
        PermissionGroup group = permissionGroupRepository.findById(groupId)
                .orElseThrow(() -> new IllegalArgumentException("Permission group not found"));

        userService.assignPermissionGroup(userId, group.getName());

        auditService.logEvent(userId, authentication.getName(), 
                "PERMISSION_GROUP_ASSIGNED", "permission_group", "SUCCESS", 
                request, "Group: " + group.getName());

        return ResponseEntity.ok(Map.of("message", "Permission group assigned successfully"));
    }
}

