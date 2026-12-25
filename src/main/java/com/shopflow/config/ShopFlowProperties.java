package com.shopflow.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** All ShopFlow settings, read from the {@code shopflow.*} keys in application.yml. */
@ConfigurationProperties("shopflow")
public record ShopFlowProperties(
        String version,
        String environment,
        String podName,
        String deploymentColor,
        List<String> categories,
        Maintenance maintenance,
        Audit audit) {

    public record Maintenance(boolean enabled) {
    }

    public record Audit(String file) {
    }
}
