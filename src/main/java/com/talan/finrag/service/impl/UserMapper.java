package com.talan.finrag.service.impl;

import com.talan.finrag.dto.UserDto;
import com.talan.finrag.entity.User;
import org.springframework.stereotype.Component;

@Component
public class UserMapper {

    public UserDto toDto(User user) {
        return new UserDto(
                user.getId(),
                user.getFirstname(),
                user.getLastname(),
                user.getEmail(),
                user.getRole().name(),
                user.isActive(),
                user.getLastLoginAt(),
                user.getCreatedAt()
        );
    }
}
