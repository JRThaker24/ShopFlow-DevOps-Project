package com.shopflow.catalog;

import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class HomeAppliancesCatalog implements CategoryCatalog {

    @Override
    public String slug() {
        return "home-appliances";
    }

    @Override
    public String displayName() {
        return "Home Appliances";
    }

    @Override
    public String tagline() {
        return "Kitchen and cleaning helpers for the whole house.";
    }

    @Override
    public List<Product> products() {
        return List.of(
                product("HOME-101", "Air Fryer, 4 L",
                        "Crisp results with little oil.", 5499),
                product("HOME-102", "Robot Vacuum Cleaner",
                        "Maps your rooms and returns to charge by itself.", 18999),
                product("HOME-103", "Microwave Oven, 25 L",
                        "Grill and convection modes for everyday cooking.", 11499),
                product("HOME-104", "Water Purifier",
                        "Countertop purifier with a filter-change reminder.", 13999));
    }
}
