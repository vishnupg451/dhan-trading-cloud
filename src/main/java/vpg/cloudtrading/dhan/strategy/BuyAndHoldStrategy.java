package vpg.cloudtrading.dhan.strategy;

import java.math.BigDecimal;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import vpg.cloudtrading.dhan.model.OrderRequest;
import vpg.cloudtrading.dhan.model.OrderResponse;
import vpg.cloudtrading.dhan.model.OrderType;
import vpg.cloudtrading.dhan.model.ProductType;
import vpg.cloudtrading.dhan.model.TransactionType;
import vpg.cloudtrading.dhan.service.OrderManagementService;

/**
 * Simple buy-and-hold strategy for testing purposes.
 * 
 * This strategy:
 * - Buys all instruments in the universe once when started
 * - Holds positions until stopped
 * - Does not place any additional orders after initial purchase
 * 
 * Configuration parameters:
 * - quantity: Number of shares to buy per instrument (default: 1)
 * - orderType: Type of order to place (default: MARKET)
 * - productType: Product type for orders (default: INTRADAY)
 * - exchangeSegment: Exchange segment (default: NSE_EQ)
 */
public class BuyAndHoldStrategy implements TradingStrategy {
    
    private static final Logger logger = LoggerFactory.getLogger(BuyAndHoldStrategy.class);
    
    private static final String STRATEGY_ID = "buy-and-hold";
    private static final String STRATEGY_NAME = "Buy and Hold";
    private static final String DESCRIPTION = "Simple test strategy that buys instruments once and holds them";
    
    private final OrderManagementService orderManagementService;
    
    private StrategyConfig config;
    private StrategyStatus status;
    private StrategyMetrics metrics;
    private Instant startTime;
    private boolean initialized;
    private boolean ordersPlaced;
    
    public BuyAndHoldStrategy(OrderManagementService orderManagementService) {
        if (orderManagementService == null) {
            throw new IllegalArgumentException("OrderManagementService cannot be null");
        }
        this.orderManagementService = orderManagementService;
        this.status = StrategyStatus.CREATED;
        this.metrics = new StrategyMetrics();
        this.initialized = false;
        this.ordersPlaced = false;
    }
    
    @Override
    public String getStrategyId() {
        return STRATEGY_ID;
    }
    
    @Override
    public String getStrategyName() {
        return STRATEGY_NAME;
    }
    
    @Override
    public String getDescription() {
        return DESCRIPTION;
    }
    
    @Override
    public void initialize(StrategyConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("Strategy config cannot be null");
        }
        
        if (config.getClientId() == null || config.getClientId().trim().isEmpty()) {
            throw new IllegalArgumentException("Client ID cannot be null or empty");
        }
        
        if (config.getUniverse() == null || config.getUniverse().isEmpty()) {
            logger.warn("Strategy initialized with empty universe for client: {}", config.getClientId());
        }
        
        this.config = config;
        this.initialized = true;
        
