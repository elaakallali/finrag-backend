package com.talan.finrag.dto;

import java.time.LocalDateTime;

public record UserDto(
        Long id,
        String firstname,
        String lastname,
        String email,
        String role,
        boolean active,
        LocalDateTime lastLoginAt,
        LocalDateTime createdAt
) {}
