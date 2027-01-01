package fr.tiogars.data.vehicles.car.services;

import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import fr.tiogars.data.common.exceptions.DataNotFoundException;
import fr.tiogars.data.vehicles.CarsDeleted;
import fr.tiogars.data.vehicles.car.repositories.CarRepository;

@Service
public class CarDeleteOneService {

    private final CarRepository carRepository;
    private final ApplicationEventPublisher events;

    public CarDeleteOneService(CarRepository carRepository, ApplicationEventPublisher events) {
        this.carRepository = carRepository;
        this.events = events;
    }

    public void deleteCar(String id) {
        if (!carRepository.existsById(id)) {
            throw new DataNotFoundException("Voiture non trouvee pour l'id: " + id);
        }
        carRepository.deleteById(id);
        events.publishEvent(new CarsDeleted(List.of(id)));
    }
}
