package fr.tiogars.data.vehicles;

import java.util.List;

/**
 * Identifiants des véhicules supprimés par une opération unitaire ou groupée.
 */
public record CarsDeleted(List<String> ids) {
}
