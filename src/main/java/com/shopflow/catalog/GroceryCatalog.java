package com.shopflow.catalog;

import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class GroceryCatalog implements CategoryCatalog {

    @Override
    public String slug() {
        return "grocery";
    }

    @Override
    public String displayName() {
        return "Grocery";
    }

    @Override
    public String tagline() {
        return "Pantry staples and seasonal picks.";
    }

    @Override
    public List<Product> products() {
        return List.of(
                product("GRO-101", "Basmati Rice, 5 kg",
                        "Long-grain aged rice for daily cooking and biryani.", 749),
                product("GRO-102", "Groundnut Oil, 1 L",
                        "Cold-pressed oil with a nutty flavour.", 329),
                product("GRO-103", "Assam Tea, 500 g",
                        "Strong black tea leaves for a full morning cup.", 289),
                product("GRO-104", "Alphonso Mangoes, box of 6",
                        "Seasonal fruit, ripened naturally.", 899),
                product("GRO-105", "Whole Milk, 1 L",
                        "Fresh pasteurised milk.", 68),
                product("GRO-106", "Brown Bread, 400 g",
                        "Soft whole-wheat loaf, sliced.", 55),
                product("GRO-107", "Farm Eggs, pack of 6",
                        "Free-range eggs with rich yolks.", 84),
                product("GRO-108", "Wild Honey, 500 g",
                        "Raw forest honey in a glass jar.", 399));
    }
}
