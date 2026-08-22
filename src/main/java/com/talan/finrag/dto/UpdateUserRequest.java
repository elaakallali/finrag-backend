package com.talan.finrag.dto;

import com.talan.finrag.entity.Role;

public record UpdateUserRequest(
        String firstname,
        String lastname,
        Role role,
        Boolean active,
        String password
) {}
