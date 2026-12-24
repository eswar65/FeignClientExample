package com.apps.order;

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
    properties = {"spring.datasource.url=jdbc:h2:mem:ordertest;DB_CLOSE_DELAY=-1", "spring.jpa.hibernate.ddl-auto=create-drop"})
class OrderServiceApplicationTests {
    static final String STUB_BODY = "{\"id\":101,\"name\":\"Laptop\",\"price\":55000}";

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
        registry.add("product.service.url", () -> "http://127.0.0.1:" + STUB.getAddress().getPort());
    }

    @Test
    void createAndReadOnlyOwnedOrders() throws Exception {
        var json = JsonMapper.builder().build();
        String scope = "orders:read orders:write products:read";
        String owner = token("1001", "feign-example-api", scope, Instant.now().plusSeconds(600));
        String other = token("1002", "feign-example-api", scope, Instant.now().plusSeconds(600));
        assertEquals(401, request("GET", "/orders/user/1001", null, null).statusCode());
        assertEquals(400, request("POST", "/orders", owner, "{}").statusCode());
        var created = request("POST", "/orders", owner, "{\"productId\":101}");
        assertEquals(201, created.statusCode(), created.body());
        long id = json.readTree(created.body()).get("orderId").asLong();
        assertEquals("Bearer " + owner, RELAY.get());
        assertEquals(200, request("GET", "/orders/" + id, owner, null).statusCode());
        assertEquals(404, request("GET", "/orders/" + id, other, null).statusCode());
        assertEquals(403, request("GET", "/orders/user/1001", other, null).statusCode());
        var mine = request("GET", "/orders/user/1001", owner, null);
        assertEquals(200, mine.statusCode(), mine.body());
        assertEquals(1, json.readTree(mine.body()).size());
        var theirs = request("GET", "/orders/user/1002", other, null);
        assertEquals(0, json.readTree(theirs.body()).size());
    }
}
