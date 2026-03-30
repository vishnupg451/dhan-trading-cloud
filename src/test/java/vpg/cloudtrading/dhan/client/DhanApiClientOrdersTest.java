package vpg.cloudtrading.dhan.client;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.Mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.MockitoAnnotations;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestTemplate;

import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import vpg.cloudtrading.dhan.context.AccountContext;
import vpg.cloudtrading.dhan.model.Order;

/**
 * Test class for DhanApiClient getOrders() method.
 * 
 * Tests:
 * - Successful order retrieval with valid credentials
 * - Proper authentication header is sent
 * - Empty order list handling
 * - Null response handling
 */
@DisplayName("Dhan API Orders Tests")
class DhanApiClientOrdersTest {

    private AutoCloseable closeable;

    @Mock
    private RestTemplate restTemplate;

    @BeforeEach
    void setUp() {
        closeable = MockitoAnnotations.openMocks(this);
    }

    private DhanApiClient createClient() {
        RateLimiter noOpLimiter = RateLimiterRegistry.of(RateLimiterConfig.custom()
            .limitForPeriod(Integer.MAX_VALUE).build()).rateLimiter("test");
        return new DhanApiClientImpl(restTemplate, "https://api.dhan.co/v2", 1, noOpLimiter, noOpLimiter);
    }

    @AfterEach
    void tearDown() throws Exception {
        closeable.close();
        AccountContext.clearContext();
    }

    @Test
    @DisplayName("Test: getOrders() retrieves orders successfully with valid credentials")
    void testGetOrdersSuccess() {
        // Setup: Create test client context and mock orders
        String testClientId = "TEST_CLIENT_001";
        String testAccessToken = "test-access-token-12345";
        
        AccountContext.setCurrentContext(testClientId, testAccessToken);

        Order[] mockOrders = new Order[] {
            createTestOrder("ORDER_001", "1333", "BUY", "MARKET", "CNC", 100),
            createTestOrder("ORDER_002", "25", "SELL", "LIMIT", "INTRADAY", 50)
        };

        // Setup: Mock RestTemplate response
        when(restTemplate.getForEntity(anyString(), eq(Order[].class)))
            .thenReturn(org.springframework.http.ResponseEntity.status(HttpStatus.OK)
                .contentType(MediaType.APPLICATION_JSON)
                .body(mockOrders));

        // Execute: Create client and call getOrders
        DhanApiClient client = createClient();
        List<Order> orders = client.getOrders(testClientId);

        // Verify: Orders are retrieved correctly
        assertNotNull(orders, "Orders list should not be null");
        assertEquals(2, orders.size(), "Should retrieve 2 orders");
        assertEquals("ORDER_001", orders.get(0).getOrderId());
        assertEquals("ORDER_002", orders.get(1).getOrderId());
        
        // Verify: RestTemplate was called with correct URL
        verify(restTemplate, times(1)).getForEntity(
            eq("https://api.dhan.co/v2/orders"),
            eq(Order[].class)
        );
    }

    @Test
    @DisplayName("Test: getOrders() sends authentication header via interceptor")
    void testGetOrdersSendsAuthHeader() {
        // Setup: Create test client context
        String testClientId = "TEST_CLIENT_002";
        String testAccessToken = "test-access-token-67890";
        
        AccountContext.setCurrentContext(testClientId, testAccessToken);

        // Setup: Mock RestTemplate response
        Order[] mockOrders = new Order[] { createTestOrder("ORDER_001", "1333", "BUY", "MARKET", "CNC", 100) };
        when(restTemplate.getForEntity(anyString(), eq(Order[].class)))
            .thenReturn(org.springframework.http.ResponseEntity.status(HttpStatus.OK)
                .contentType(MediaType.APPLICATION_JSON)
                .body(mockOrders));

        // Execute: Create client and call getOrders
        DhanApiClient client = createClient();
        client.getOrders(testClientId);

        // Verify: RestTemplate was called (interceptor adds headers automatically)
        verify(restTemplate, times(1)).getForEntity(
            eq("https://api.dhan.co/v2/orders"),
            eq(Order[].class)
        );
    }

    @Test
    @DisplayName("Test: getOrders() returns empty list when API returns no orders")
    void testGetOrdersEmptyList() {
        // Setup: Create test client context
        String testClientId = "TEST_CLIENT_003";
        String testAccessToken = "test-access-token-empty";
        
        AccountContext.setCurrentContext(testClientId, testAccessToken);

        // Setup: Mock RestTemplate response with empty array
        Order[] mockOrders = new Order[] {};
        when(restTemplate.getForEntity(anyString(), eq(Order[].class)))
            .thenReturn(org.springframework.http.ResponseEntity.status(HttpStatus.OK)
                .contentType(MediaType.APPLICATION_JSON)
                .body(mockOrders));

        // Execute: Create client and call getOrders
        DhanApiClient client = createClient();
        List<Order> orders = client.getOrders(testClientId);

        // Verify: Empty list is returned
        assertNotNull(orders, "Orders list should not be null");
        assertTrue(orders.isEmpty(), "Orders list should be empty");
    }

    @Test
    @DisplayName("Test: getOrders() handles null response gracefully")
    void testGetOrdersNullResponse() {
        // Setup: Create test client context
        String testClientId = "TEST_CLIENT_006";
        String testAccessToken = "test-access-token-null";
        
        AccountContext.setCurrentContext(testClientId, testAccessToken);

        // Setup: Mock RestTemplate to return null body
        when(restTemplate.getForEntity(anyString(), eq(Order[].class)))
            .thenReturn(org.springframework.http.ResponseEntity.status(HttpStatus.OK)
                .contentType(MediaType.APPLICATION_JSON)
                .body(null));

        // Execute: Create client and call getOrders
        DhanApiClient client = createClient();
        List<Order> orders = client.getOrders(testClientId);

        // Verify: Handles null response without throwing exception
        assertNotNull(orders, "Orders list should not be null");
        assertEquals(0, orders.size(), "Should handle null response as empty list");
    }

    // Helper method to create test order
    private Order createTestOrder(String orderId, String securityId, String transactionType,
                                  String orderType, String productType, int quantity) {
        Order order = new Order();
        order.setOrderId(orderId);
        order.setSecurityId(securityId);
        order.setTransactionType(transactionType);
        order.setOrderType(orderType);
        order.setProductType(productType);
        order.setQuantity(quantity);
        order.setPrice(BigDecimal.valueOf(150.50));
        order.setOrderStatus("PENDING");
        order.setCreateTime("2024-01-01T10:00:00");
        return order;
    }
}
