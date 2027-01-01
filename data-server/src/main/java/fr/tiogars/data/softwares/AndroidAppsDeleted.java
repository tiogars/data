package fr.tiogars.data.softwares;

import java.util.List;

/**
 * Identifiants Android supprimés par une opération unitaire ou groupée.
 */
public record AndroidAppsDeleted(List<String> ids) {
}
