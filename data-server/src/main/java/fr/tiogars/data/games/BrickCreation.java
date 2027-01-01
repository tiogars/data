package fr.tiogars.data.games;

import java.util.List;

import org.springframework.stereotype.Service;

import fr.tiogars.data.games.brick.forms.BrickCreationForm;
import fr.tiogars.data.games.brick.services.BrickCreationService;

/** API de creation de briques destinee aux autres modules. */
@Service
public class BrickCreation {
    private final BrickCreationService bricks;

    BrickCreation(BrickCreationService bricks) {
        this.bricks = bricks;
    }

    /** Cree une brique sans image et retourne son identifiant. */
    public String create(String number, String title, List<String> tags) {
        BrickCreationForm form = new BrickCreationForm();
        form.setNumber(number);
        form.setTitle(title);
        form.setTags(tags);
        return bricks.createBrick(form).getId();
    }
}
