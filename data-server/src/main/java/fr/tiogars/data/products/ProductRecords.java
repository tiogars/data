package fr.tiogars.data.products;

import java.util.List;

import org.springframework.stereotype.Service;

import fr.tiogars.data.products.brand.forms.BrandCreationForm;
import fr.tiogars.data.products.brand.models.Brand;
import fr.tiogars.data.products.brand.services.BrandCreationService;
import fr.tiogars.data.products.brand.services.BrandDeleteOneService;
import fr.tiogars.data.products.brand.services.BrandGetOneService;
import fr.tiogars.data.products.brand.services.BrandSearchService;
import fr.tiogars.data.products.brand.services.BrandUpdateService;
import fr.tiogars.data.products.gtin.forms.GtinCreationForm;
import fr.tiogars.data.products.gtin.models.Gtin;
import fr.tiogars.data.products.gtin.services.GtinCreationService;
import fr.tiogars.data.products.gtin.services.GtinDeleteOneService;
import fr.tiogars.data.products.gtin.services.GtinGetOneService;
import fr.tiogars.data.products.gtin.services.GtinSearchService;
import fr.tiogars.data.products.gtin.services.GtinUpdateService;

/** API de gestion des produits destinée aux autres modules. */
@Service
public class ProductRecords {
    private final GtinCreationService gtins;
    private final BrandCreationService brands;
    private final GtinGetOneService getGtin;
    private final GtinUpdateService updateGtin;
    private final GtinDeleteOneService deleteGtin;
    private final GtinSearchService searchGtins;
    private final BrandGetOneService getBrand;
    private final BrandUpdateService updateBrand;
    private final BrandDeleteOneService deleteBrand;
    private final BrandSearchService searchBrands;

    ProductRecords(GtinCreationService gtins, BrandCreationService brands, GtinGetOneService getGtin,
        GtinUpdateService updateGtin, GtinDeleteOneService deleteGtin, GtinSearchService searchGtins,
        BrandGetOneService getBrand, BrandUpdateService updateBrand, BrandDeleteOneService deleteBrand,
        BrandSearchService searchBrands) {
        this.gtins = gtins;
        this.brands = brands;
        this.getGtin = getGtin;
        this.updateGtin = updateGtin;
        this.deleteGtin = deleteGtin;
        this.searchGtins = searchGtins;
        this.getBrand = getBrand;
        this.updateBrand = updateBrand;
        this.deleteBrand = deleteBrand;
        this.searchBrands = searchBrands;
    }

    /** Crée un GTIN. */
    public GtinRecord createGtin(String code, String description) {
        GtinCreationForm form = new GtinCreationForm();
        form.setCode(code);
        form.setDescription(description);
        return gtin(gtins.createGtin(form));
    }

    /** Crée une marque. */
    public BrandRecord createBrand(String name, String description) {
        BrandCreationForm form = new BrandCreationForm();
        form.setName(name);
        form.setDescription(description);
        return brand(brands.createBrand(form));
    }

    /** Lit un GTIN. */
    public GtinRecord getGtin(String id) {
        return gtin(getGtin.getGtin(id));
    }

    /** Modifie un GTIN. */
    public GtinRecord updateGtin(String id, String code, String description) {
        Gtin value = new Gtin();
        value.setCode(code);
        value.setDescription(description);
        return gtin(updateGtin.updateGtin(id, value));
    }

    /** Supprime un seul GTIN. */
    public void deleteGtin(String id) {
        deleteGtin.deleteGtin(id);
    }

    /** Recherche les GTIN. */
    public SearchPage<GtinRecord> searchGtins(int page, int size, String query) {
        var result = searchGtins.searchGtins(page, size, query);
        return new SearchPage<>(result.getItems().stream().map(ProductRecords::gtin).toList(), result.getCount(), page, size);
    }

    /** Lit une marque. */
    public BrandRecord getBrand(String id) {
        return brand(getBrand.getBrand(id));
    }

    /** Modifie une marque. */
    public BrandRecord updateBrand(String id, String name, String description) {
        Brand value = new Brand();
        value.setName(name);
        value.setDescription(description);
        return brand(updateBrand.updateBrand(id, value));
    }

    /** Supprime une seule marque. */
    public void deleteBrand(String id) {
        deleteBrand.deleteBrand(id);
    }

    /** Recherche les marques. */
    public SearchPage<BrandRecord> searchBrands(int page, int size, String query) {
        var result = searchBrands.searchBrands(page, size, query);
        return new SearchPage<>(result.getItems().stream().map(ProductRecords::brand).toList(), result.getCount(), page, size);
    }

    private static GtinRecord gtin(Gtin value) {
        return new GtinRecord(value.getId(), value.getCode(), value.getDescription());
    }

    private static BrandRecord brand(Brand value) {
        return new BrandRecord(value.getId(), value.getName(), value.getDescription());
    }

    /** Données d'un GTIN. */
    public record GtinRecord(String id, String code, String description) {}

    /** Données d'une marque. */
    public record BrandRecord(String id, String name, String description) {}

    /** Page des résultats de recherche. */
    public record SearchPage<T>(List<T> items, long total, int page, int size) {}
}
