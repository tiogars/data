package fr.tiogars.data.mcp;

import static fr.tiogars.data.common.validation.TextValidationUtils.requireText;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import fr.tiogars.data.games.BrickCreation;
import fr.tiogars.data.mcp.McpAccessService.Agent;
import fr.tiogars.data.mcp.McpStorage.Proposal;
import fr.tiogars.data.products.ProductCreation;
import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.ObjectMapper;

/** Enregistre les propositions et applique une decision humaine atomique. */
@Service
public class McpProposalService {
    private static final Logger LOG = LoggerFactory.getLogger(McpProposalService.class);
    private final McpAccessService access;
    private final McpClients clients;
    private final McpProposals proposals;
    private final ObjectMapper mapper;
    private final ProductCreation products;
    private final BrickCreation bricks;

    McpProposalService(McpAccessService access, McpClients clients, McpProposals proposals, ObjectMapper mapper,
        ProductCreation products, BrickCreation bricks) {
        this.access = access;
        this.clients = clients;
        this.proposals = proposals;
        this.mapper = mapper;
        this.products = products;
        this.bricks = bricks;
    }

    @Transactional
    public Receipt submit(Agent agent, McpTool tool, Map<String, Object> arguments) {
        var client = clients.lockById(agent.clientId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Client MCP non autorise."));
        access.requireTool(agent, client, tool);
        String key = required(arguments, "requestKey", 100);
        Payload payload = switch (tool) {
            case PROPOSE_GTIN -> new Payload(required(arguments, "code", 255), null, null, null,
                optional(arguments, "description", 255), null);
            case PROPOSE_BRICK -> new Payload(null, required(arguments, "number", 255),
                required(arguments, "title", 255), null, null, tags(arguments));
            case PROPOSE_BRAND -> new Payload(null, null, null, required(arguments, "name", 255),
                optional(arguments, "description", 255), null);
        };
        var existing = proposals.findByClientIdAndRequestKey(client.id, key);
        if (existing.isPresent()) {
            Proposal previous = existing.orElseThrow();
            if (previous.tool != tool || !payload.equals(payload(previous))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Cle de requete deja utilisee pour une autre proposition.");
            }
            return new Receipt(previous.id, previous.status);
        }
        Proposal proposal = new Proposal();
        proposal.id = UUID.randomUUID();
        proposal.clientId = client.id;
        proposal.requestKey = key;
        proposal.tool = tool;
        proposal.payload = mapper.writeValueAsString(payload);
        proposal.status = Status.PENDING;
        proposal.createdAt = Instant.now();
        proposals.saveAndFlush(proposal);
        LOG.info("MCP proposal submitted client={} tool={} proposal={}", client.id, tool, proposal.id);
        return new Receipt(proposal.id, proposal.status);
    }

    @Transactional(readOnly = true)
    public ProposalPage list(Status status, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Pagination invalide (1 a 100 propositions par page).");
        }
        var rows = proposals.findByStatus(status, PageRequest.of(page, size,
            Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        return new ProposalPage(rows.map(this::view).getContent(), rows.getTotalElements(), rows.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ProposalView get(UUID id) {
        return view(proposals.findById(id).orElseThrow(McpProposalService::notFound));
    }

    @Transactional
    public ProposalView approve(UUID id, String actor) {
        Proposal proposal = pending(id);
        Payload payload = payload(proposal);
        proposal.recordId = switch (proposal.tool) {
            case PROPOSE_GTIN -> products.createGtin(payload.code(), payload.description());
            case PROPOSE_BRICK -> bricks.create(payload.number(), payload.title(), payload.tags());
            case PROPOSE_BRAND -> products.createBrand(payload.name(), payload.description());
        };
        return decide(proposal, Status.APPROVED, actor);
    }

    @Transactional
    public ProposalView reject(UUID id, String reason, String actor) {
        String text = requireText(reason, "Le motif du refus est obligatoire.");
        if (text.length() > 1000 || text.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("Le motif du refus est invalide (1000 caracteres maximum).");
        }
        Proposal proposal = pending(id);
        proposal.reason = text;
        return decide(proposal, Status.REJECTED, actor);
    }

    private ProposalView decide(Proposal proposal, Status status, String actor) {
        proposal.status = status;
        proposal.decidedAt = Instant.now();
        proposal.decidedBy = actor;
        proposals.flush();
        LOG.info("MCP proposal decided actor={} proposal={} status={}", actor, proposal.id, status);
        return view(proposal);
    }

    private Proposal pending(UUID id) {
        Proposal proposal = proposals.lockById(id).orElseThrow(McpProposalService::notFound);
        if (proposal.status != Status.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette proposition a deja ete traitee.");
        }
        return proposal;
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Proposition MCP introuvable.");
    }

    private Payload payload(Proposal proposal) {
        return mapper.readValue(proposal.payload, Payload.class);
    }

    private ProposalView view(Proposal proposal) {
        return new ProposalView(proposal.id, proposal.clientId, proposal.tool, payload(proposal), proposal.status,
            proposal.createdAt, proposal.decidedAt, proposal.decidedBy, proposal.reason, proposal.recordId);
    }

    private static String required(Map<String, Object> arguments, String field, int max) {
        return requireText(optional(arguments, field, max), "Champ obligatoire : " + field + ".");
    }

    private static String optional(Map<String, Object> arguments, String field, int max) {
        Object value = arguments.get(field);
        if (value == null) {
            return null;
        }
        if (!(value instanceof String text) || text.length() > max || text.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("Champ invalide : " + field + ".");
        }
        return text.isBlank() ? null : text.trim();
    }

    private static List<String> tags(Map<String, Object> arguments) {
        Object value = arguments.get("tags");
        if (value == null) {
            return List.of();
        }
        if (!(value instanceof List<?> list) || list.size() > 30) {
            throw new IllegalArgumentException("Au maximum 30 etiquettes sont acceptees.");
        }
        return list.stream().map(tag -> {
            if (!(tag instanceof String text) || text.isBlank() || text.length() > 100
                || text.contains(",") || text.indexOf('\0') >= 0) {
                throw new IllegalArgumentException("Etiquette de brique invalide.");
            }
            return text.trim();
        }).toList();
    }

    /** Statut d'une proposition soumise a la revue humaine. */
    public enum Status { PENDING, APPROVED, REJECTED }

    @Schema(description = "Identifiant et statut de la proposition deposee.")
    public record Receipt(UUID id, Status status) {}

    @Schema(description = "Champs proposes ; seuls les champs du domaine selectionne sont renseignes.")
    public record Payload(String code, String number, String title, String name, String description, List<String> tags) {}

    @Schema(description = "Proposition et decision eventuelle.")
    public record ProposalView(UUID id, UUID clientId, McpTool tool, Payload payload, Status status, Instant createdAt,
        Instant decidedAt, String decidedBy, String reason, String recordId) {}

    @Schema(description = "Page de propositions filtrees par statut.")
    public record ProposalPage(List<ProposalView> items, long total, int totalPages) {}
}
