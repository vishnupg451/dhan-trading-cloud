package vpg.cloudtrading.dhan.service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import vpg.cloudtrading.dhan.client.DhanApiClient;
import vpg.cloudtrading.dhan.context.AccountContext;
import vpg.cloudtrading.dhan.exception.ClientNotFoundException;
import vpg.cloudtrading.dhan.exception.OrderNotFoundException;
import vpg.cloudtrading.dhan.model.ModifyOrderRequest;
import vpg.cloudtrading.dhan.model.Order;
import vpg.cloudtrading.dhan.model.OrderRequest;
import vpg.cloudtrading.dhan.model.OrderResponse;

/**
 * Implementation of OrderManagementService.
 * Handles order lifecycle management with caching and error handling.
 */
@Service
public class OrderManagementServiceImpl implements OrderManagementService {

    private static final Logger logger = LoggerFactory.getLogger(OrderManagementServiceImpl.class);

    private final DhanApiClient dhanApiClient;
    private final ClientRegistryService clientRegistryService;
    private final Map<String, List<Order>> orderCache = new ConcurrentHashMap<>();

    public OrderManagementServiceImpl(DhanApiClient dhanApiClient, ClientRegistryService clientRegistryService) {
        this.dhanApiClient = dhanApiClient;
        this.clientRegistryService = clientRegistryService;
    }

    @Override
    public OrderResponse placeOrder(String clientId, OrderRequest request) {
        logger.info("Placing order for client: {}, securityId: {}, quantity: {}",
                clientId, request.getSecurityId(), request.getQuantity());

        // Set account context for authentication
        setAccountContext(clientId);

        OrderResponse response = dhanApiClient.placeOrder(clientId, request);

        if (response != null && "success".equalsIgnoreCase(response.getOrderStatus())) {
            invalidateOrderCache(clientId);
            logger.info("Order placed successfully. OrderId: {}", response.getOrderId());
        }

        return response;
    }

    @Override
    public OrderResponse modifyOrder(String clientId, String orderId, ModifyOrderRequest request) {
        logger.info("Modifying order for client: {}, orderId: {}", clientId, orderId);

        // Set account context for authentication
        setAccountContext(clientId);

        // Check if order exists before attempting modification
        Order existingOrder = dhanApiClient.getOrderById(clientId, orderId);
        if (existingOrder == null) {
            logger.warn("Order not found for modification: {}", orderId);
            throw new OrderNotFoundException(orderId);
        }

        // Set dhanClientId and orderId in request body (required by Dhan API)
        request.setClientId(clientId);
        request.setOrderId(orderId);
        
        // Set default validity if not provided (required by Dhan API)
        if (request.getValidity() == null) {
            request.setValidity("DAY");
        }

        OrderResponse response = dhanApiClient.modifyOrder(clientId, orderId, request);

        if (response != null && "success".equalsIgnoreCase(response.getOrderStatus())) {
            invalidateOrderCache(clientId);
            logger.info("Order modified successfully. OrderId: {}", orderId);
        }

        return response;
    }

    @Override
    public OrderResponse cancelOrder(String clientId, String orderId) {
        logger.info("Cancelling order for client: {}, orderId: {}", clientId, orderId);

        // Set account context for authentication
        setAccountContext(clientId);

        // Check if order exists before attempting cancellation
        Order existingOrder = dhanApiClient.getOrderById(clientId, orderId);
        if (existingOrder == null) {
            logger.warn("Order not found for cancellation: {}", orderId);
            throw new OrderNotFoundException(orderId);
        }

        OrderResponse response = dhanApiClient.cancelOrder(clientId, orderId);

        if (response != null && "success".equalsIgnoreCase(response.getOrderStatus())) {
            invalidateOrderCache(clientId);
            logger.info("Order cancelled successfully. OrderId: {}", orderId);
        }

        return response;
    }

    @Override
    public Order getOrder(String clientId, String orderId) {
        logger.debug("Getting order for client: {}, orderId: {}", clientId, orderId);

        // Set account context for authentication
        setAccountContext(clientId);

        return dhanApiClient.getOrderById(clientId, orderId);
    }

    @Override
    public List<Order> getOrders(String clientId, OrderFilter filter) {
        logger.debug("Getting orders for client: {} with filter: {}", clientId, filter);

        // Set account context for authentication
        setAccountContext(clientId);

        List<Order> orders = orderCache.get(clientId);
        if (orders == null) {
            orders = dhanApiClient.getOrders(clientId);
            orderCache.put(clientId, orders);
        }

        return applyFilter(orders, filter);
    }

    @Override
    public void syncOrderStatus(String clientId) {
        logger.info("Syncing order status for client: {}", clientId);

        // Set account context for authentication
        setAccountContext(clientId);

        List<Order> freshOrders = dhanApiClient.getOrders(clientId);
        orderCache.put(clientId, freshOrders);

        logger.info("Synced {} orders for client: {}", freshOrders.size(), clientId);
    }

    /**
     * Set the account context for the current thread for authentication.
     * 
     * @throws ClientNotFoundException if client is not found or has no access token
     */
    private void setAccountContext(String clientId) {
        var clientConfig = clientRegistryService.getClient(clientId);
        if (clientConfig == null || clientConfig.getAccessToken() == null) {
            logger.warn("Client not found or has no access token: {}", clientId);
            throw new ClientNotFoundException(clientId);
        }
        AccountContext.setCurrentContext(clientId, clientConfig.getAccessToken());
        logger.debug("Set account context for client: {}", clientId);
    }

    private List<Order> applyFilter(List<Order> orders, OrderFilter filter) {
        if (filter == null) {
            return orders;
        }

        return orders.stream()
                .filter(order -> filter.exchangeSegment() == null ||
                        filter.exchangeSegment().equals(order.getExchangeSegment()))
                .filter(order -> filter.orderStatus() == null ||
                        filter.orderStatus().equals(order.getOrderStatus()))
                .filter(order -> filter.transactionType() == null ||
                        filter.transactionType().equals(order.getTransactionType()))
                .collect(Collectors.toList());
    }

    private void invalidateOrderCache(String clientId) {
        orderCache.remove(clientId);
    }
}