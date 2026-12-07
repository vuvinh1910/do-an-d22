package com.platform.sampleapi.controller;

import com.platform.sampleapi.model.OrderRequest;
import com.platform.sampleapi.model.ProductRequest;
import com.platform.sampleapi.model.ProductResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Demo controller intentionally seeded with common REST API defects so that
 * the Automated OpenAPI Testing Platform can detect them during live demonstrations:
 * 1) Missing @Valid / min boundary validation on POST /api/v1/products
 * 2) Missing required field validation causing HTTP 500 on POST /api/v1/orders
 * 3) Response schema mismatch (wrong property name & string price) on GET /api/v1/products/{id}
 * 4) Incorrect 200 OK instead of 404 Not Found on DELETE /api/v1/products/{id}
 * 5) Missing authentication enforcement on GET /api/v1/orders/admin
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Demo Store (Seeded Bugs)", description = "Endpoints with intentional defects for OpenAPI testing demo")
public class DemoBuggyStoreController {

    private final Map<UUID, ProductResponse> products = new ConcurrentHashMap<>();
    private final List<Map<String, Object>> orders = new ArrayList<>();

    public DemoBuggyStoreController() {
        UUID sampleId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        products.put(sampleId, ProductResponse.builder()
                .id(sampleId)
                .name("OpenAPI Testing Handbook")
                .price(29.99)
                .stock(50)
                .build());
    }

    // BUG #1: OpenAPI declares price >= 1 and required fields, but controller accepts negative/null values and returns 201
    @PostMapping("/products")
    @Operation(
            summary = "Create product (Bug #1: Missing min/required validation)",
            responses = {
                    @ApiResponse(responseCode = "201", description = "Created",
                            content = @Content(schema = @Schema(implementation = ProductResponse.class))),
                    @ApiResponse(responseCode = "400", description = "Validation error")
            }
    )
    public ResponseEntity<ProductResponse> createProduct(@RequestBody ProductRequest request) {
        UUID id = UUID.randomUUID();
        ProductResponse product = ProductResponse.builder()
                .id(id)
                .name(request.getName())
                .price(request.getPrice())
                .stock(request.getStock() != null ? request.getStock() : 0)
                .build();
        products.put(id, product);
        return ResponseEntity.status(HttpStatus.CREATED).body(product);
    }

    // BUG #3: OpenAPI documents ProductResponse (name: string, price: number),
    // but response uses 'productTitle' and price as formatted String -> JSON_SCHEMA assertion catches this!
    @GetMapping("/products/{id}")
    @Operation(
            summary = "Get product by ID (Bug #3: Response schema mismatch)",
            responses = {
                    @ApiResponse(responseCode = "200", description = "OK",
                            content = @Content(schema = @Schema(implementation = ProductResponse.class))),
                    @ApiResponse(responseCode = "404", description = "Not found")
            }
    )
    public ResponseEntity<Map<String, Object>> getProductById(@PathVariable UUID id) {
        ProductResponse product = products.get(id);
        if (product == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        Map<String, Object> mismatchedPayload = new LinkedHashMap<>();
        mismatchedPayload.put("id", product.getId());
        mismatchedPayload.put("productTitle", product.getName()); // wrong key (expected: name)
        mismatchedPayload.put("price", String.valueOf(product.getPrice())); // wrong type (expected: number)
        mismatchedPayload.put("stock", product.getStock());
        return ResponseEntity.ok(mismatchedPayload);
    }

    // BUG #4: Returns 200 OK instead of 404 when deleting a non-existent product ID
    @DeleteMapping("/products/{id}")
    @Operation(
            summary = "Delete product (Bug #4: Returns 200 for missing resource)",
            responses = {
                    @ApiResponse(responseCode = "204", description = "Deleted"),
                    @ApiResponse(responseCode = "404", description = "Not found")
            }
    )
    public ResponseEntity<Map<String, String>> deleteProduct(@PathVariable UUID id) {
        products.remove(id);
        return ResponseEntity.ok(Map.of("message", "Deleted"));
    }

    // BUG #2: Missing @Valid / null check on required customerEmail & quantity -> NullPointerException (HTTP 500)
    @PostMapping("/orders")
    @Operation(
            summary = "Create order (Bug #2: HTTP 500 when required fields omitted)",
            responses = {
                    @ApiResponse(responseCode = "201", description = "Order created"),
                    @ApiResponse(responseCode = "400", description = "Invalid request")
            }
    )
    public ResponseEntity<Map<String, Object>> createOrder(@RequestBody OrderRequest request) {
        String normalizedEmail = request.getCustomerEmail().trim().toLowerCase();
        int totalItems = request.getQuantity() * 1;
        Map<String, Object> order = new LinkedHashMap<>();
        order.put("orderId", UUID.randomUUID());
        order.put("productId", request.getProductId());
        order.put("customerEmail", normalizedEmail);
        order.put("quantity", totalItems);
        orders.add(order);
        return ResponseEntity.status(HttpStatus.CREATED).body(order);
    }

    // BUG #5: OpenAPI declares Bearer auth requirement, but endpoint leaks admin orders without checking Authorization
    @GetMapping("/orders/admin")
    @Operation(
            summary = "List all admin orders (Bug #5: Broken Auth check)",
            security = @SecurityRequirement(name = "bearerAuth"),
            responses = {
                    @ApiResponse(responseCode = "200", description = "OK"),
                    @ApiResponse(responseCode = "401", description = "Unauthorized")
            }
    )
    public ResponseEntity<List<Map<String, Object>>> getAdminOrders(
            @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        // Intentionally ignores missing/invalid authHeader
        return ResponseEntity.ok(orders);
    }
}
