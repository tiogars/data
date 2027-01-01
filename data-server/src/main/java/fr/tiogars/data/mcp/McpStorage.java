package fr.tiogars.data.mcp;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.LockModeType;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

final class McpStorage {
    private McpStorage() {
    }

    @Entity(name = "McpPolicy")
    @Table(name = "mcp_policy")
    static class Policy {
        @Id
        Integer id;
        boolean enabled;
    }

    @Entity(name = "McpClient")
    @Table(name = "mcp_client")
    static class Client {
        @Id
        UUID id;
        @Column(nullable = false, length = 100, unique = true)
        String name;
        boolean enabled;
        @ElementCollection(fetch = FetchType.EAGER)
        @CollectionTable(name = "mcp_client_tool", joinColumns = @JoinColumn(name = "client_id"))
        @Enumerated(EnumType.STRING)
        @Column(name = "tool", nullable = false)
        Set<McpTool> tools = new HashSet<>();
    }

    @Entity(name = "McpToken")
    @Table(name = "mcp_token", indexes = @Index(columnList = "clientId"))
    static class Token {
        @Id
        UUID id;
        @Column(nullable = false)
        UUID clientId;
        @Column(nullable = false, unique = true, length = 64)
        String digest;
        @Column(nullable = false)
        Instant issuedAt;
        @Column(nullable = false)
        Instant expiresAt;
        Instant graceUntil;
        Instant revokedAt;

        boolean validAt(Instant now) {
            return revokedAt == null && expiresAt.isAfter(now) && (graceUntil == null || graceUntil.isAfter(now));
        }
    }

    @Entity(name = "McpProposal")
    @Table(name = "mcp_proposal",
        uniqueConstraints = @UniqueConstraint(columnNames = {"clientId", "requestKey"}),
        indexes = @Index(columnList = "status,createdAt"))
    static class Proposal {
        @Id
        UUID id;
        @Column(nullable = false)
        UUID clientId;
        @Column(nullable = false, length = 100)
        String requestKey;
        @Enumerated(EnumType.STRING)
        @Column(nullable = false)
        McpTool tool;
        @Column(nullable = false, columnDefinition = "text")
        String payload;
        @Enumerated(EnumType.STRING)
        @Column(nullable = false)
        McpProposalService.Status status;
        @Column(nullable = false)
        Instant createdAt;
        Instant decidedAt;
        @Column(length = 512)
        String decidedBy;
        @Column(length = 1000)
        String reason;
        String recordId;
    }
}

interface McpPolicies extends JpaRepository<McpStorage.Policy, Integer> {
    @Modifying
    @Query(value = """
        insert into mcp_policy (id, enabled) values (1, :enabled)
        on conflict (id) do update set enabled = excluded.enabled
        """, nativeQuery = true)
    void setEnabled(@Param("enabled") boolean enabled);
}

interface McpClients extends JpaRepository<McpStorage.Client, UUID> {
    boolean existsByNameAndIdNot(String name, UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from McpClient c where c.id = :id")
    Optional<McpStorage.Client> lockById(@Param("id") UUID id);
}

interface McpTokens extends JpaRepository<McpStorage.Token, UUID> {
    Optional<McpStorage.Token> findByDigest(String digest);

    List<McpStorage.Token> findByClientIdAndRevokedAtIsNullAndExpiresAtAfter(UUID clientId, Instant now);

    Optional<McpStorage.Token> findByIdAndClientId(UUID id, UUID clientId);
}

interface McpProposals extends JpaRepository<McpStorage.Proposal, UUID> {
    Optional<McpStorage.Proposal> findByClientIdAndRequestKey(UUID clientId, String requestKey);

    Page<McpStorage.Proposal> findByStatus(McpProposalService.Status status, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from McpProposal p where p.id = :id")
    Optional<McpStorage.Proposal> lockById(@Param("id") UUID id);
}
