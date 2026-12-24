package com.apps.order;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "orders", indexes = @Index(name = "idx_orders_user", columnList = "user_id"))
public class PurchaseOrder {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id", nullable = false)
    private Long userId;
    @Column(nullable = false)
    private Long productId;
    @Column(nullable = false)
    private String productName;
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal price;
    @Column(nullable = false)
    private String status;

    protected PurchaseOrder() {}

    public PurchaseOrder(Long userId, Product product) {
        this.userId = userId;
        this.productId = product.id();
        this.productName = product.name();
        this.price = product.price();
        this.status = "CREATED";
    }

    public OrderResponse toResponse() {
        return new OrderResponse(id, status, new Product(productId, productName, price));
    }
}
