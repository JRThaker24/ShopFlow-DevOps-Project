package com.shopflow.catalog;

import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class ClothingCatalog implements CategoryCatalog {

    @Override
    public String slug() {
        return "clothing";
    }

    @Override
    public String displayName() {
        return "Clothing";
    }

    @Override
    public String tagline() {
        return "Comfortable basics for work and weekends.";
    }

    @Override
    public List<Product> products() {
        return List.of(
                product("CLO-101", "Cotton T-Shirt",
                        "Soft, breathable crew neck in solid colours.", 599),
                product("CLO-102", "Slim Fit Jeans",
                        "Stretch denim that keeps its shape.", 1799),
                product("CLO-103", "Hooded Sweatshirt",
                        "Fleece-lined hoodie for cool evenings.", 1499),
                product("CLO-104", "Linen Shirt",
                        "Light long-sleeve shirt for warm days.", 1299),
                product("CLO-105", "Running Shoes",
                        "Light cushioned shoes for daily runs.", 2999),
                product("CLO-106", "Baseball Cap",
                        "Cotton cap with an adjustable strap.", 449),
                product("CLO-107", "Wool Scarf",
                        "Warm, soft scarf for winter.", 799),
                product("CLO-108", "Summer Dress",
                        "Flowing cotton dress with a fitted waist.", 1899));
    }
}
