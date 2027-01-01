package fr.tiogars.data;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

class DataModuleArchitectureTest {

    @Test
    void shouldVerifyAllServerModules() {
        var modules = ApplicationModules.of(DataApplication.class);

        assertThat(modules.stream().map(module -> module.getIdentifier().toString()))
            .containsExactlyInAnyOrder("cave", "common", "dev", "docs", "games", "locations", "mcp",
                "products", "settings", "softwares", "sync", "system", "vehicles");

        modules.verify();
        new Documenter(modules).writeModulesAsPlantUml().writeIndividualModulesAsPlantUml();
    }

    @Test
    void shouldExposeOnlyTheSharedTypesThroughNamedInterfaces() {
        var modules = ApplicationModules.of(DataApplication.class);

        var exposedTypes = modules.stream()
            .flatMap(module -> module.getNamedInterfaces().stream())
            .filter(namedInterface -> namedInterface.isNamed())
            .flatMap(namedInterface -> namedInterface.asJavaClasses())
            .map(type -> type.getName());

        assertThat(exposedTypes).containsExactlyInAnyOrder(
            "fr.tiogars.data.common.csv.CsvSupport",
            "fr.tiogars.data.common.exceptions.DataNotFoundException",
            "fr.tiogars.data.common.exceptions.InvalidCredentialsException",
            "fr.tiogars.data.common.models.GenericListResponse",
            "fr.tiogars.data.common.validation.TextValidationUtils",
            "fr.tiogars.data.settings.menuitem.contributors.MenuItemContribution",
            "fr.tiogars.data.settings.menuitem.contributors.MenuItemContributor");
    }
}
