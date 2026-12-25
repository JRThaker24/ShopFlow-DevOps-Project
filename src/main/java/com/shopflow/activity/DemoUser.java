package com.shopflow.activity;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/** A shopper who chose their own name on the login page. */
public record DemoUser(String userName) {

    /** The name goes into the logs, so characters used in email addresses or HTML are refused. */
    private static final Pattern ALLOWED = Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{M}\\p{N} ._-]{0,29}");

    public static Optional<DemoUser> named(String typed) {
        String name = typed.strip();
        return ALLOWED.matcher(name).matches() ? Optional.of(new DemoUser(name)) : Optional.empty();
    }

    /** Calculated from the name, so every pod gives the same user the same ID without a database. */
    public String customerId() {
        byte[] name = userName.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        return "demo-customer-" + UUID.nameUUIDFromBytes(name).toString().substring(0, 8);
    }
}
