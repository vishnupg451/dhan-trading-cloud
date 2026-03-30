package vpg.cloudtrading.dhan.strategy;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.Mock;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import vpg.cloudtrading.dhan.model.OrderRequest;
import vpg.cloudtrading.dhan.model.OrderResponse;
import vpg.cloudtrading.dhan.model.OrderType;
import vpg.cloudtrading.dhan.model.ProductType;
import vpg.cloudtrading.dhan.model.TransactionType;
import vpg.cloudtrading.dhan.service.OrderManagementService;

/**
 * Unit tests for BuyAndHoldStrategy.
 */
@ExtendWith(MockitoExtension.class)
class BuyAndHoldStrategyTest {
    
    @Mock
    private OrderManagementService orderManagementService;
    
    private BuyAndHoldStrategy strategy;
    
    @BeforeEach
    void setUp() {
        strategy = new BuyAndHoldStrategy(orderManagementService);
    }
    
    @Test
    void testConstructorWithNullService() {
        assertThrows(IllegalArgumentException.class, () -> {
            new BuyAndHoldStrategy(null);
        });
    }
    
    @Test
    void testGetStrategyId() {
        assertEquals("buy-and-hold", strategy.getStrategyId());
    }
    
    @Test
    void testGetStrategyName() {
        assertEquals("Buy and Hold", strategy.getStrategyName());
    }
    
    @Test
    void testGetDescription() {
        assertNotNull(strategy.getDescription());
        assertTrue(strategy.getDescription().contains("buy"));
    }
    
    @Test
    void testInitializeWithValidConfig() {
        StrategyConfig config = createTestConfig();
        
        strategy.initialize(config);
        
        assertTrue(strategy.isInitialized());
        assertEquals(config, strategy.getConfig());
    }
    
    @Test
    void testInitializeWithNullConfig() {
        assertThrows(IllegalArgumentException.class, () -> {
            strategy.initialize(null);
        });
    }
    
    @Test
    void testInitializeWithNullClientId() {
        StrategyConfig config = new StrategyConfig();
        config.setClientId(null);
        
        assertThrows(IllegalArgumentException.class, () -> {
            strategy.initialize(config);
        });
    }
    
    @Test
    void testInitializeWithEmptyClientId() {
        StrategyConfig config = new StrategyConfig();
        config.setClientId("  ");
        
        assertThrows(IllegalArgumentException.class, () -> {
            strategy.initialize(config);
        });
    }
    
    @Test
    void testStartWithoutInitialization() {
        assertThrows(IllegalStateException.class, () -> {
            strategy.start();
        });
    }
    
    @Test
    void testStartPlacesOrders() {
        // Setup
        StrategyConfig config = createTestConfig();
        strategy.initialize(config);
        
        OrderResponse response = new OrderResponse();
        response.setOrderId("ORDER123");
        when(orderManagementService.placeOrder(eq("CLIENT1"), any(OrderRequest.class)))
            .thenReturn(response);
        
        // Execute
        strategy.start();
        
        // Verify
        assertTrue(strategy.isRunning());
        assertEquals(StrategyStatus.RUNNING, strategy.getStatus());
        verify(orderManagementService, times(2)).placeOrder(eq("CLIENT1"), any(OrderRequest.class));
    }
    
    @Test
    void testStartPlacesOrdersWithCorrectParameters() {
        // Setup
        StrategyConfig config = createTestConfig();
        config.setParameter("quantity", 10);
        config.setParameter("orderType", "MARKET");
        config.setParameter("productType", "INTRADAY");
        strategy.initialize(config);
        
        OrderResponse response = new OrderResponse();
        response.setOrderId("ORDER123");
        when(orderManagementService.placeOrder(eq("CLIENT1"), any(OrderRequest.class)))
            .thenReturn(response);
        
        // Execute
        strategy.start();
        
        // Verify order parameters
        ArgumentCaptor<OrderRequest> captor = ArgumentCaptor.forClass(OrderRequest.class);
        verify(orderManagementService, times(2)).placeOrder(eq("CLIENT1"), captor.capture());
        
        List<OrderRequest> requests = captor.getAllValues();
        assertEquals(2, requests.size());
        
        OrderRequest firstOrder = requests.get(0);
        assertEquals("CLIENT1", firstOrder.getClientId());
        assertEquals(10, firstOrder.getQuantity());
        assertEquals(OrderType.MARKET, firstOrder.getOrderType());
        assertEquals(ProductType.INTRADAY, firstOrder.getProductType());
        assertEquals(TransactionType.BUY, firstOrder.getTransactionType());
        assertEquals(BigDecimal.ZERO, firstOrder.getPrice());
    }
    
