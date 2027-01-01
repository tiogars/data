package fr.tiogars.data.mcp;

import static fr.tiogars.data.common.validation.TextValidationUtils.requireText;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import fr.tiogars.data.mcp.McpStorage.Client;
import fr.tiogars.data.mcp.McpStorage.Token;
import io.swagger.v3.oas.annotations.media.Schema;

/** Gere la politique locale et les identifiants opaques du serveur MCP. */
@Service
public class McpAccessService {
    private static final Logger LOG = LoggerFactory.getLogger(McpAccessService.class);
    private static final Pattern BEARER = Pattern.compile("(?i:Bearer) (mcp_[A-Za-z0-9_-]{43})");
    private static final SecureRandom RANDOM = new SecureRandom();
    private final McpPolicies policies;
    private final McpClients clients;
    private final McpTokens tokens;

    McpAccessService(McpPolicies policies, McpClients clients, McpTokens tokens) {
        this.policies = policies;
        this.clients = clients;
        this.tokens = tokens;
    }

    @Transactional(readOnly = true)
    public State state() {
        Instant now = Instant.now();
        return new State(enabled(), clients.findAll(Sort.by("name")).stream().map(client -> view(client, now)).toList());
    }

    @Transactional
    public void setEnabled(boolean enabled, String actor) {
        policies.setEnabled(enabled);
        LOG.info("MCP policy actor={} enabled={}", actor, enabled);
    }

    @Transactional
    public ClientView saveClient(UUID id, ClientForm form, String actor) {
        String name = requireText(form.name(), "Le nom du client MCP est obligatoire.");
        if (name.length() > 100 || name.chars().anyMatch(Character::isISOControl)
            || form.enabled() == null || form.tools() == null || form.tools().stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Parametres du client MCP invalides.");
        }
        Client client = id == null ? new Client() : lockClient(id);
        if (id == null) {
            client.id = UUID.randomUUID();
        }
        if (clients.existsByNameAndIdNot(name, client.id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce nom de client MCP est deja utilise.");
        }
        client.name = name;
        client.enabled = form.enabled();
        client.tools.clear();
        client.tools.addAll(form.tools());
        client = clients.saveAndFlush(client);
        LOG.info("MCP client policy actor={} client={} enabled={} tools={}", actor, client.id, client.enabled,
            client.tools);
        return view(client, Instant.now());
    }

    @Transactional
    public IssuedToken rotate(UUID clientId, boolean keepPrevious, String actor) {
        lockClient(clientId);
        Instant now = Instant.now();
        for (Token token : tokens.findByClientIdAndRevokedAtIsNullAndExpiresAtAfter(clientId, now)) {
            if (keepPrevious && token.graceUntil == null) {
                Instant grace = now.plus(Duration.ofMinutes(15));
                token.graceUntil = grace.isBefore(token.expiresAt) ? grace : token.expiresAt;
            } else {
                token.revokedAt = now;
            }
        }
        byte[] secret = new byte[32];
        RANDOM.nextBytes(secret);
        String value = "mcp_" + Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
        Token token = new Token();
        token.id = UUID.randomUUID();
        token.clientId = clientId;
        token.digest = digest(value);
        token.issuedAt = now;
        token.expiresAt = now.plus(Duration.ofDays(90));
        tokens.saveAndFlush(token);
        LOG.info("MCP token issued actor={} client={} tokenId={} overlap={}", actor, clientId, token.id, keepPrevious);
        return new IssuedToken(value, token.expiresAt);
    }

    @Transactional
    public void revoke(UUID clientId, UUID tokenId, String actor) {
        lockClient(clientId);
        Token token = tokens.findByIdAndClientId(tokenId, clientId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Jeton MCP introuvable."));
        if (token.revokedAt == null) {
            token.revokedAt = Instant.now();
            LOG.info("MCP token revoked actor={} client={} tokenId={}", actor, clientId, tokenId);
        }
    }

    @Transactional(readOnly = true)
    public Optional<Agent> authenticate(String authorization) {
        if (authorization == null || authorization.length() > 54) {
            return Optional.empty();
        }
        var matcher = BEARER.matcher(authorization);
        if (!matcher.matches() || !enabled()) {
            return Optional.empty();
        }
        return tokens.findByDigest(digest(matcher.group(1)))
            .filter(token -> token.validAt(Instant.now()))
            .flatMap(token -> clients.findById(token.clientId)
                .filter(client -> client.enabled)
                .map(client -> new Agent(client.id, token.id, Set.copyOf(client.tools))));
    }

    void requireTool(Agent agent, McpTool tool) {
        Client client = lockClient(agent.clientId());
        if (!enabled() || !client.enabled || !client.tools.contains(tool)
            || tokens.findByIdAndClientId(agent.tokenId(), client.id).filter(token -> token.validAt(Instant.now())).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Outil MCP non autorise.");
        }
    }

    private boolean enabled() {
        return policies.findById(1).map(policy -> policy.enabled).orElse(false);
    }

    private Client lockClient(UUID id) {
        return clients.lockById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Client MCP introuvable."));
    }

    private ClientView view(Client client, Instant now) {
        List<TokenView> active = tokens.findByClientIdAndRevokedAtIsNullAndExpiresAtAfter(client.id, now).stream()
            .filter(token -> token.validAt(now))
            .sorted(Comparator.comparing((Token token) -> token.issuedAt).reversed())
            .map(token -> new TokenView(token.id, token.expiresAt, token.graceUntil)).toList();
        return new ClientView(client.id, client.name, client.enabled, Set.copyOf(client.tools), active);
    }

    private static String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 indisponible.", exception);
        }
    }

    /** Identite authentifiee transmise au transport, sans jeton brut. */
    public record Agent(UUID clientId, UUID tokenId, Set<McpTool> tools) {}

    @Schema(description = "Politique MCP et clients declares.")
    public record State(boolean enabled, List<ClientView> clients) {}

    @Schema(description = "Nom, activation et liste des outils du client.")
    public record ClientForm(
        @Schema(description = "Nom unique du client.", example = "n8n-production", maxLength = 100, requiredMode = Schema.RequiredMode.REQUIRED)
        String name,
        @Schema(description = "Autoriser les jetons de ce client.", example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
        Boolean enabled,
        @Schema(description = "Domaines autorises pour le CRUD et la recherche ; vide par defaut.", example = "[\"BRAND\"]",
            requiredMode = Schema.RequiredMode.REQUIRED)
        Set<McpTool> tools
    ) {}

    @Schema(description = "Politique du client et metadonnees de ses jetons utilisables.")
    public record ClientView(UUID id, String name, boolean enabled, Set<McpTool> tools, List<TokenView> tokens) {}

    @Schema(description = "Metadonnees non secretes d'un jeton actif.")
    public record TokenView(UUID id, Instant expiresAt, Instant graceUntil) {}

    @Schema(description = "Jeton Bearer a copier lors de cette reponse unique.")
    public record IssuedToken(String value, Instant expiresAt) {
        @Override
        public String toString() {
            return "IssuedToken[expiresAt=" + expiresAt + "]";
        }
    }
}
