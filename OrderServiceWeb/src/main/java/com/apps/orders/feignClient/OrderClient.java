package com.apps.orders.feignClient;

import com.apps.orders.dto.CreateOrderRequest;
import com.apps.orders.dto.OrderResponse;
import java.util.List;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

@FeignClient(name = "order-service", url = "${order.service.url}")
public interface OrderClient {
    @GetMapping("/orders/user/{userId}")
    List<OrderResponse> getOrdersByUserId(@PathVariable("userId") Long userId);

    @PostMapping("/orders")
    OrderResponse createOrder(@RequestBody CreateOrderRequest request);
}
