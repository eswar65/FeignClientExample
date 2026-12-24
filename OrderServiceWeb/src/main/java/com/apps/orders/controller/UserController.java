package com.apps.orders.controller;

import java.util.List;
import java.util.Optional;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.apps.orders.dto.OrderResponse;
import com.apps.orders.dto.UserDTO;
import com.apps.orders.dto.UserOrderResponse;
import com.apps.orders.entity.User;
import com.apps.orders.feignClient.OrderClient;
import com.apps.orders.service.UserService;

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
	public ResponseEntity<User> registerUser(@RequestBody UserDTO dto) {
		User user = userService.registerUser(dto);
		userService.printConfigurations();
		return ResponseEntity.ok(user);
	}

	@PostMapping("/login")
	public ResponseEntity<String> loginUser(@RequestBody UserDTO dto) {
		Optional<User> user = userService.findByUsername(dto.getUsername());
		if (user.isPresent()) {
			return ResponseEntity.ok("Login Successfully");
		}
		return ResponseEntity.status(401).body("Invalid Credentials..!");

	}

	@GetMapping("/{id}")
	public ResponseEntity<Optional<User>> getUser(@PathVariable Long id) {
		return ResponseEntity.ok(userService.findById(id));
	}

	@GetMapping("/orders/{userId}")
	public UserOrderResponse getUserOrders(@PathVariable Long userId) {

		OrderResponse order = orderClient.getOrdersByUserId(userId);

		return new UserOrderResponse(userId, List.of(order));
	}

}
