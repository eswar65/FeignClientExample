package com.apps.product;

import java.math.BigDecimal;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/products")
public class ProductController {
    // Small demonstration catalog. Replace this with a product repository in production.
    private static final Map<Long, Product> PRODUCTS = Map.of(
        101L, new Product(101L, "Laptop", new BigDecimal("55000.00")),
        102L, new Product(102L, "Mobile", new BigDecimal("25000.00")));

    @GetMapping("/{id}")
    public Product getProduct(@PathVariable("id") Long id) {
        Product product = PRODUCTS.get(id);
        if (product == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found");
        }
        return product;
    }

    public record Product(Long id, String name, BigDecimal price) {}
}
