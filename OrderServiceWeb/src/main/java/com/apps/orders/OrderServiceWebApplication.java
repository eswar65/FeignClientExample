package com.apps.orders;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableFeignClients
public class OrderServiceWebApplication {

	public static void main(String[] args) {
		SpringApplication.run(OrderServiceWebApplication.class, args);
	}

}
