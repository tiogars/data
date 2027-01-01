package fr.tiogars.data;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import fr.tiogars.data.settings.menuitem.contributors.MenuItemContribution;
import fr.tiogars.data.settings.menuitem.contributors.MenuItemContributor;

@SpringBootTest
class DataApplicationTests {

	@Test
	void contextLoads() {
	}

	@Test
	void shouldRegisterSectionMenuEntriesWhenApplicationStarts(@Autowired List<MenuItemContributor> contributors) {
		assertThat(contributors.stream().flatMap(contributor -> contributor.getContributions().stream())
			.filter(entry -> "/section/list".equals(entry.path()) || "/section/settings/docs".equals(entry.path())))
			.containsExactlyInAnyOrder(
				new MenuItemContribution("Données métier", "Sections", "/section/list", "dataset", 11, true),
				new MenuItemContribution("Sections", "Paramètres docs", "/section/settings/docs", "folder_managed", 12, true));
	}

}
