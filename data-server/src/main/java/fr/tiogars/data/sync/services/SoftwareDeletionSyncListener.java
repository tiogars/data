package fr.tiogars.data.sync.services;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import fr.tiogars.data.softwares.AndroidAppsDeleted;
import fr.tiogars.data.softwares.WingetAppDeleted;

@Component
class SoftwareDeletionSyncListener {

    private final SyncDeletionEventService deletionEvents;

    SoftwareDeletionSyncListener(SyncDeletionEventService deletionEvents) {
        this.deletionEvents = deletionEvents;
    }

    @EventListener
    void onAndroidAppsDeleted(AndroidAppsDeleted event) {
        deletionEvents.recordDeletions("android", event.ids());
    }

    @EventListener
    void onWingetAppDeleted(WingetAppDeleted event) {
        deletionEvents.recordDeletion("winget", event.id());
    }
}
