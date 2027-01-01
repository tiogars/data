package fr.tiogars.data.games;

import java.util.List;

import org.springframework.stereotype.Service;

import fr.tiogars.data.games.brick.forms.BrickCreationForm;
import fr.tiogars.data.games.brick.models.Brick;
import fr.tiogars.data.games.brick.services.BrickCreationService;
import fr.tiogars.data.games.brick.services.BrickDeleteOneService;
import fr.tiogars.data.games.brick.services.BrickGetOneService;
import fr.tiogars.data.games.brick.services.BrickSearchService;
import fr.tiogars.data.games.brick.services.BrickUpdateService;

/** API de gestion des briques destinée aux autres modules. */
@Service
public class BrickRecords {
    private final BrickCreationService bricks;
    private final BrickGetOneService get;
    private final BrickUpdateService update;
    private final BrickDeleteOneService delete;
    private final BrickSearchService search;

    BrickRecords(BrickCreationService bricks, BrickGetOneService get, BrickUpdateService update,
        BrickDeleteOneService delete, BrickSearchService search) {
        this.bricks = bricks;
        this.get = get;
        this.update = update;
        this.delete = delete;
        this.search = search;
    }

    /** Crée une brique avec une image facultative. */
    public BrickRecord create(String number, String title, List<String> tags, String image) {
        BrickCreationForm form = new BrickCreationForm();
        form.setNumber(number);
        form.setTitle(title);
        form.setTags(tags);
        form.setImageBase64(image);
        return record(bricks.createBrick(form));
    }

    /** Lit une brique et son image. */
    public BrickRecord get(String id) {
        return record(get.getBrickById(id));
    }

    /** Modifie une brique en conservant son image si elle n'est pas fournie. */
    public BrickRecord update(String id, String number, String title, List<String> tags, String image) {
        Brick value = get.getBrickById(id);
        value.setNumber(number);
        value.setTitle(title);
        value.setTags(tags);
        if (image != null) {
            value.setImageBase64(image);
        }
        return record(update.updateBrick(id, value));
    }

    /** Supprime une seule brique. */
    public void delete(String id) {
        delete.deleteBrickById(id);
    }

    /** Recherche les briques et leurs images. */
    public SearchPage search(int page, int size, String query) {
        var result = search.searchBricks(page, size, query);
        return new SearchPage(result.getItems().stream().map(BrickRecords::record).toList(), result.getCount(), page, size);
    }

    private static BrickRecord record(Brick value) {
        return new BrickRecord(value.getId(), value.getNumber(), value.getTitle(), value.getTags(), value.getImageBase64());
    }

    /** Données d'une brique. */
    public record BrickRecord(String id, String number, String title, List<String> tags, String image) {}

    /** Page des résultats de recherche. */
    public record SearchPage(List<BrickRecord> items, long total, int page, int size) {}
}
