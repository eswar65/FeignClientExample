package com.apps.orders.dto;

public record OrderResponse(
	    Long orderId,
	    String status,
	    ProductResponse product
	) {}