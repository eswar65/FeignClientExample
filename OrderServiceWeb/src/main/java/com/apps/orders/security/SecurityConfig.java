package com.apps.orders.security;

import jakarta.servlet.DispatcherType;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.web.SecurityFilterChain;
import feign.RequestInterceptor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import java.security.interfaces.RSAPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {
    public static final String ISSUER = "feign-client-example";
    public static final String AUDIENCE = "feign-example-api";

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http) throws Exception {
        return http
            .csrf(AbstractHttpConfigurer::disable)
            .requestCache(AbstractHttpConfigurer::disable)
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
          .requestMatchers(HttpMethod.POST, "/users/register", "/users/login").permitAll()
          .requestMatchers(HttpMethod.GET, "/users/orders/**").hasAuthority("SCOPE_orders:read")
          .requestMatchers(HttpMethod.GET, "/users/**").hasAuthority("SCOPE_users:read")
          .requestMatchers(HttpMethod.POST, "/users/orders").hasAuthority("SCOPE_orders:write")
                .anyRequest().denyAll())
            .oauth2ResourceServer(oauth -> oauth.jwt(Customizer.withDefaults()))
            .build();
    }

    @Bean
    RSAPublicKey jwtPublicKey(@Value("${security.jwt.public-key}") String encoded) throws Exception {
        var key = (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(
            new X509EncodedKeySpec(Base64.getDecoder().decode(encoded)));
        if (key.getModulus().bitLength() < 2048) {
            throw new IllegalArgumentException("JWT RSA key must be at least 2048 bits");
        }
        return key;
    }

    @Bean
    JwtDecoder jwtDecoder(RSAPublicKey publicKey) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(publicKey)
            .signatureAlgorithm(SignatureAlgorithm.RS256).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefaultWithIssuer(ISSUER),
            jwt -> jwt.getExpiresAt() != null
                && jwt.getAudience() != null && jwt.getAudience().contains(AUDIENCE)
                && jwt.getSubject() != null && jwt.getSubject().matches("[1-9][0-9]{0,17}")
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error(
                    "invalid_token", "Required token claims are invalid", null))));
        return decoder;
    }

    @Bean
    JwtEncoder jwtEncoder(RSAPublicKey publicKey,
                          @Value("${security.jwt.private-key}") String encoded) throws Exception {
        var privateKey = (RSAPrivateKey) KeyFactory.getInstance("RSA").generatePrivate(
            new PKCS8EncodedKeySpec(Base64.getDecoder().decode(encoded)));
        if (!publicKey.getModulus().equals(privateKey.getModulus())) {
            throw new IllegalArgumentException("JWT public and private keys do not match");
        }
        return NimbusJwtEncoder.withKeyPair(publicKey, privateKey).build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    // Only trusted, configured downstream Feign clients use this interceptor.
    @Bean
    RequestInterceptor bearerTokenRelay() {
        return template -> {
            var authentication = SecurityContextHolder.getContext().getAuthentication();
            if (!(authentication instanceof JwtAuthenticationToken token) || !token.isAuthenticated()) {
                throw new IllegalStateException("Authenticated JWT required for downstream request");
            }
            template.header("Authorization", "Bearer " + token.getToken().getTokenValue());
        };
    }

}
