package com.leadplatform.config;

import com.leadplatform.model.Role;
import com.leadplatform.model.User;
import com.leadplatform.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Seeds one admin and one member account on first boot so the deployed app has working
 * demo credentials out of the box. No-ops if users already exist, or if disabled via
 * app.seed.enabled=false (used in tests).
 */
@Component
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.seed.enabled:true}")
    private boolean enabled;

    public DataSeeder(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        if (!enabled || userRepository.count() > 0) {
            return;
        }

        userRepository.save(User.builder()
                .name("Alice Admin")
                .email("admin@leadplatform.dev")
                .passwordHash(passwordEncoder.encode("Admin123!"))
                .role(Role.ADMIN)
                .build());

        userRepository.save(User.builder()
                .name("Mia Member")
                .email("member@leadplatform.dev")
                .passwordHash(passwordEncoder.encode("Member123!"))
                .role(Role.MEMBER)
                .build());
    }
}
