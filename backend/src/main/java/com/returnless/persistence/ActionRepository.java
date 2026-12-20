package com.returnless.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface ActionRepository extends JpaRepository<ActionEntity, UUID> {
    Optional<ActionEntity> findTopByOrderIdOrderByCreatedAtDesc(UUID orderId);
}
