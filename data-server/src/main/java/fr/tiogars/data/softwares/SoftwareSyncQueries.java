package fr.tiogars.data.softwares;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import fr.tiogars.data.softwares.android.repositories.AndroidRepository;
import fr.tiogars.data.softwares.winget.repositories.WingetRepository;

/**
 * API de lecture des changements Android et Winget pour la synchronisation.
 */
@Service
public class SoftwareSyncQueries {

    private final AndroidRepository androidRepository;
    private final WingetRepository wingetRepository;

    /**
     * Construit le lecteur des changements logiciels.
     */
    public SoftwareSyncQueries(AndroidRepository androidRepository, WingetRepository wingetRepository) {
        this.androidRepository = androidRepository;
        this.wingetRepository = wingetRepository;
    }

    /**
     * Lit une page des changements Android dans la fenêtre indiquée.
     */
    public List<AndroidSyncItem> findAndroidChanges(
        Instant updatedAfter, Instant windowEnd, Instant lastUpdatedAt, String lastId, Pageable pageable
    ) {
        return androidRepository.findSyncPage(updatedAfter, windowEnd, lastUpdatedAt, lastId, pageable).stream()
            .map(entity -> new AndroidSyncItem(entity.getId(), entity.getName(), entity.getPackageName(),
                new ArrayList<>(entity.getCategory()), entity.getDescription(), entity.getIcon(), entity.getUpdatedAt()))
            .toList();
    }

    /**
     * Lit une page des changements Winget dans la fenêtre indiquée.
     */
    public List<WingetSyncItem> findWingetChanges(
        Instant updatedAfter, Instant windowEnd, Instant lastUpdatedAt, String lastId, Pageable pageable
    ) {
        return wingetRepository.findSyncPage(updatedAfter, windowEnd, lastUpdatedAt, lastId, pageable).stream()
            .map(entity -> new WingetSyncItem(entity.getId(), entity.getName(), entity.getDescription(),
                entity.getWingetId(), entity.getInstallCommand(), new ArrayList<>(entity.getTags()), entity.getUpdatedAt()))
            .toList();
    }

    /**
     * Projection Android échangée avec le module de synchronisation.
     */
    public record AndroidSyncItem(
        String id, String name, String packageName, List<String> category, String description, String icon, Instant updatedAt
    ) {
    }

    /**
     * Projection Winget échangée avec le module de synchronisation.
     */
    public record WingetSyncItem(
        String id, String name, String description, String wingetId, String installCommand, List<String> tags, Instant updatedAt
    ) {
    }
}
