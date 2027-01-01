package fr.tiogars.data.products.gtin.services;

import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import fr.tiogars.data.products.GtinsDeleted;
import fr.tiogars.data.products.gtin.repositories.GtinRepository;

@Service
public class GtinDeleteAllService {

    private final GtinRepository gtinRepository;
    private final ApplicationEventPublisher events;

    public GtinDeleteAllService(GtinRepository gtinRepository, ApplicationEventPublisher events) {
        this.gtinRepository = gtinRepository;
        this.events = events;
    }

    public void deleteAllGtins() {
        List<String> ids = gtinRepository.findAll().stream().map(entity -> entity.getId()).toList();
        gtinRepository.deleteAllInBatch();
        if (!ids.isEmpty()) {
            events.publishEvent(new GtinsDeleted(ids));
        }
    }
}
