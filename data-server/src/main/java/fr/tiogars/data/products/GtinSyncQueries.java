package fr.tiogars.data.products;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import fr.tiogars.data.products.gtin.repositories.GtinRepository;

/**
 * API de lecture des changements GTIN pour la synchronisation.
 */
@Service
public class GtinSyncQueries {

    private final GtinRepository repository;

    /**
     * Construit le lecteur des changements GTIN.
     */
    public GtinSyncQueries(GtinRepository repository) {
        this.repository = repository;
    }

    /**
     * Lit une page de changements dans la fenêtre et après la position indiquées.
     */
    public List<GtinSyncItem> findChanges(
        Instant updatedAfter, Instant windowEnd, Instant lastUpdatedAt, String lastId, Pageable pageable
    ) {
        return repository.findSyncPage(updatedAfter, windowEnd, lastUpdatedAt, lastId, pageable).stream()
            .map(entity -> new GtinSyncItem(entity.getId(), entity.getCode(), entity.getDescription(), entity.getUpdatedAt()))
            .toList();
    }

    /**
     * Projection GTIN échangée avec le module de synchronisation.
     */
    public record GtinSyncItem(String id, String code, String description, Instant updatedAt) {
    }
}
