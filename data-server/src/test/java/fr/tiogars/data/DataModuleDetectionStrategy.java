package fr.tiogars.data;

import java.util.Set;
import java.util.stream.Stream;

import org.springframework.modulith.core.ApplicationModuleDetectionStrategy;
import org.springframework.modulith.core.ApplicationModuleInformation;
import org.springframework.modulith.core.JavaPackage;
import org.springframework.modulith.core.NamedInterfaces;

/**
 * Déclare les interfaces partagées sans dépendance Modulith en production.
 */
public class DataModuleDetectionStrategy implements ApplicationModuleDetectionStrategy {

    private static final Set<String> API_PACKAGES = Set.of(
        "fr.tiogars.data.common.csv",
        "fr.tiogars.data.common.exceptions",
        "fr.tiogars.data.common.models",
        "fr.tiogars.data.common.validation",
        "fr.tiogars.data.settings.menuitem.contributors"
    );

    @Override
    public Stream<JavaPackage> getModuleBasePackages(JavaPackage basePackage) {
        return ApplicationModuleDetectionStrategy.directSubPackage().getModuleBasePackages(basePackage);
    }

    @Override
    public NamedInterfaces detectNamedInterfaces(JavaPackage basePackage, ApplicationModuleInformation information) {
        return ApplicationModuleDetectionStrategy.super.detectNamedInterfaces(basePackage, information)
            .and(NamedInterfaces.builder(basePackage)
                .recursive()
                .including(candidate -> API_PACKAGES.contains(candidate.getName()))
                .build());
    }
}
