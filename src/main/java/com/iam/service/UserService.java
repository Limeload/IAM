package com.iam.service;

import com.iam.model.Permission;
import com.iam.model.PermissionGroup;
import com.iam.model.User;
import com.iam.repository.PermissionGroupRepository;
import com.iam.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserService implements UserDetailsService {

    private final UserRepository userRepository;
    private final PermissionGroupRepository permissionGroupRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));

        return org.springframework.security.core.userdetails.User.builder()
                .username(user.getUsername())
                .password(user.getPassword())
                .authorities(getAuthorities(user))
                .disabled(!user.getEnabled())
                .build();
    }

    @Transactional(readOnly = true)
    public User findByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));
    }

    @Transactional
    public User createUser(User user) {
        if (userRepository.existsByUsername(user.getUsername())) {
            throw new IllegalArgumentException("Username already exists");
        }
        if (userRepository.existsByEmail(user.getEmail())) {
            throw new IllegalArgumentException("Email already exists");
        }

        user.setPassword(passwordEncoder.encode(user.getPassword()));
        User savedUser = userRepository.save(user);
        
        auditService.logEvent(savedUser.getId(), savedUser.getUsername(), 
                "USER_CREATED", "user", "SUCCESS");
        
        return savedUser;
    }

    @Transactional
    public User assignPermissionGroup(Long userId, String groupName) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        PermissionGroup group = permissionGroupRepository.findByName(groupName)
                .orElseThrow(() -> new IllegalArgumentException("Permission group not found"));

        user.getPermissionGroups().add(group);
        User updatedUser = userRepository.save(user);
        
        auditService.logEvent(userId, user.getUsername(), 
                "PERMISSION_GROUP_ASSIGNED", "permission_group", "SUCCESS",
                null, "Group: " + groupName);
        
        return updatedUser;
    }

    @Transactional(readOnly = true)
    public Set<String> getAuthorities(User user) {
        Set<String> authorities = new HashSet<>();
        
        for (PermissionGroup group : user.getPermissionGroups()) {
            for (Permission permission : group.getPermissions()) {
                authorities.add(permission.getName());
            }
        }
        
        return authorities;
    }

    @Transactional(readOnly = true)
    public Set<String> getUserPermissions(String username) {
        User user = findByUsername(username);
        return getAuthorities(user);
    }

    @Transactional(readOnly = true)
    public boolean hasPermission(String username, String permissionName) {
        Set<String> permissions = getUserPermissions(username);
        return permissions.contains(permissionName);
    }
}

