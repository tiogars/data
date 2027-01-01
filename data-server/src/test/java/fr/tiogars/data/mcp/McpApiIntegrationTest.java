package fr.tiogars.data.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.StreamSupport;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

import fr.tiogars.data.settings.auth.services.AuthTokenService;
import fr.tiogars.data.settings.useraccount.forms.UserAccountCreationForm;
import fr.tiogars.data.settings.useraccount.services.UserAccountCreationService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class McpApiIntegrationTest {
    private static final JsonMapper JSON = new JsonMapper();
    private static final String REVIEW = "/mcp-review";
    private static final String ADMIN = "/mcp-admin";
    private static final String CLIENTS = ADMIN + "/clients";
    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort int port;
    @Autowired UserAccountCreationService accounts;
    @Autowired AuthTokenService tokens;
    @Autowired JdbcTemplate jdbc;

    private String admin;
    private String reviewer;

    @BeforeEach
    void setUp() throws Exception {
        admin = user("ADMIN");
        reviewer = user("MCP_REVIEWER");
        send("PUT", ADMIN + "/state", admin, Map.of("enabled", false), 204);
    }

    @Test
    void shouldIsolateRolesAndLimitTheToolCatalogWhenClientHasOnlyBrandPermission() throws Exception {
        String client = client(List.of("PROPOSE_BRAND"));
        String token = rotate(client, false);
        send("POST", "/mcp", token, rpc("tools/list", Map.of()), 401);
        send("PUT", ADMIN + "/state", admin, Map.of("enabled", true), 204);
        send("POST", "/mcp", null, rpc("tools/list", Map.of()), 401);
        send("POST", "/mcp", admin, rpc("tools/list", Map.of()), 401);
        send("GET", REVIEW, token, null, 401);
        send("GET", ADMIN, reviewer, null, 403);
        send("GET", REVIEW, admin, null, 403);
        send("GET", "/brand/list", token, null, 403);
        send("POST", "/user-account", user("USER"), Map.of(), 403);
        HttpRequest crossOrigin = request("POST", "/mcp", token, rpc("tools/list", Map.of()))
            .header("Origin", "https://untrusted.example").build();
        assertThat(http.send(crossOrigin, HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(403);

        var initialization = call(token, "initialize", Map.of("protocolVersion", "2025-11-25", "capabilities", Map.of(),
            "clientInfo", Map.of("name", "integration-test", "version", "1")));
        assertThat(initialization.path("result").path("serverInfo").path("name").asString()).isEqualTo("data-mcp");
        var result = call(token, "tools/list", Map.of()).path("result").path("tools");
        assertThat(StreamSupport.stream(result.spliterator(), false).map(tool -> tool.path("name").asString()))
            .containsExactly("propose_brand");
        assertThat(propose(token, "propose_gtin", Map.of("code", "123", "requestKey", "denied"))
            .path("isError").asBoolean()).isTrue();
        send("POST", "/mcp", token, rpc("tools/list", Map.of("padding", "x".repeat(17_000))), 413);

        send("PUT", CLIENTS + "/" + client, admin, Map.of(
            "name", "Disabled " + UUID.randomUUID(), "enabled", false, "tools", List.of("PROPOSE_BRAND")), 200);
        send("POST", "/mcp", token, rpc("tools/list", Map.of()), 401);
    }

    @Test
    void shouldRenewRevokeAndExpireTokensWithoutRetainingPlaintext() throws Exception {
        String client = client(List.of());
        send("PUT", ADMIN + "/state", admin, Map.of("enabled", true), 204);
        String original = rotate(client, false);
        String next = rotate(client, true);
        send("POST", "/mcp", original, rpc("tools/list", Map.of()), 200);
        send("POST", "/mcp", next, rpc("tools/list", Map.of()), 200);

        JsonNode read = json(send("GET", ADMIN, admin, null, 200));
        assertThat(read.toString()).doesNotContain(original, next, "\"digest\"");
        var views = StreamSupport.stream(read.path("clients").spliterator(), false)
            .filter(item -> client.equals(item.path("id").asString())).findFirst().orElseThrow().path("tokens");
        assertThat(views.size()).isEqualTo(2);
        String oldId = views.get(1).path("id").asString();
        String newId = views.get(0).path("id").asString();
        var graceUntil = Instant.parse(views.get(1).path("graceUntil").asString());
        assertThat(graceUntil).isBetween(Instant.now(), Instant.now().plus(15, ChronoUnit.MINUTES));
        jdbc.update("update mcp_token set grace_until = now() - interval '1 second' where id = ?", UUID.fromString(oldId));
        send("POST", "/mcp", original, rpc("tools/list", Map.of()), 401);
        send("DELETE", CLIENTS + "/" + client + "/tokens/" + newId, admin, null, 204);
        send("POST", "/mcp", next, rpc("tools/list", Map.of()), 401);
        String fresh = rotate(client, false);
        jdbc.update("update mcp_token set expires_at = now() - interval '1 second' where client_id = ?", UUID.fromString(client));
        send("POST", "/mcp", fresh, rpc("tools/list", Map.of()), 401);
        assertThat(jdbc.queryForList("select digest from mcp_token where client_id = ?", String.class, UUID.fromString(client)))
            .allMatch(digest -> digest.matches("[0-9a-f]{64}"));
    }

    @Test
    void shouldCreateOnlyOnApprovalAndRejectConcurrentOrInvalidDecisions() throws Exception {
        String client = client(List.of("PROPOSE_BRAND", "PROPOSE_BRICK", "PROPOSE_GTIN"));
        String token = rotate(client, false);
        send("PUT", ADMIN + "/state", admin, Map.of("enabled", true), 204);
        String suffix = UUID.randomUUID().toString();
        Map<String, Object> brand = Map.of("name", suffix, "requestKey", "brand");
        String proposedBrand = id(propose(token, "propose_brand", brand));
        assertThat(id(propose(token, "propose_brand", brand))).isEqualTo(proposedBrand);
        assertThat(propose(token, "propose_brand", Map.of("name", "different", "requestKey", "brand"))
            .path("isError").asBoolean()).isTrue();
        String proposedBrick = id(propose(token, "propose_brick", Map.of(
            "number", suffix, "title", "Test", "tags", List.of("Test"), "requestKey", "brick")));
        String proposedGtin = id(propose(token, "propose_gtin", Map.of("code", suffix, "requestKey", "gtin")));
        assertThat(count("brand", "name", suffix)).isZero();
        assertThat(count("brick", "number", suffix)).isZero();
        assertThat(count("gtin", "code", suffix)).isZero();
        assertThat(json(send("GET", REVIEW + "?status=PENDING&page=0&size=100", reviewer, null, 200))
            .path("total").asInt()).isGreaterThanOrEqualTo(3);

        var approval = request("POST", REVIEW + "/" + proposedBrand + "/approve", reviewer, null).build();
        var first = http.sendAsync(approval, HttpResponse.BodyHandlers.ofString());
        var second = http.sendAsync(approval, HttpResponse.BodyHandlers.ofString());
        CompletableFuture.allOf(first, second).join();
        assertThat(List.of(first.join().statusCode(), second.join().statusCode())).containsExactlyInAnyOrder(200, 409);
        approve(proposedBrick);
        approve(proposedGtin);
        assertThat(count("brand", "name", suffix)).isEqualTo(1);
        assertThat(count("brick", "number", suffix)).isEqualTo(1);
        assertThat(count("gtin", "code", suffix)).isEqualTo(1);

        String duplicate = id(propose(token, "propose_brand", Map.of("name", suffix, "requestKey", "duplicate")));
        send("POST", REVIEW + "/" + duplicate + "/approve", reviewer, null, 400);
        assertThat(json(send("GET", REVIEW + "/" + duplicate, reviewer, null, 200)).path("status").asString())
            .isEqualTo("PENDING");
        send("PUT", ADMIN + "/state", admin, Map.of("enabled", false), 204);
        var rejected = json(send("POST", REVIEW + "/" + duplicate + "/reject", reviewer,
            Map.of("reason", "Doublon confirme."), 200));
        assertThat(rejected.path("status").asString()).isEqualTo("REJECTED");
        assertThat(rejected.path("reason").asString()).isEqualTo("Doublon confirme.");
    }

    private void approve(String proposalId) throws Exception {
        var result = json(send("POST", REVIEW + "/" + proposalId + "/approve", reviewer, null, 200));
        assertThat(result.path("status").asString()).isEqualTo("APPROVED");
        assertThat(result.path("recordId").asString()).isNotBlank();
    }

    private int count(String table, String column, String value) {
        return jdbc.queryForObject("select count(*) from " + table + " where " + column + " = ?", Integer.class, value);
    }

    private String user(String role) {
        var form = new UserAccountCreationForm();
        form.setUsername("mcp-" + UUID.randomUUID());
        form.setPassword("isolated-test-password");
        form.setRole(role);
        var account = accounts.createUserAccount(form);
        return tokens.issueToken(account.getId(), account.getUsername(), account.getRole()).value();
    }

    private String client(List<String> tools) throws Exception {
        return json(send("POST", CLIENTS, admin, Map.of("name", "MCP " + UUID.randomUUID(),
            "enabled", true, "tools", tools), 200)).path("id").asString();
    }

    private String rotate(String client, boolean overlap) throws Exception {
        var response = send("POST", CLIENTS + "/" + client + "/tokens", admin, Map.of("keepPrevious", overlap), 200);
        assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        return json(response).path("value").asString();
    }

    private static String id(JsonNode result) {
        var receipt = result.path("structuredContent");
        assertThat(receipt.path("status").asString()).isEqualTo("PENDING");
        return receipt.path("id").asString();
    }

    private JsonNode propose(String token, String name, Map<String, Object> arguments) throws Exception {
        return call(token, "tools/call", Map.of("name", name, "arguments", arguments)).path("result");
    }

    private JsonNode call(String token, String method, Map<String, Object> parameters) throws Exception {
        return json(send("POST", "/mcp", token, rpc(method, parameters), 200));
    }

    private static Map<String, Object> rpc(String method, Map<String, Object> parameters) {
        return Map.of("jsonrpc", "2.0", "id", 1, "method", method, "params", parameters);
    }

    private HttpResponse<String> send(String method, String path, String token, Object body, int expected) throws Exception {
        var response = http.send(request(method, path, token, body).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("%s %s", method, path).isEqualTo(expected);
        return response;
    }

    private HttpRequest.Builder request(String method, String path, String token, Object body) {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .header("Accept", "application/json, text/event-stream");
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        return request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
            : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
    }

    private static JsonNode json(HttpResponse<String> response) {
        return JSON.readTree(response.body());
    }
}
