package com.shopflow.catalog;

import com.shopflow.config.ShopFlowProperties;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CatalogConfig {

    /** Spring passes in every CategoryCatalog it finds in the application. */
    @Bean
    CatalogRegistry catalogRegistry(List<CategoryCatalog> available, ShopFlowProperties properties) {
        return new CatalogRegistry(available, properties.categories());
    }
}
