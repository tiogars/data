package fr.tiogars.data.vehicles.car.services;

import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import fr.tiogars.data.vehicles.CarsDeleted;
import fr.tiogars.data.vehicles.car.repositories.CarRepository;

@Service
public class CarDeleteAllService {

    private final CarRepository carRepository;
    private final ApplicationEventPublisher events;

    public CarDeleteAllService(CarRepository carRepository, ApplicationEventPublisher events) {
        this.carRepository = carRepository;
        this.events = events;
    }

    public void deleteAllCars() {
        List<String> ids = carRepository.findAll().stream().map(entity -> entity.getId()).toList();
        carRepository.deleteAllInBatch();
        if (!ids.isEmpty()) {
            events.publishEvent(new CarsDeleted(ids));
        }
    }
}
