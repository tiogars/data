package fr.tiogars.data.softwares.winget.services;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import fr.tiogars.data.common.exceptions.DataNotFoundException;
import fr.tiogars.data.softwares.WingetAppDeleted;
import fr.tiogars.data.softwares.winget.repositories.WingetRepository;

@Service
public class WingetDeleteOneService {

    private final WingetRepository wingetRepository;
    private final ApplicationEventPublisher events;

    public WingetDeleteOneService(WingetRepository wingetRepository, ApplicationEventPublisher events) {
        this.wingetRepository = wingetRepository;
        this.events = events;
    }

    public void deleteWinget(String id) {
        if (!wingetRepository.existsById(id)) {
            throw new DataNotFoundException("Application Winget introuvable.");
        }

        wingetRepository.deleteById(id);
        events.publishEvent(new WingetAppDeleted(id));
    }
}
