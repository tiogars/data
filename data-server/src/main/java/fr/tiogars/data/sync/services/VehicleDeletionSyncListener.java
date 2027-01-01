package fr.tiogars.data.sync.services;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import fr.tiogars.data.vehicles.CarMileageDeleted;
import fr.tiogars.data.vehicles.CarsDeleted;

@Component
class VehicleDeletionSyncListener {

    private final SyncDeletionEventService deletionEvents;

    VehicleDeletionSyncListener(SyncDeletionEventService deletionEvents) {
        this.deletionEvents = deletionEvents;
    }

    @EventListener
    void onCarsDeleted(CarsDeleted event) {
        deletionEvents.recordDeletions("car", event.ids());
    }

    @EventListener
    void onCarMileageDeleted(CarMileageDeleted event) {
        deletionEvents.recordDeletion("car-mileage", event.id());
    }
}
