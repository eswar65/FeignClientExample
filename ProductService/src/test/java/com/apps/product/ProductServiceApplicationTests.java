package com.apps.product;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.security.interfaces.RSAPrivateKey;
import java.util.Base64;
import java.time.Instant;
import java.util.List;
import java.net.URI;
import java.net.http.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import static org.junit.jupiter.api.Assertions.*;


@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ProductServiceApplicationTests {

    @LocalServerPort int port;
    static final KeyPair KEYS = keys();
    static final HttpClient HTTP = HttpClient.newHttpClient();

    static KeyPair keys() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String encoded(byte[] bytes) { return Base64.getEncoder().encodeToString(bytes); }

    String token(String subject, String audience, String scope, Instant expiration) {
        var encoder = NimbusJwtEncoder.withKeyPair((RSAPublicKey) KEYS.getPublic(),
            (RSAPrivateKey) KEYS.getPrivate()).build();
        var claims = JwtClaimsSet.builder().issuer("feign-client-example").subject(subject)
            .audience(List.of(audience)).issuedAt(Instant.now().minusSeconds(300))
            .expiresAt(expiration).claim("scope", scope).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims)).getTokenValue();
    }

    HttpResponse<String> request(String method, String path, String token, String json) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (json != null) builder.header("Content-Type", "application/json");
        builder.method(method, json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json));
        return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("security.jwt.public-key", () -> encoded(KEYS.getPublic().getEncoded()));
    }

    @Test
    void requiresValidTokenWithCorrectAudienceAndScope() throws Exception {
        Instant future = Instant.now().plusSeconds(600);
        assertEquals(401, request("GET", "/products/101", null, null).statusCode());
        String valid = token("1001", "feign-example-api", "products:read", future);
        assertEquals(200, request("GET", "/products/101", valid, null).statusCode());
        assertEquals(404, request("GET", "/products/999", valid, null).statusCode());
        assertEquals(403, request("GET", "/products/101",
            token("1001", "feign-example-api", "orders:read", future), null).statusCode());
        assertEquals(401, request("GET", "/products/101",
            token("1001", "wrong-audience", "products:read", future), null).statusCode());
        assertEquals(401, request("GET", "/products/101",
            token("1001", "feign-example-api", "products:read", Instant.now().minusSeconds(180)), null).statusCode());
        // Modify the payload, retaining the original signature.
        var segments = valid.split("\\.");
        segments[1] = Base64.getUrlEncoder().withoutPadding().encodeToString(
            "{\"sub\":\"1002\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertEquals(401, request("GET", "/products/101", String.join(".", segments), null).statusCode());
    }
}
