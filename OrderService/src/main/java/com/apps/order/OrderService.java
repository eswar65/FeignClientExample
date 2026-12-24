package com.apps.order;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrderService {
    private final OrderRepository repository;
    private final ProductClient productClient;

    public OrderService(OrderRepository repository, ProductClient productClient) {
        this.repository = repository;
        this.productClient = productClient;
    }

    public OrderResponse create(Long userId, CreateOrderRequest request) {
        // Do not hold a database transaction open during the remote network call.
        Product product = productClient.getProduct(request.productId());
        if (product == null || !request.productId().equals(product.id()) || product.name() == null
            || product.price() == null || product.price().signum() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Invalid product response");
        }
        return repository.save(new PurchaseOrder(userId, product)).toResponse();
    }

    public List<OrderResponse> findForUser(Long userId) {
        return repository.findByUserIdOrderByIdAsc(userId).stream().map(PurchaseOrder::toResponse).toList();
    }

    public OrderResponse findOne(Long orderId, Long userId) {
        return repository.findByIdAndUserId(orderId, userId).map(PurchaseOrder::toResponse)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
    }
}
