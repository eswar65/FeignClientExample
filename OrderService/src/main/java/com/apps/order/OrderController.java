package com.apps.order;

import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/orders")
public class OrderController {

	private final ProductClient productClient;

	public OrderController(ProductClient productClient) {
		this.productClient = productClient;
	}

	@GetMapping("/{productId}")
	public Map<String, Object> getOrder(@PathVariable Long productId) {
		System.out.println("entered getOrder");
		Product product = productClient.getProduct(1001L);
		System.out.println(product.toString());
		return Map.of("orderId", 1001, "product", product, "status", "CREATED");
	}
}
