package fr.tiogars.data.products.gtin.services;

import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import fr.tiogars.data.common.exceptions.DataNotFoundException;
import fr.tiogars.data.products.GtinsDeleted;
import fr.tiogars.data.products.gtin.repositories.GtinRepository;

@Service
public class GtinDeleteOneService {

    private final GtinRepository gtinRepository;
    private final ApplicationEventPublisher events;

    public GtinDeleteOneService(GtinRepository gtinRepository, ApplicationEventPublisher events) {
        this.gtinRepository = gtinRepository;
        this.events = events;
    }

    public void deleteGtin(String id) {
        if (!gtinRepository.existsById(id)) {
            throw new DataNotFoundException("GTIN non trouve pour l'id: " + id);
        }
        gtinRepository.deleteById(id);
        events.publishEvent(new GtinsDeleted(List.of(id)));
    }
}
