package fr.tiogars.data.mcp;

import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

import fr.tiogars.data.mcp.McpAccessService.ClientForm;
import fr.tiogars.data.mcp.McpAccessService.ClientView;
import fr.tiogars.data.mcp.McpAccessService.IssuedToken;
import fr.tiogars.data.mcp.McpAccessService.State;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Parametrage administratif du serveur MCP. */
@RestController
@RequestMapping(McpSecurityConfiguration.ADMIN)
@Tag(name = "mcp-admin", description = "Configuration et identifiants du serveur MCP")
public class McpAdminController {
    private final McpAccessService access;

    McpAdminController(McpAccessService access) {
        this.access = access;
    }

    @GetMapping
    @Operation(summary = "Consulter la politique MCP et les clients")
    public State getMcpState() {
        return access.state();
    }

    @PutMapping("/state")
    @Operation(summary = "Activer ou desactiver le serveur MCP")
    public ResponseEntity<Void> setMcpState(@RequestBody EnabledForm form, JwtAuthenticationToken actor) {
        if (form.enabled() == null) {
            throw new IllegalArgumentException("L'activation doit etre renseignee.");
        }
        access.setEnabled(form.enabled(), identity(actor));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/clients")
    @Operation(summary = "Declarer un client MCP")
    public ClientView createMcpClient(@RequestBody ClientForm form, JwtAuthenticationToken actor) {
        return access.saveClient(null, form, identity(actor));
    }

    @PutMapping("/clients/{clientId}")
    @Operation(summary = "Modifier la politique d'un client MCP")
    public ClientView updateMcpClient(@PathVariable UUID clientId, @RequestBody ClientForm form,
        JwtAuthenticationToken actor) {
        return access.saveClient(clientId, form, identity(actor));
    }

    @PostMapping("/clients/{clientId}/tokens")
    @Operation(summary = "Generer ou renouveler un jeton (affichage unique)")
    public ResponseEntity<IssuedToken> rotateMcpToken(@PathVariable UUID clientId, @RequestBody RotateForm form,
        JwtAuthenticationToken actor) {
        var token = access.rotate(clientId, form.keepPrevious(), identity(actor));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(token);
    }

    @DeleteMapping("/clients/{clientId}/tokens/{tokenId}")
    @Operation(summary = "Revoquer immediatement un jeton")
    public ResponseEntity<Void> revokeMcpToken(@PathVariable UUID clientId, @PathVariable UUID tokenId,
        JwtAuthenticationToken actor) {
        access.revoke(clientId, tokenId, identity(actor));
        return ResponseEntity.noContent().build();
    }

    static String identity(JwtAuthenticationToken actor) {
        String accountId = actor.getToken().getClaimAsString("account_id");
        return actor.getToken().getClaimAsString("iss") + "#" + (accountId == null ? actor.getName() : accountId);
    }

    @Schema(description = "Activation globale du serveur MCP.")
    public record EnabledForm(Boolean enabled) {}

    @Schema(description = "Autoriser un chevauchement de 15 minutes pour l'ancien jeton.")
    public record RotateForm(boolean keepPrevious) {}
}
