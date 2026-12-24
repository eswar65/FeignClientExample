package com.apps.order;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<PurchaseOrder, Long> {
    List<PurchaseOrder> findByUserIdOrderByIdAsc(Long userId);
    Optional<PurchaseOrder> findByIdAndUserId(Long id, Long userId);
}
