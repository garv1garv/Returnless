package com.returnless.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface HoldoutAssignmentRepository extends JpaRepository<HoldoutAssignmentEntity, UUID> {
    Optional<HoldoutAssignmentEntity> findByOrderId(UUID orderId);
    long countByIsHoldoutTrue();
}
