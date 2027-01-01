package fr.tiogars.data.vehicles;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import fr.tiogars.data.vehicles.car.repositories.CarRepository;
import fr.tiogars.data.vehicles.carmileage.repositories.CarMileageRepository;

/**
 * API de lecture des changements de véhicules et de relevés kilométriques.
 */
@Service
public class VehicleSyncQueries {

    private final CarRepository carRepository;
    private final CarMileageRepository mileageRepository;

    /**
     * Construit le lecteur des changements de véhicules.
     */
    public VehicleSyncQueries(CarRepository carRepository, CarMileageRepository mileageRepository) {
        this.carRepository = carRepository;
        this.mileageRepository = mileageRepository;
    }

    /**
     * Lit une page de véhicules dans la fenêtre de synchronisation.
     */
    public List<CarSyncItem> findCarChanges(
        Instant updatedAfter, Instant windowEnd, Instant lastUpdatedAt, String lastId, Pageable pageable
    ) {
        return carRepository.findSyncPage(updatedAfter, windowEnd, lastUpdatedAt, lastId, pageable).stream()
            .map(car -> new CarSyncItem(car.getId(), car.getName(), car.getVehicleRegistrationPlate(),
                car.getDescription(), car.getUpdatedAt()))
            .toList();
    }

    /**
     * Lit une page de relevés dans la fenêtre de synchronisation.
     */
    public List<CarMileageSyncItem> findMileageChanges(
        Instant updatedAfter, Instant windowEnd, Instant lastUpdatedAt, String lastId, Pageable pageable
    ) {
        return mileageRepository.findSyncPage(updatedAfter, windowEnd, lastUpdatedAt, lastId, pageable).stream()
            .map(mileage -> new CarMileageSyncItem(mileage.getId(), mileage.getCar().getId(), mileage.getCar().getName(),
                null, mileage.getReadingAt(), mileage.getOdometerKm(), mileage.getFuelVolumeLiters(),
                mileage.isFullTank(), mileage.getUpdatedAt()))
            .toList();
    }

    /**
     * Projection d'un véhicule pour la synchronisation.
     */
    public record CarSyncItem(
        String id, String name, String vehicleRegistrationPlate, String description, Instant updatedAt
    ) {
    }

    /**
     * Projection d'un relevé pour la synchronisation ; l'immatriculation reste non renseignée.
     */
    public record CarMileageSyncItem(
        String id, String carId, String carName, String vehicleRegistrationPlate, LocalDateTime readingAt,
        Integer odometerKm, BigDecimal fuelVolumeLiters, boolean fullTank, Instant updatedAt
    ) {
    }
}
