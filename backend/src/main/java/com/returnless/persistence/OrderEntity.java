package com.returnless.persistence;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "orders")
public class OrderEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "store_id", nullable = false)
    private UUID storeId;

    @Column(name = "external_order_id", nullable = false)
    private String externalOrderId;

    @Column(nullable = false)
    private String state;

    @Column(name = "ndr_sub_state")
    private String ndrSubState;

    @Column(name = "last_event_seq", nullable = false)
    private long lastEventSeq = 0;

    @Column(name = "last_event_at")
    private Instant lastEventAt;

    @Column(name = "is_cod", nullable = false)
    private boolean isCod = true;

    @Column(name = "cod_amount", nullable = false)
    private BigDecimal codAmount = BigDecimal.ZERO;

    @Column(name = "is_first_time_buyer", nullable = false)
    private boolean isFirstTimeBuyer = false;

    @Column(name = "address_text", nullable = false, columnDefinition = "TEXT")
    private String addressText = "";

    private String pincode;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public UUID getId() { return id; }
    public UUID getStoreId() { return storeId; }
    public void setStoreId(UUID storeId) { this.storeId = storeId; }
    public String getExternalOrderId() { return externalOrderId; }
    public void setExternalOrderId(String externalOrderId) { this.externalOrderId = externalOrderId; }
    public String getState() { return state; }
    public void setState(String state) { this.state = state; }
    public String getNdrSubState() { return ndrSubState; }
    public void setNdrSubState(String ndrSubState) { this.ndrSubState = ndrSubState; }
    public long getLastEventSeq() { return lastEventSeq; }
    public void setLastEventSeq(long lastEventSeq) { this.lastEventSeq = lastEventSeq; }
    public Instant getLastEventAt() { return lastEventAt; }
    public void setLastEventAt(Instant lastEventAt) { this.lastEventAt = lastEventAt; }
    public boolean isCod() { return isCod; }
    public void setCod(boolean cod) { isCod = cod; }
    public BigDecimal getCodAmount() { return codAmount; }
    public void setCodAmount(BigDecimal codAmount) { this.codAmount = codAmount; }
    public boolean isFirstTimeBuyer() { return isFirstTimeBuyer; }
    public void setFirstTimeBuyer(boolean firstTimeBuyer) { isFirstTimeBuyer = firstTimeBuyer; }
    public String getAddressText() { return addressText; }
    public void setAddressText(String addressText) { this.addressText = addressText; }
    public String getPincode() { return pincode; }
    public void setPincode(String pincode) { this.pincode = pincode; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
