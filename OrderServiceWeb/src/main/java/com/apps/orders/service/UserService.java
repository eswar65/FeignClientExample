package com.apps.orders.service;

import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import com.apps.orders.config.OrderServiceConfig;
import com.apps.orders.dto.UserDTO;
import com.apps.orders.entity.User;
import com.apps.orders.repo.UserRepository;

@Service
public class UserService {
	@Value("${jwt.secret}")
	private String jwtSecret;

	@Value("${server.port}")
	private int serverport;

	private final UserRepository userRepository;
	private final BCryptPasswordEncoder passwordEncoder;

	private final OrderServiceConfig orderServiceConfig;

	public UserService(UserRepository userRepository, OrderServiceConfig orderServiceConfig) {
		this.userRepository = userRepository;
		this.orderServiceConfig = orderServiceConfig;
		this.passwordEncoder = new BCryptPasswordEncoder();
	}

	public User registerUser(UserDTO userDTO) {
		User user = new User();
		user.setUsername(userDTO.getUsername());
		user.setPassword(passwordEncoder.encode(userDTO.getPassword()));
		user.setEmail(userDTO.getEmail());
		return userRepository.save(user);
	}

	public Optional<User> findByUsername(String username) {
		return userRepository.findByUsername(username);
	}

	public Optional<User> findById(Long id) {
		return userRepository.findById(id);
	}

	public void printConfigurations() {
		System.out.println("JWT Secret :" + jwtSecret);
		System.out.println("running on port:" + serverport);
		System.out.println("order Service URL:" + orderServiceConfig.getUrl());
	}
}