        logger.info("Initialized {} strategy for client: {} with {} instruments", 
            STRATEGY_NAME, config.getClientId(), 
            config.getUniverse() != null ? config.getUniverse().size() : 0);
    }
    
    @Override
    public void start() {
        if (!initialized) {
            throw new IllegalStateException("Strategy must be initialized before starting");
        }
        
        if (status == StrategyStatus.RUNNING) {
            logger.warn("Strategy is already running for client: {}", config.getClientId());
            return;
        }
        
        logger.info("Starting {} strategy for client: {}", STRATEGY_NAME, config.getClientId());
        
        this.status = StrategyStatus.RUNNING;
        this.startTime = Instant.now();
        
        // Place initial buy orders if not already placed
        if (!ordersPlaced) {
            placeInitialOrders();
            ordersPlaced = true;
        }
        
        logger.info("Strategy started successfully for client: {}", config.getClientId());
    }
    
    /**
     * Place initial buy orders for all instruments in the universe.
     */
    private void placeInitialOrders() {
        if (config.getUniverse() == null || config.getUniverse().isEmpty()) {
            logger.warn("No instruments in universe, skipping order placement");
            return;
        }
        
        // Get configuration parameters with defaults
        int quantity = config.getParameterOrDefault("quantity", 1);
        String orderTypeStr = config.getParameterOrDefault("orderType", "MARKET");
        String productTypeStr = config.getParameterOrDefault("productType", "INTRADAY");
        String exchangeSegment = config.getParameterOrDefault("exchangeSegment", "NSE_EQ");
        
        OrderType orderType = parseOrderType(orderTypeStr);
        ProductType productType = parseProductType(productTypeStr);
        
        logger.info("Placing {} orders for {} instruments (quantity: {}, orderType: {}, productType: {})",
            config.getUniverse().size(), config.getUniverse().size(), quantity, orderType, productType);
        
        int successCount = 0;
        int failureCount = 0;
        
        for (String securityId : config.getUniverse()) {
            try {
                OrderRequest request = buildOrderRequest(
                    config.getClientId(),
                    securityId,
                    exchangeSegment,
                    quantity,
                    orderType,
                    productType
                );
                
                OrderResponse response = orderManagementService.placeOrder(config.getClientId(), request);
                
                if (response != null && response.getOrderId() != null) {
                    logger.info("Order placed successfully for {}: orderId={}", securityId, response.getOrderId());
                    successCount++;
                    metrics.incrementOrdersPlaced();
                } else {
                    logger.error("Order placement failed for {}: no order ID returned", securityId);
                    failureCount++;
                }
                
            } catch (Exception e) {
                logger.error("Failed to place order for {}: {}", securityId, e.getMessage(), e);
                failureCount++;
            }
        }
        
        logger.info("Initial order placement complete: {} successful, {} failed", successCount, failureCount);
        metrics.setOrdersSuccessful(successCount);
        metrics.setOrdersFailed(failureCount);
    }
    
    /**
     * Build an order request for buying an instrument.
     */
    private OrderRequest buildOrderRequest(String clientId, String securityId, String exchangeSegment,
                                          int quantity, OrderType orderType, ProductType productType) {
        OrderRequest request = new OrderRequest();
        request.setClientId(clientId);
        request.setSecurityId(securityId);
        request.setExchangeSegment(exchangeSegment);
        request.setTransactionType(TransactionType.BUY);
        request.setOrderType(orderType);
        request.setProductType(productType);
        request.setQuantity(quantity);
        request.setValidity("DAY");
        
        // Set price to 0 for MARKET orders (Dhan API requirement)
        if (orderType == OrderType.MARKET) {
            request.setPrice(BigDecimal.ZERO);
        }
        
        return request;
    }
    
    /**
     * Parse order type from string with fallback to MARKET.
     */
    private OrderType parseOrderType(String orderTypeStr) {
        try {
            return OrderType.valueOf(orderTypeStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            logger.warn("Invalid order type '{}', defaulting to MARKET", orderTypeStr);
            return OrderType.MARKET;
        }
    }
    
    /**
     * Parse product type from string with fallback to INTRADAY.
     */
    private ProductType parseProductType(String productTypeStr) {
        try {
            return ProductType.valueOf(productTypeStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            logger.warn("Invalid product type '{}', defaulting to INTRADAY", productTypeStr);
            return ProductType.INTRADAY;
        }
    }
    
    @Override
    public void stop() {
        if (status == StrategyStatus.STOPPED) {
            logger.warn("Strategy is already stopped for client: {}", config.getClientId());
            return;
        }
        
        logger.info("Stopping {} strategy for client: {}", STRATEGY_NAME, config.getClientId());
        
        this.status = StrategyStatus.STOPPED;
        
        if (startTime != null) {
            long uptime = Instant.now().getEpochSecond() - startTime.getEpochSecond();
            metrics.setUptimeSeconds(uptime);
        }
        
        logger.info("Strategy stopped for client: {}. Uptime: {} seconds", 
            config.getClientId(), metrics.getUptimeSeconds());
    }
    
    @Override
    public void pause() {
        if (status != StrategyStatus.RUNNING) {
            logger.warn("Cannot pause strategy that is not running. Current status: {}", status);
            return;
        }
        
        logger.info("Pausing {} strategy for client: {}", STRATEGY_NAME, config.getClientId());
        this.status = StrategyStatus.PAUSED;
    }
    
    @Override
    public void resume() {
        if (status != StrategyStatus.PAUSED) {
            logger.warn("Cannot resume strategy that is not paused. Current status: {}", status);
            return;
        }
        
        logger.info("Resuming {} strategy for client: {}", STRATEGY_NAME, config.getClientId());
        this.status = StrategyStatus.RUNNING;
    }
    
    @Override
    public boolean isRunning() {
        return status == StrategyStatus.RUNNING;
    }
    
    @Override
    public StrategyStatus getStatus() {
        return status;
    }
    
    @Override
    public StrategyMetrics getMetrics() {
        // Update uptime if running
        if (status == StrategyStatus.RUNNING && startTime != null) {
            long uptime = Instant.now().getEpochSecond() - startTime.getEpochSecond();
            metrics.setUptimeSeconds(uptime);
        }
        return metrics;
    }
    
    @Override
    public void destroy() {
        logger.info("Destroying {} strategy for client: {}", STRATEGY_NAME, 
            config != null ? config.getClientId() : "unknown");
        
        if (status == StrategyStatus.RUNNING) {
            stop();
        }
        
        this.config = null;
        this.initialized = false;
    }
    
    /**
     * Get the strategy configuration.
     * @return strategy configuration
     */
    public StrategyConfig getConfig() {
        return config;
    }
    
    /**
     * Check if strategy is initialized.
     * @return true if initialized
     */
    public boolean isInitialized() {
        return initialized;
    }
}
