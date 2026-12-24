package com.apps.orders;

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

import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"spring.datasource.url=jdbc:h2:mem:webtest;DB_CLOSE_DELAY=-1", "spring.jpa.hibernate.ddl-auto=create-drop"})
class OrderServiceWebApplicationTests {
    static final String STUB_BODY = "[]";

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


    static final java.util.concurrent.atomic.AtomicReference<String> RELAY = new java.util.concurrent.atomic.AtomicReference<>();
    static final com.sun.net.httpserver.HttpServer STUB = stub();

    static com.sun.net.httpserver.HttpServer stub() {
        try {
            var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                RELAY.set(exchange.getRequestHeaders().getFirst("Authorization"));
                String body = STUB_BODY;
                byte[] bytes = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, bytes.length);
                try (var out = exchange.getResponseBody()) { out.write(bytes); }
            });
            server.start();
            return server;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @org.junit.jupiter.api.AfterAll
    static void stopStub() { STUB.stop(0); }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("security.jwt.public-key", () -> encoded(KEYS.getPublic().getEncoded()));
        registry.add("security.jwt.private-key", () -> encoded(KEYS.getPrivate().getEncoded()));
        registry.add("order.service.url", () -> "http://127.0.0.1:" + STUB.getAddress().getPort());
    }

    @Test
    void registrationLoginOwnershipAndTokenRelay() throws Exception {
        var mapper = JsonMapper.builder().build();
        String registration = """
            {"username":"eswar_test","password":"long-test-password","email":"eswar@example.test"}
            """;
        assertEquals(401, request("GET", "/users/1", null, null).statusCode());
        var registered = request("POST", "/users/register", null, registration);
        assertEquals(201, registered.statusCode(), registered.body());
        var user = mapper.readTree(registered.body());
        assertFalse(user.has("password"));
        long userId = user.get("id").asLong();
        assertEquals(409, request("POST", "/users/register", null, registration).statusCode());
        assertEquals(400, request("POST", "/users/register", null, "{}").statusCode());
        assertEquals(401, request("POST", "/users/login", null,
            "{\"username\":\"eswar_test\",\"password\":\"wrong-password\"}").statusCode());
        var login = request("POST", "/users/login", null,
            "{\"username\":\"eswar_test\",\"password\":\"long-test-password\"}");
        assertEquals(200, login.statusCode(), login.body());
        String jwt = mapper.readTree(login.body()).get("accessToken").asText();
        assertEquals(200, request("GET", "/users/" + userId, jwt, null).statusCode());
        assertEquals(403, request("GET", "/users/" + (userId + 1), jwt, null).statusCode());
        assertEquals(403, request("GET", "/users/orders/" + (userId + 1), jwt, null).statusCode());
        var orders = request("GET", "/users/orders/" + userId, jwt, null);
        assertEquals(200, orders.statusCode(), orders.body());
        assertEquals(userId, mapper.readTree(orders.body()).get("userId").asLong());
        assertTrue(mapper.readTree(orders.body()).get("orders").isArray());
        assertEquals("Bearer " + jwt, RELAY.get());
    }
}
