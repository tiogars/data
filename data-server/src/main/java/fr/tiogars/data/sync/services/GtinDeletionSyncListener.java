package fr.tiogars.data.sync.services;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import fr.tiogars.data.products.GtinsDeleted;

@Component
class GtinDeletionSyncListener {

    private final SyncDeletionEventService deletionEvents;

    GtinDeletionSyncListener(SyncDeletionEventService deletionEvents) {
        this.deletionEvents = deletionEvents;
    }

    @EventListener
    void onGtinsDeleted(GtinsDeleted event) {
        deletionEvents.recordDeletions("gtin", event.ids());
    }
}