    @Test
    void testStartWithEmptyUniverse() {
        // Setup
        StrategyConfig config = new StrategyConfig("CLIENT1", "buy-and-hold", List.of());
        strategy.initialize(config);
        
        // Execute
        strategy.start();
        
        // Verify no orders placed
        verify(orderManagementService, never()).placeOrder(any(), any());
        assertTrue(strategy.isRunning());
    }
    
    @Test
    void testStartAlreadyRunning() {
        // Setup
        StrategyConfig config = createTestConfig();
        strategy.initialize(config);
        
        OrderResponse response = new OrderResponse();
        response.setOrderId("ORDER123");
        when(orderManagementService.placeOrder(any(), any())).thenReturn(response);
        
        strategy.start();
        
        // Execute - start again
        strategy.start();
        
        // Verify orders only placed once
        verify(orderManagementService, times(2)).placeOrder(any(), any());
    }
    
    @Test
    void testStartHandlesOrderFailure() {
        // Setup
        StrategyConfig config = createTestConfig();
        strategy.initialize(config);
        
        when(orderManagementService.placeOrder(eq("CLIENT1"), any(OrderRequest.class)))
            .thenThrow(new RuntimeException("Order failed"));
        
        // Execute - should not throw
        strategy.start();
        
        // Verify strategy is still running despite failures
        assertTrue(strategy.isRunning());
        StrategyMetrics metrics = strategy.getMetrics();
        assertEquals(0, metrics.getSuccessfulOrders());
        assertEquals(2, metrics.getFailedOrders());
    }
    
    @Test
    void testStop() {
        // Setup
        StrategyConfig config = createTestConfig();
        strategy.initialize(config);
        
        OrderResponse response = new OrderResponse();
        response.setOrderId("ORDER123");
        when(orderManagementService.placeOrder(any(), any())).thenReturn(response);
        
        strategy.start();
        
        // Execute
        strategy.stop();
        
        // Verify
        assertFalse(strategy.isRunning());
        assertEquals(StrategyStatus.STOPPED, strategy.getStatus());
        assertTrue(strategy.getMetrics().getUptimeSeconds() >= 0);
    }
    
    @Test
    void testStopAlreadyStopped() {
        // Setup
        StrategyConfig config = createTestConfig();
        strategy.initialize(config);
        
        OrderResponse response = new OrderResponse();
        response.setOrderId("ORDER123");
        when(orderManagementService.placeOrder(any(), any())).thenReturn(response);
        
        strategy.start();
        strategy.stop();
        
        // Execute - stop again (should not throw)
        strategy.stop();
        
        // Verify
        assertEquals(StrategyStatus.STOPPED, strategy.getStatus());
    }
    
    @Test
    void testPause() {
        // Setup
        StrategyConfig config = createTestConfig();
        strategy.initialize(config);
        
        OrderResponse response = new OrderResponse();
        response.setOrderId("ORDER123");
        when(orderManagementService.placeOrder(any(), any())).thenReturn(response);
        
        strategy.start();
        
        // Execute
        strategy.pause();
        
        // Verify
        assertFalse(strategy.isRunning());
        assertEquals(StrategyStatus.PAUSED, strategy.getStatus());
    }
    
    @Test
    void testPauseWhenNotRunning() {
        // Setup
        StrategyConfig config = createTestConfig();
        strategy.initialize(config);
        
        // Execute - pause without starting (should not throw)
        strategy.pause();
        
        // Verify status unchanged
        assertEquals(StrategyStatus.CREATED, strategy.getStatus());
    }
    
    @Test
    void testResume() {
        // Setup
        StrategyConfig config = createTestConfig();
        strategy.initialize(config);
        
        OrderResponse response = new OrderResponse();
        response.setOrderId("ORDER123");
        when(orderManagementService.placeOrder(any(), any())).thenReturn(response);
        
        strategy.start();
        strategy.pause();
        
        // Execute
        strategy.resume();
        
        // Verify
        assertTrue(strategy.isRunning());
        assertEquals(StrategyStatus.RUNNING, strategy.getStatus());
    }
    
