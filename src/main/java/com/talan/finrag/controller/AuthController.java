package com.talan.finrag.controller;

import com.talan.finrag.dto.AuthResponse;
import com.talan.finrag.dto.LoginRequest;
import com.talan.finrag.dto.RegisterRequest;
import com.talan.finrag.dto.UserDto;
import com.talan.finrag.security.CurrentUserService;
import com.talan.finrag.service.impl.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final CurrentUserService currentUserService;

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    /** Inscription : crée le compte sans ouvrir de session (pas de JWT). */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserDto register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    @GetMapping("/me")
    public UserDto me() {
        return authService.me(currentUserService.requireCurrentUser());
    }
}
