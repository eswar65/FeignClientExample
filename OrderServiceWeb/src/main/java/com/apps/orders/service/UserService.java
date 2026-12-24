package com.apps.orders.service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import com.apps.orders.dto.*;
import com.apps.orders.entity.User;
import com.apps.orders.repo.UserRepository;
import com.apps.orders.security.SecurityConfig;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UserService {
    private static final long TOKEN_LIFETIME_SECONDS = 900;
    private final UserRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final String dummyHash;

    public UserService(UserRepository repository, PasswordEncoder passwordEncoder, JwtEncoder jwtEncoder) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public UserResponse registerUser(UserDTO dto) {
        if (dto.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must be at most 72 UTF-8 bytes");
        }
        if (repository.findByUsername(dto.username()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already exists");
        }
        return response(repository.saveAndFlush(new User(dto.username(),
            passwordEncoder.encode(dto.password()), dto.email())));
    }

    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest request) {
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw invalidCredentials();
        }
        var user = repository.findByUsername(request.username());
        var hash = user.map(User::getPassword).orElse(dummyHash);
        if (!passwordEncoder.matches(request.password(), hash) || user.isEmpty()) {
            throw invalidCredentials();
        }

        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
            .issuer(SecurityConfig.ISSUER)
            .audience(List.of(SecurityConfig.AUDIENCE))
            .subject(user.get().getId().toString())
            .issuedAt(now)
            .expiresAt(now.plusSeconds(TOKEN_LIFETIME_SECONDS))
            .id(UUID.randomUUID().toString())
            .claim("scope", "users:read orders:read orders:write products:read")
            .build();
        var header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        return new TokenResponse(jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue(),
            "Bearer", TOKEN_LIFETIME_SECONDS);
    }

    @Transactional(readOnly = true)
    public UserResponse findById(Long id) {
        return repository.findById(id).map(UserService::response)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private static UserResponse response(User user) {
        return new UserResponse(user.getId(), user.getUsername(), user.getEmail());
    }

    private static ResponseStatusException invalidCredentials() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
    }
}
