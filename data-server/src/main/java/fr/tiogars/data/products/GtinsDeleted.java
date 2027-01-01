package fr.tiogars.data.products;

import java.util.List;

/**
 * Identifiants GTIN supprimés par une opération unitaire ou groupée.
 */
public record GtinsDeleted(List<String> ids) {
}
