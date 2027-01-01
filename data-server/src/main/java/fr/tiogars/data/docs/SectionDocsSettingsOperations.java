package fr.tiogars.data.docs;

import org.springframework.stereotype.Service;

import fr.tiogars.data.docs.section.repositories.SectionRepository;
import fr.tiogars.data.docs.section.services.SectionDocsFilesystemSyncService;

/**
 * Opérations documentaires nécessaires à la configuration des sections racines.
 */
@Service
public class SectionDocsSettingsOperations {

    private final SectionRepository sectionRepository;
    private final SectionDocsFilesystemSyncService filesystemSyncService;

    /**
     * Construit le point d'entrée des paramètres documentaires.
     */
    public SectionDocsSettingsOperations(
        SectionRepository sectionRepository,
        SectionDocsFilesystemSyncService filesystemSyncService
    ) {
        this.sectionRepository = sectionRepository;
        this.filesystemSyncService = filesystemSyncService;
    }

    /**
     * Indique si la section existe et peut servir de racine.
     */
    public SectionStatus getSectionStatus(String sectionId) {
        return sectionRepository.findById(sectionId)
            .map(section -> section.getParent() == null ? SectionStatus.ROOT : SectionStatus.CHILD)
            .orElse(SectionStatus.NOT_FOUND);
    }

    /**
     * Capture l'état documentaire avant la mise à jour et synchronise les fichiers
     * après son succès, dans la transaction de l'appelant.
     */
    public void synchronizeSettingsUpdate(Runnable updateSettings) {
        var previousSnapshots = filesystemSyncService.captureConfiguredRootSnapshots();
        updateSettings.run();
        filesystemSyncService.syncAfterSettingsUpdated(previousSnapshots);
    }

    /**
     * Statut d'une section pour la configuration documentaire.
     */
    public enum SectionStatus {
        ROOT, CHILD, NOT_FOUND
    }
}
