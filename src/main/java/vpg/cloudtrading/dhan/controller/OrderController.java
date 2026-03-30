package vpg.cloudtrading.dhan.controller;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import vpg.cloudtrading.dhan.exception.ClientNotFoundException;
import vpg.cloudtrading.dhan.exception.OrderNotFoundException;
import vpg.cloudtrading.dhan.model.ModifyOrderRequest;
import vpg.cloudtrading.dhan.model.Order;
import vpg.cloudtrading.dhan.model.OrderRequest;
import vpg.cloudtrading.dhan.model.OrderResponse;
import vpg.cloudtrading.dhan.service.OrderManagementService;
import vpg.cloudtrading.dhan.validation.OrderValidationException;
import vpg.cloudtrading.dhan.validation.OrderValidator;

/**
 * REST controller for order management operations.
 * Protected by Basic Authentication.
 *
 * Endpoints:
 * - POST /api/orders/{clientId} - Place a new order
 * - GET /api/orders/{clientId} - Get all orders for client
 * - GET /api/orders/{clientId}/{orderId} - Get specific order
 * - PUT /api/orders/{clientId}/{orderId} - Modify an order
 * - DELETE /api/orders/{clientId}/{orderId} - Cancel an order
 * - POST /api/orders/{clientId}/sync - Sync order status from Dhan API
 */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderManagementService orderManagementService;
    private final OrderValidator orderValidator;

    public OrderController(OrderManagementService orderManagementService, OrderValidator orderValidator) {
        this.orderManagementService = orderManagementService;
        this.orderValidator = orderValidator;
    }

    /**
     * Place a new order.
     *
     * @param clientId the Dhan client ID
     * @param request the order request
     * @return the order response
     */
    @PostMapping("/{clientId}")
    public ResponseEntity<?> placeOrder(@PathVariable String clientId, @RequestBody OrderRequest request) {
        try {
            // Set dhanClientId from path variable (required by Dhan API)
            request.setClientId(clientId);
            
            // Validate order request
            orderValidator.validate(request);

            OrderResponse response = orderManagementService.placeOrder(clientId, request);
            return ResponseEntity.ok(response);

        } catch (OrderValidationException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Validation failed", "message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Validation failed", "message", e.getMessage()));
        } catch (ClientNotFoundException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Client not found", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to place order", "message", e.getMessage()));
        }
    }

    /**
     * Get all orders for a client, optionally filtered.
     *
     * @param clientId the Dhan client ID
     * @param exchangeSegment optional exchange segment filter
     * @param orderStatus optional order status filter
     * @param transactionType optional transaction type filter
     * @return list of orders
     */
    @GetMapping("/{clientId}")
    public ResponseEntity<?> getOrders(
            @PathVariable String clientId,
            @RequestParam(required = false) String exchangeSegment,
            @RequestParam(required = false) String orderStatus,
            @RequestParam(required = false) String transactionType) {
        try {
            var filter = new OrderManagementService.OrderFilter(
                    exchangeSegment, orderStatus, transactionType, null, null);
            var orders = orderManagementService.getOrders(clientId, filter);
            return ResponseEntity.ok(orders);

        } catch (ClientNotFoundException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Client not found", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to retrieve orders", "message", e.getMessage()));
        }
    }

    /**
     * Get a specific order by order ID.
     *
     * @param clientId the Dhan client ID
     * @param orderId the order ID
     * @return the order details
     */
    @GetMapping("/{clientId}/{orderId}")
    public ResponseEntity<?> getOrder(@PathVariable String clientId, @PathVariable String orderId) {
        try {
            Order order = orderManagementService.getOrder(clientId, orderId);
            if (order == null) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.ok(order);

        } catch (ClientNotFoundException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Client not found", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to retrieve order", "message", e.getMessage()));
        }
    }

    /**
     * Modify an existing order.
     *
     * @param clientId the Dhan client ID
     * @param orderId the order ID to modify
     * @param request the modification request
     * @return the order response
     */
    @PutMapping("/{clientId}/{orderId}")
    public ResponseEntity<?> modifyOrder(
            @PathVariable String clientId,
            @PathVariable String orderId,
            @RequestBody ModifyOrderRequest request) {
        try {
            // Validate modification request
            validateModifyRequest(request);

            OrderResponse response = orderManagementService.modifyOrder(clientId, orderId, request);
            return ResponseEntity.ok(response);

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Validation failed", "message", e.getMessage()));
        } catch (ClientNotFoundException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Client not found", "message", e.getMessage()));
        } catch (OrderNotFoundException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Order not found", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to modify order", "message", e.getMessage()));
        }
    }

    /**
     * Validate modify order request.
     */
    private void validateModifyRequest(ModifyOrderRequest request) {
        List<String> errors = new ArrayList<>();

        if (request.getQuantity() <= 0) {
            errors.add("Quantity must be positive");
        }
        if (request.getPrice() != null && request.getPrice().compareTo(java.math.BigDecimal.ZERO) <= 0) {
            errors.add("Price must be positive");
        }
        if (request.getTriggerPrice() != null && request.getTriggerPrice().compareTo(java.math.BigDecimal.ZERO) <= 0) {
            errors.add("Trigger price must be positive");
        }

        if (!errors.isEmpty()) {
            throw new IllegalArgumentException(String.join(", ", errors));
        }
    }

    /**
     * Cancel an existing order.
     *
     * @param clientId the Dhan client ID
     * @param orderId the order ID to cancel
     * @return the order response
     */
    @DeleteMapping("/{clientId}/{orderId}")
    public ResponseEntity<?> cancelOrder(@PathVariable String clientId, @PathVariable String orderId) {
        try {
            OrderResponse response = orderManagementService.cancelOrder(clientId, orderId);
            return ResponseEntity.ok(response);

        } catch (ClientNotFoundException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Client not found", "message", e.getMessage()));
        } catch (OrderNotFoundException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Order not found", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to cancel order", "message", e.getMessage()));
        }
    }

    /**
     * Sync order status from Dhan API.
     *
     * @param clientId the Dhan client ID
     * @return success message
     */
    @PostMapping("/{clientId}/sync")
    public ResponseEntity<?> syncOrderStatus(@PathVariable String clientId) {
        try {
            orderManagementService.syncOrderStatus(clientId);
            return ResponseEntity.ok(Map.of(
                    "message", "Order status synced successfully",
                    "clientId", clientId
            ));

        } catch (ClientNotFoundException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Client not found", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to sync order status", "message", e.getMessage()));
        }
    }
}