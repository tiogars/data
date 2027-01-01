package fr.tiogars.data.softwares.android.services;

import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import fr.tiogars.data.common.exceptions.DataNotFoundException;
import fr.tiogars.data.softwares.AndroidAppsDeleted;
import fr.tiogars.data.softwares.android.repositories.AndroidRepository;

@Service
public class AndroidDeleteOneService {

    private final AndroidRepository androidRepository;
    private final ApplicationEventPublisher events;

    public AndroidDeleteOneService(AndroidRepository androidRepository, ApplicationEventPublisher events) {
        this.androidRepository = androidRepository;
        this.events = events;
    }

    public void deleteAndroid(String id) {
        if (!androidRepository.existsById(id)) {
            throw new DataNotFoundException("Application Android introuvable.");
        }
        androidRepository.deleteById(id);
        events.publishEvent(new AndroidAppsDeleted(List.of(id)));
    }
}