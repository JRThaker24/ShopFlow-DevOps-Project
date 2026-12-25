package com.shopflow.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class CatalogRegistryTest {

    private final List<CategoryCatalog> available =
            List.of(new ClothingCatalog(), new ElectronicsCatalog(), new GroceryCatalog());

    @Test
    void activeCategoriesFollowTheConfiguredOrder() {
        CatalogRegistry registry = new CatalogRegistry(available, List.of("electronics", "grocery", "clothing"));

        assertThat(registry.active()).extracting(CategoryCatalog::slug)
                .containsExactly("electronics", "grocery", "clothing");
    }

    @Test
    void categoriesThatAreNotConfiguredAreHiddenWithTheirProducts() {
        CatalogRegistry registry = new CatalogRegistry(available, List.of("electronics"));

        assertThat(registry.find("grocery")).isEmpty();
        assertThat(registry.findProduct("GRO-101")).isEmpty();
        assertThat(registry.findProduct("ELEC-101")).isPresent();
    }

    @Test
    void configuringACategoryWithoutCodeStopsStartupWithAClearMessage() {
        assertThatThrownBy(() -> new CatalogRegistry(available, List.of("electronics", "toys")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("toys")
                .hasMessageContaining("shopflow.categories");
    }

    @Test
    void productIdsAreUniqueAcrossCategories() {
        List<String> ids = available.stream()
                .flatMap(c -> c.products().stream())
                .map(Product::id)
                .toList();

        assertThat(ids).doesNotHaveDuplicates();
    }
}
