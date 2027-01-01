package fr.tiogars.data.mcp;

import java.util.UUID;

import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

import fr.tiogars.data.mcp.McpProposalService.ProposalPage;
import fr.tiogars.data.mcp.McpProposalService.ProposalView;
import fr.tiogars.data.mcp.McpProposalService.Status;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Revue humaine des propositions envoyees par les agents. */
@RestController
@RequestMapping(McpSecurityConfiguration.REVIEW)
@Tag(name = "mcp-review", description = "Revue des propositions des agents MCP")
public class McpReviewController {
    private final McpProposalService proposals;

    McpReviewController(McpProposalService proposals) {
        this.proposals = proposals;
    }

    @GetMapping
    @Operation(summary = "Lister les propositions par statut")
    public ProposalPage listMcpProposals(@RequestParam(defaultValue = "PENDING") Status status,
        @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return proposals.list(status, page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter une proposition MCP")
    public ProposalView getMcpProposal(@PathVariable UUID id) {
        return proposals.get(id);
    }

    @PostMapping("/{id}/approve")
    @Operation(summary = "Approuver une proposition et creer l'enregistrement")
    public ProposalView approveMcpProposal(@PathVariable UUID id, JwtAuthenticationToken actor) {
        return proposals.approve(id, McpAdminController.identity(actor));
    }

    @PostMapping("/{id}/reject")
    @Operation(summary = "Refuser une proposition avec un motif")
    public ProposalView rejectMcpProposal(@PathVariable UUID id, @RequestBody RejectForm form,
        JwtAuthenticationToken actor) {
        return proposals.reject(id, form.reason(), McpAdminController.identity(actor));
    }

    @Schema(description = "Motif obligatoire du refus de la proposition.")
    public record RejectForm(String reason) {}
}
