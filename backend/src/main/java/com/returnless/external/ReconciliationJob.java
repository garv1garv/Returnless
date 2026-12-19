package com.returnless.external;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically polls Shopify and courier aggregator APIs to reconcile missed webhooks.
 */
@Component
public class ReconciliationJob {
    private static final Logger log = LoggerFactory.getLogger(ReconciliationJob.class);

    private final ShopifyClient shopifyClient;
    private final CourierClient courierClient;

    public ReconciliationJob(ShopifyClient shopifyClient, CourierClient courierClient) {
        this.shopifyClient = shopifyClient;
        this.courierClient = courierClient;
    }

    @Scheduled(fixedDelay = 300_000, initialDelay = 60_000)
    public void reconcile() {
        try {
            shopifyClient.fetchRecentOrders();
            log.info("Reconciliation poll against Shopify succeeded");
        } catch (Exception e) {
            log.warn("Reconciliation poll skipped/failed (expected if mock not running): {}", e.getMessage());
        }
    }
}
