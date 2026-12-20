package com.returnless.persistence;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "holdout_assignments")
public class HoldoutAssignmentEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "order_id", nullable = false, unique = true)
    private UUID orderId;

    @Column(name = "is_holdout", nullable = false)
    private boolean isHoldout;

    @Column(name = "assigned_at", nullable = false)
    private Instant assignedAt = Instant.now();

    public UUID getId() { return id; }
    public UUID getOrderId() { return orderId; }
    public void setOrderId(UUID orderId) { this.orderId = orderId; }
    public boolean isHoldout() { return isHoldout; }
    public void setHoldout(boolean holdout) { isHoldout = holdout; }
    public Instant getAssignedAt() { return assignedAt; }
}
