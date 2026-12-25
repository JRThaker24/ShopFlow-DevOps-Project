package com.shopflow.catalog;

import java.math.BigDecimal;

/** A sample product. Prices are demo values in Indian rupees. */
public record Product(String id, String name, String description, String categorySlug, BigDecimal price) {

    /** Category name as written to logs and metrics, for example HOME_APPLIANCES. */
    public String categoryCode() {
        return CategoryCatalog.code(categorySlug);
    }

    /** Every product has a picture named after its ID in static/images/products. */
    public String imagePath() {
        return "/images/products/" + id + ".jpg";
    }
}
