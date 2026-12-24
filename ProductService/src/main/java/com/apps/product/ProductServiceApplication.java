package com.apps.product;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@SpringBootApplication
@RestController
public class ProductServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(ProductServiceApplication.class, args);
	}

	@GetMapping("/products/{id}")
	public Product getProduct(@PathVariable Long id) {
		System.out.println("Id" + id);
		return new Product(id, "Laptop", 55000);
	}

	public record Product(Long id, String name, double price) {
	}
}