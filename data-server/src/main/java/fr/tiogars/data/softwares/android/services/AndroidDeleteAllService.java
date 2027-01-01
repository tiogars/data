package fr.tiogars.data.softwares.android.services;

import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import fr.tiogars.data.softwares.AndroidAppsDeleted;
import fr.tiogars.data.softwares.android.repositories.AndroidRepository;

@Service
public class AndroidDeleteAllService {

    private final AndroidRepository androidRepository;
    private final ApplicationEventPublisher events;

    public AndroidDeleteAllService(AndroidRepository androidRepository, ApplicationEventPublisher events) {
        this.androidRepository = androidRepository;
        this.events = events;
    }

    public void deleteAllAndroids() {
        List<String> ids = androidRepository.findAll().stream().map(entity -> entity.getId()).toList();
        androidRepository.deleteAllInBatch();
        if (!ids.isEmpty()) {
            events.publishEvent(new AndroidAppsDeleted(ids));
        }
    }
}