    @Test
    void testResumeWhenNotPaused() {
        // Setup
        StrategyConfig config = createTestConfig();
        strategy.initialize(config);
        
        // Execute - resume without pausing (should not throw)
        strategy.resume();
        
        // Verify status unchanged
        assertEquals(StrategyStatus.CREATED, strategy.getStatus());
    }
    
    @Test
    void testGetMetrics() {
        // Setup
        StrategyConfig config = createTestConfig();
        strategy.initialize(config);
        
        OrderResponse response = new OrderResponse();
        response.setOrderId("ORDER123");
        when(orderManagementService.placeOrder(any(), any())).thenReturn(response);
        
        strategy.start();
        
        // Execute
        StrategyMetrics metrics = strategy.getMetrics();
        
        // Verify
        assertNotNull(metrics);
        assertEquals(2, metrics.getTotalOrders());
        assertEquals(2, metrics.getSuccessfulOrders());
        assertEquals(0, metrics.getFailedOrders());
        assertTrue(metrics.getUptimeSeconds() >= 0);
    }
    
    @Test
    void testDestroy() {
        // Setup
        StrategyConfig config = createTestConfig();
        strategy.initialize(config);
        
        OrderResponse response = new OrderResponse();
        response.setOrderId("ORDER123");
        when(orderManagementService.placeOrder(any(), any())).thenReturn(response);
        
        strategy.start();
        
        // Execute
        strategy.destroy();
        
        // Verify
        assertFalse(strategy.isRunning());
        assertFalse(strategy.isInitialized());
    }
    
    @Test
    void testDestroyStopsRunningStrategy() {
        // Setup
        StrategyConfig config = createTestConfig();
        strategy.initialize(config);
        
        OrderResponse response = new OrderResponse();
        response.setOrderId("ORDER123");
        when(orderManagementService.placeOrder(any(), any())).thenReturn(response);
        
        strategy.start();
        assertTrue(strategy.isRunning());
        
        // Execute
        strategy.destroy();
        
        // Verify
        assertFalse(strategy.isRunning());
        assertEquals(StrategyStatus.STOPPED, strategy.getStatus());
    }
    
    @Test
    void testOrderTypeParsingWithInvalidValue() {
        // Setup
        StrategyConfig config = createTestConfig();
        config.setParameter("orderType", "INVALID_TYPE");
        strategy.initialize(config);
        
        OrderResponse response = new OrderResponse();
        response.setOrderId("ORDER123");
        when(orderManagementService.placeOrder(any(), any())).thenReturn(response);
        
        // Execute
        strategy.start();
        
        // Verify - should default to MARKET
        ArgumentCaptor<OrderRequest> captor = ArgumentCaptor.forClass(OrderRequest.class);
        verify(orderManagementService, atLeastOnce()).placeOrder(any(), captor.capture());
        assertEquals(OrderType.MARKET, captor.getValue().getOrderType());
    }
    
    @Test
    void testProductTypeParsingWithInvalidValue() {
        // Setup
        StrategyConfig config = createTestConfig();
        config.setParameter("productType", "INVALID_PRODUCT");
        strategy.initialize(config);
        
        OrderResponse response = new OrderResponse();
        response.setOrderId("ORDER123");
        when(orderManagementService.placeOrder(any(), any())).thenReturn(response);
        
        // Execute
        strategy.start();
        
        // Verify - should default to INTRADAY
        ArgumentCaptor<OrderRequest> captor = ArgumentCaptor.forClass(OrderRequest.class);
        verify(orderManagementService, atLeastOnce()).placeOrder(any(), captor.capture());
        assertEquals(ProductType.INTRADAY, captor.getValue().getProductType());
    }
    
    /**
     * Helper method to create a test configuration.
     */
    private StrategyConfig createTestConfig() {
        List<String> universe = Arrays.asList("1333", "25"); // NIFTY, BANKNIFTY
        StrategyConfig config = new StrategyConfig("CLIENT1", "buy-and-hold", universe);
        config.setParameter("quantity", 1);
        config.setParameter("orderType", "MARKET");
        config.setParameter("productType", "INTRADAY");
        config.setParameter("exchangeSegment", "NSE_EQ");
        return config;
    }
}
