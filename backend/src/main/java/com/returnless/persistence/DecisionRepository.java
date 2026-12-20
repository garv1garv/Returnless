package com.returnless.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface DecisionRepository extends JpaRepository<DecisionEntity, UUID> {
    Optional<DecisionEntity> findTopByOrderIdOrderByCreatedAtDesc(UUID orderId);
}
