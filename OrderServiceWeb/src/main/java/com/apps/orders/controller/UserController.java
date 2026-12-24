package com.apps.orders.controller;

import com.apps.orders.dto.*;
import com.apps.orders.feignClient.OrderClient;
import com.apps.orders.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/users")
public class UserController {
    private final UserService userService;
    private final OrderClient orderClient;

    public UserController(UserService userService, OrderClient orderClient) {
        this.userService = userService;
        this.orderClient = orderClient;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse registerUser(@Valid @RequestBody UserDTO dto) {
        return userService.registerUser(dto);
    }

    @PostMapping("/login")
    public ResponseEntity<TokenResponse> loginUser(@Valid @RequestBody LoginRequest dto) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(userService.login(dto));
    }

    @GetMapping("/{id}")
    public UserResponse getUser(@PathVariable("id") Long id, @AuthenticationPrincipal Jwt jwt) {
        requireOwner(id, jwt);
        return userService.findById(id);
    }

    @GetMapping("/orders/{userId}")
    public UserOrderResponse getUserOrders(@PathVariable("userId") Long userId,
                                           @AuthenticationPrincipal Jwt jwt) {
        requireOwner(userId, jwt);
        userService.findById(userId);
        return new UserOrderResponse(userId, orderClient.getOrdersByUserId(userId));
    }

    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse createOrder(@Valid @RequestBody CreateOrderRequest request,
                                     @AuthenticationPrincipal Jwt jwt) {
        userService.findById(Long.valueOf(jwt.getSubject()));
        return orderClient.createOrder(request);
    }

    private static void requireOwner(Long id, Jwt jwt) {
        if (!id.toString().equals(jwt.getSubject())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
    }
}
