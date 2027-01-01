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
    private static final String ADMIN = "/mcp-admin";
    private static final String CLIENTS = ADMIN + "/clients";
    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort int port;
    @Autowired UserAccountCreationService accounts;
    @Autowired AuthTokenService tokens;
    @Autowired JdbcTemplate jdbc;

    private String admin;

    @BeforeEach
    void setUp() throws Exception {
        admin = user("ADMIN");
        send("PUT", ADMIN + "/state", admin, Map.of("enabled", false), 204);
    }

    @Test
    void shouldIsolateRolesAndLimitTheToolCatalogWhenClientHasOnlyBrandPermission() throws Exception {
        String client = client(List.of("BRAND"));
        String token = rotate(client, false);
        send("POST", "/mcp", token, rpc("tools/list", Map.of()), 401);
        send("PUT", ADMIN + "/state", admin, Map.of("enabled", true), 204);
        send("POST", "/mcp", null, rpc("tools/list", Map.of()), 401);
        send("POST", "/mcp", admin, rpc("tools/list", Map.of()), 401);
        send("GET", ADMIN, token, null, 401);
        send("GET", ADMIN, user("USER"), null, 403);
        send("GET", "/mcp-review", admin, null, 404);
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
            .containsExactlyInAnyOrder("create_brand", "get_brand", "update_brand", "delete_brand", "search_brand");
        assertThat(tool(token, "delete_gtin", Map.of("id", "denied"))
            .path("isError").asBoolean()).isTrue();
        send("POST", "/mcp", token, rpc("tools/list", Map.of("padding", "x".repeat(17_000))), 413);

        send("PUT", CLIENTS + "/" + client, admin, Map.of(
            "name", "Restricted " + UUID.randomUUID(), "enabled", true, "tools", List.of()), 200);
        assertThat(call(token, "tools/list", Map.of()).path("result").path("tools").size()).isZero();
        assertThat(tool(token, "create_brand", Map.of("name", "denied")).path("isError").asBoolean()).isTrue();

        send("PUT", CLIENTS + "/" + client, admin, Map.of(
            "name", "Disabled " + UUID.randomUUID(), "enabled", false, "tools", List.of("BRAND")), 200);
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
    void shouldApplyDirectCrudAndSearchWhenAllThreeDomainsAreGranted() throws Exception {
        String client = client(List.of("BRAND", "BRICK", "GTIN"));
        String token = rotate(client, false);
        send("PUT", ADMIN + "/state", admin, Map.of("enabled", true), 204);
        String suffix = UUID.randomUUID().toString();
        verifyCrud(token, "brand", "name", "description", suffix);
        verifyCrud(token, "brick", "number", "title", suffix);
        verifyCrud(token, "gtin", "code", "description", suffix);
        var invalidPage = call(token, "tools/call",
            Map.of("name", "search_brand", "arguments", Map.of("size", 51)));
        assertThat(invalidPage.has("error") || invalidPage.path("result").path("isError").asBoolean()).isTrue();
    }

    @Test
    void shouldExposeAndPreserveBrickImageWhenUsingMcp() throws Exception {
        String client = client(List.of("BRICK"));
        String token = rotate(client, false);
        send("PUT", ADMIN + "/state", admin, Map.of("enabled", true), 204);
        String number = UUID.randomUUID().toString();
        String image = "https://images.brickset.com/sets/images/10311-1.jpg";
        String replacement = "https://example.com/brick.jpg";

        var tools = call(token, "tools/list", Map.of()).path("result").path("tools");
        for (String name : List.of("create_brick", "update_brick")) {
            var schema = StreamSupport.stream(tools.spliterator(), false)
                .filter(item -> name.equals(item.path("name").asString())).findFirst().orElseThrow().path("inputSchema");
            assertThat(schema.path("properties").path("image").path("type").asString()).isEqualTo("string");
            assertThat(schema.path("required").toString()).doesNotContain("\"image\"");
        }

        var created = data(tool(token, "create_brick", Map.of("number", number, "title", "Orchid", "image", image)));
        String id = created.path("id").asString();
        assertThat(created.path("image").asString()).isEqualTo(image);
        assertThat(json(send("GET", "/brick/" + id, admin, null, 200)).path("imageBase64").asString()).isEqualTo(image);
        assertThat(data(tool(token, "get_brick", Map.of("id", id))).path("image").asString()).isEqualTo(image);
        assertThat(data(tool(token, "search_brick", Map.of("query", number))).path("items").get(0)
            .path("image").asString()).isEqualTo(image);
        assertThat(data(tool(token, "update_brick", Map.of("id", id, "number", number, "title", "Updated")))
            .path("image").asString()).isEqualTo(image);
        assertThat(data(tool(token, "update_brick", Map.of("id", id, "number", number, "title", "Updated",
            "image", replacement))).path("image").asString()).isEqualTo(replacement);
        assertThat(data(tool(token, "update_brick", Map.of("id", id, "number", number, "title", "Updated",
            "image", ""))).path("image").isNull()).isTrue();
        assertThat(data(tool(token, "get_brick", Map.of("id", id))).path("image").isNull()).isTrue();

        var withoutImage = data(tool(token, "create_brick", Map.of("number", UUID.randomUUID().toString(), "title", "No image")));
        assertThat(withoutImage.path("image").isNull()).isTrue();

        String uploaded = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAUA";
        String uploadedNumber = UUID.randomUUID().toString();
        String uploadedId = json(send("POST", "/brick", admin, Map.of("number", uploadedNumber, "title", "Upload",
            "imageBase64", uploaded), 200)).path("id").asString();
        assertThat(data(tool(token, "get_brick", Map.of("id", uploadedId))).path("image").asString()).isEqualTo(uploaded);
        assertThat(data(tool(token, "update_brick", Map.of("id", uploadedId, "number", uploadedNumber, "title", "Upload")))
            .path("image").asString()).isEqualTo(uploaded);
    }

    private void verifyCrud(String token, String domain, String key, String field, String value) throws Exception {
        var created = data(tool(token, "create_" + domain, Map.of(key, value, field, "Initial")));
        String id = created.path("id").asString();
        assertThat(id).isNotBlank();
        var read = data(tool(token, "get_" + domain, Map.of("id", id)));
        assertThat(read.path(field).asString()).isEqualTo("Initial");
        var updated = data(tool(token, "update_" + domain, Map.of("id", id, key, value, field, "Modifie")));
        assertThat(updated.path(field).asString()).isEqualTo("Modifie");
        var found = data(tool(token, "search_" + domain, Map.of("query", value, "size", 1)));
        assertThat(found.path("items").get(0).path("id").asString()).isEqualTo(id);
        assertThat(data(tool(token, "delete_" + domain, Map.of("id", id))).path("deleted").asBoolean()).isTrue();
        assertThat(tool(token, "get_" + domain, Map.of("id", id)).path("isError").asBoolean()).isTrue();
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

    private static JsonNode data(JsonNode result) {
        assertThat(result.path("isError").asBoolean()).as("%s", result).isFalse();
        return result.path("structuredContent").path("result");
    }

    private JsonNode tool(String token, String name, Map<String, Object> arguments) throws Exception {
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
