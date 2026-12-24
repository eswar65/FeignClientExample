package com.apps.orders.feignClient;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import com.apps.orders.dto.OrderResponse;

@FeignClient(name ="order-service", url= "${order.service.url}")
public interface OrderClient {

	@GetMapping("/orders/{userId}")
	OrderResponse  getOrdersByUserId(@PathVariable Long userId);
}

