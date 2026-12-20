package com.returnless.persistence;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "stores")
public class StoreEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "shop_domain", nullable = false, unique = true)
    private String shopDomain;

    @Column(name = "shopify_access_token_enc", columnDefinition = "TEXT")
    private String shopifyAccessTokenEnc;

    @Column(name = "shopify_webhook_secret_enc", columnDefinition = "TEXT")
    private String shopifyWebhookSecretEnc;

    @Column(name = "discount_cap_pct", nullable = false)
    private BigDecimal discountCapPct = new BigDecimal("10.00");

    @Column(name = "max_messages_per_customer", nullable = false)
    private int maxMessagesPerCustomer = 3;

    @Column(name = "trust_dial", nullable = false)
    private String trustDial = "balanced";

    @Column(name = "kill_switch", nullable = false)
    private boolean killSwitch = false;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public UUID getId() { return id; }
    public String getShopDomain() { return shopDomain; }
    public void setShopDomain(String shopDomain) { this.shopDomain = shopDomain; }
    public String getShopifyAccessTokenEnc() { return shopifyAccessTokenEnc; }
    public void setShopifyAccessTokenEnc(String shopifyAccessTokenEnc) { this.shopifyAccessTokenEnc = shopifyAccessTokenEnc; }
    public String getShopifyWebhookSecretEnc() { return shopifyWebhookSecretEnc; }
    public void setShopifyWebhookSecretEnc(String shopifyWebhookSecretEnc) { this.shopifyWebhookSecretEnc = shopifyWebhookSecretEnc; }
    public BigDecimal getDiscountCapPct() { return discountCapPct; }
    public void setDiscountCapPct(BigDecimal discountCapPct) { this.discountCapPct = discountCapPct; }
    public int getMaxMessagesPerCustomer() { return maxMessagesPerCustomer; }
    public void setMaxMessagesPerCustomer(int maxMessagesPerCustomer) { this.maxMessagesPerCustomer = maxMessagesPerCustomer; }
    public String getTrustDial() { return trustDial; }
    public void setTrustDial(String trustDial) { this.trustDial = trustDial; }
    public boolean isKillSwitch() { return killSwitch; }
    public void setKillSwitch(boolean killSwitch) { this.killSwitch = killSwitch; }
    public Instant getCreatedAt() { return createdAt; }
}
