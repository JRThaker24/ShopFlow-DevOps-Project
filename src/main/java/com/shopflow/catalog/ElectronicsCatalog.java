package com.shopflow.catalog;

import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class ElectronicsCatalog implements CategoryCatalog {

    @Override
    public String slug() {
        return "electronics";
    }

    @Override
    public String displayName() {
        return "Electronics";
    }

    @Override
    public String tagline() {
        return "Sound, screens and everyday gadgets.";
    }

    @Override
    public List<Product> products() {
        return List.of(
                product("ELEC-101", "Wireless Headphones",
                        "Over-ear headphones with noise cancellation and 30 hours of battery.", 4999),
                product("ELEC-102", "Smart Watch",
                        "Heart-rate tracking, notifications and a week between charges.", 8999),
                product("ELEC-103", "Bluetooth Speaker",
                        "Splash-proof speaker that fits in a backpack pocket.", 2499),
                product("ELEC-104", "27-inch 4K Monitor",
                        "Sharp text for long days of logs and dashboards.", 24999),
                product("ELEC-105", "Mechanical Keyboard",
                        "Quiet switches and a full-size layout.", 3499),
                product("ELEC-106", "Wireless Mouse",
                        "Comfortable grip with silent buttons.", 1299),
                product("ELEC-107", "Power Bank, 20000 mAh",
                        "Charges a phone about four times.", 1899),
                product("ELEC-108", "Action Camera",
                        "Waterproof 4K camera for trips and sports.", 14999));
    }
}
