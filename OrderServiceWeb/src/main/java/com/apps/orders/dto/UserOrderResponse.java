package com.apps.orders.dto;

import java.util.List;

public record UserOrderResponse(
	    Long userId,
	    List<OrderResponse> orders
	) {}