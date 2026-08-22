package com.talan.finrag.config;

import com.talan.finrag.entity.Role;
import com.talan.finrag.entity.User;
import com.talan.finrag.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        ensureUser("admin@finrag.ai", "Admin", "FinRAG", Role.ADMIN, "admin123");
        ensureUser("user@finrag.ai", "User", "Demo", Role.USER, "user123");
    }

    private void ensureUser(String email, String firstname, String lastname, Role role, String rawPassword) {
        userRepository.findByEmail(email).ifPresentOrElse(existing -> {
            // Garantit que les comptes démo restent utilisables (hash BCrypt à jour)
            if (!passwordEncoder.matches(rawPassword, existing.getPassword())) {
                existing.setPassword(passwordEncoder.encode(rawPassword));
                existing.setActive(true);
                existing.setRole(role);
                userRepository.save(existing);
                log.info("Mot de passe démo réinitialisé : {}", email);
            }
        }, () -> {
            userRepository.save(User.builder()
                    .email(email)
                    .firstname(firstname)
                    .lastname(lastname)
                    .role(role)
                    .active(true)
                    .password(passwordEncoder.encode(rawPassword))
                    .build());
            log.info("Utilisateur seed créé : {} ({})", email, role);
        });
    }
}
