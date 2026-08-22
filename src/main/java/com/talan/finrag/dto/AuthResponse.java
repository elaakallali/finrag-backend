package com.talan.finrag.dto;

public record AuthResponse(
        String token,
        UserDto user
) {}
