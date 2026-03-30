package vpg.cloudtrading.dhan.service;

import java.util.List;

import vpg.cloudtrading.dhan.model.ModifyOrderRequest;
import vpg.cloudtrading.dhan.model.Order;
import vpg.cloudtrading.dhan.model.OrderRequest;
import vpg.cloudtrading.dhan.model.OrderResponse;

/**
 * Service interface for order management operations.
 * Handles order placement, modification, cancellation, and retrieval.
 */
public interface OrderManagementService {

    /**
     * Place a new order for the specified client.
     *
     * @param clientId the Dhan client ID
     * @param request the order request details
     * @return the order response with order ID and status
     */
    OrderResponse placeOrder(String clientId, OrderRequest request);

    /**
     * Modify an existing order.
     *
     * @param clientId the Dhan client ID
     * @param orderId the order ID to modify
     * @param request the modification request details
     * @return the order response with updated order ID and status
     */
    OrderResponse modifyOrder(String clientId, String orderId, ModifyOrderRequest request);

    /**
     * Cancel an existing order.
     *
     * @param clientId the Dhan client ID
     * @param orderId the order ID to cancel
     * @return the order response with order ID and status
     */
    OrderResponse cancelOrder(String clientId, String orderId);

    /**
     * Get a specific order by order ID.
     *
     * @param clientId the Dhan client ID
     * @param orderId the order ID to retrieve
     * @return the order details, or null if not found
     */
    Order getOrder(String clientId, String orderId);

    /**
     * Get all orders for a client, optionally filtered.
     *
     * @param clientId the Dhan client ID
     * @param filter optional filter criteria
     * @return list of matching orders
     */
    List<Order> getOrders(String clientId, OrderFilter filter);

    /**
     * Sync order status from Dhan API for all orders of a client.
     *
     * @param clientId the Dhan client ID
     */
    void syncOrderStatus(String clientId);

    /**
     * Filter criteria for retrieving orders.
     */
    record OrderFilter(
        String exchangeSegment,
        String orderStatus,
        String transactionType,
        String fromDate,
        String toDate
    ) {
        public OrderFilter() {
            this(null, null, null, null, null);
        }
    }
}