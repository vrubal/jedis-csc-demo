package com.example.csc.controller;

import java.util.Optional;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.csc.model.Product;
import com.example.csc.service.ProductService;

/**
 * Product catalog REST API.
 *
 * GET  /products/{id}  — served from CSC local cache after the first hit;
 *                        response includes X-Cache: HIT|MISS header.
 * POST /products/{id}  — writes to Redis, which triggers automatic CSC
 *                        invalidation on every connected client.
 * DELETE /products/{id}
 */
@RestController
@RequestMapping("/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping("/{id}")
    public ResponseEntity<Product> getProduct(@PathVariable String id) {
        long hitsBefore = productService.getHitCount();
        Optional<Product> product = productService.findById(id);
        String cacheHeader = productService.getHitCount() > hitsBefore ? "HIT" : "MISS";

        return product
                .map(p -> ResponseEntity.ok()
                        .header("X-Cache", cacheHeader)
                        .body(p))
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/{id}")
    public ResponseEntity<Product> saveProduct(@PathVariable String id,
            @RequestBody Product product) {
        product.setId(id);
        Product saved = productService.save(product);
        return ResponseEntity.ok(saved);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteProduct(@PathVariable String id) {
        boolean deleted = productService.delete(id);
        return deleted ? ResponseEntity.ok().build() : ResponseEntity.notFound().build();
    }
}
