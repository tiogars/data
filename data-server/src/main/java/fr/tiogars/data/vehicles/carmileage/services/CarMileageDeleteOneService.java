package fr.tiogars.data.vehicles.carmileage.services;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import fr.tiogars.data.common.exceptions.DataNotFoundException;
import fr.tiogars.data.vehicles.CarMileageDeleted;
import fr.tiogars.data.vehicles.carmileage.repositories.CarMileageRepository;

@Service
public class CarMileageDeleteOneService {

    private final CarMileageRepository carMileageRepository;
    private final ApplicationEventPublisher events;

    public CarMileageDeleteOneService(CarMileageRepository carMileageRepository, ApplicationEventPublisher events) {
        this.carMileageRepository = carMileageRepository;
        this.events = events;
    }

    public void deleteCarMileage(String id) {
        if (!carMileageRepository.existsById(id)) {
            throw new DataNotFoundException("Releve non trouve pour l'id: " + id);
        }
        carMileageRepository.deleteById(id);
        events.publishEvent(new CarMileageDeleted(id));
    }
}
