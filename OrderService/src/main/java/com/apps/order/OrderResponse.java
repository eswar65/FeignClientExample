package com.apps.order;

public record OrderResponse(Long orderId, String status, Product product) {}
