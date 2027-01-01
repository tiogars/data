package fr.tiogars.data.products;

import org.springframework.stereotype.Service;

import fr.tiogars.data.products.brand.forms.BrandCreationForm;
import fr.tiogars.data.products.brand.services.BrandCreationService;
import fr.tiogars.data.products.gtin.forms.GtinCreationForm;
import fr.tiogars.data.products.gtin.services.GtinCreationService;

/** API de creation des produits destinee aux autres modules. */
@Service
public class ProductCreation {
    private final GtinCreationService gtins;
    private final BrandCreationService brands;

    ProductCreation(GtinCreationService gtins, BrandCreationService brands) {
        this.gtins = gtins;
        this.brands = brands;
    }

    /** Cree un GTIN et retourne son identifiant. */
    public String createGtin(String code, String description) {
        GtinCreationForm form = new GtinCreationForm();
        form.setCode(code);
        form.setDescription(description);
        return gtins.createGtin(form).getId();
    }

    /** Cree une marque et retourne son identifiant. */
    public String createBrand(String name, String description) {
        BrandCreationForm form = new BrandCreationForm();
        form.setName(name);
        form.setDescription(description);
        return brands.createBrand(form).getId();
    }
}
