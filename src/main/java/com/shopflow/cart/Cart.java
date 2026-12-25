package com.shopflow.cart;

import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Product IDs and quantities of one visitor. It lives in the HTTP session, so it
 * is lost when the pod restarts and is not shared with other pods.
 */
public class Cart implements Serializable {

    public static final int MAX_PER_PRODUCT = 10;

    private final Map<String, Integer> quantities = new LinkedHashMap<>();

    /** Adds up to the per-product limit and returns how many were actually added. */
    public synchronized int add(String productId, int quantity) {
        int before = quantities.getOrDefault(productId, 0);
        int after = Math.min(before + quantity, MAX_PER_PRODUCT);
        quantities.put(productId, after);
        return after - before;
    }

    /** Removes the whole line and returns how many items it held. */
    public synchronized int remove(String productId) {
        Integer removed = quantities.remove(productId);
        return removed == null ? 0 : removed;
    }

    /** A copy, safe to loop over. */
    public synchronized Map<String, Integer> quantities() {
        return new LinkedHashMap<>(quantities);
    }

    public synchronized int totalItems() {
        return quantities.values().stream().mapToInt(Integer::intValue).sum();
    }

    public synchronized void clear() {
        quantities.clear();
    }
}
