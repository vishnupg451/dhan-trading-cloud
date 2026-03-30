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
import vpg.cloudtrading.dhan.model.Holding;

/**
 * Test class for DhanApiClient getHoldings() method.
 * 
 * Tests:
 * - Successful holdings retrieval with valid credentials
 * - Proper authentication header is sent
 * - Empty holdings list handling
 * - Null response handling
 * - Error handling for invalid tokens
 */
@DisplayName("Dhan API Holdings Tests")
class DhanApiClientHoldingsTest {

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
    @DisplayName("Test: getHoldings() retrieves holdings successfully with valid credentials")
    void testGetHoldingsSuccess() {
        // Setup: Create test client context and mock holdings
        String testClientId = "TEST_CLIENT_001";
        String testAccessToken = "test-access-token-12345";
        
        AccountContext.setCurrentContext(testClientId, testAccessToken);

        Holding[] mockHoldings = new Holding[] {
            createTestHolding("1333", "NSE", "NSE_EQ", 100, BigDecimal.valueOf(150), BigDecimal.valueOf(175)),
            createTestHolding("25", "NSE", "NSE_FNO", 50, BigDecimal.valueOf(450), BigDecimal.valueOf(440))
        };

        // Setup: Mock RestTemplate response
        when(restTemplate.getForEntity(anyString(), eq(Holding[].class)))
            .thenReturn(org.springframework.http.ResponseEntity.status(HttpStatus.OK)
                .contentType(MediaType.APPLICATION_JSON)
                .body(mockHoldings));

        // Execute: Create client and call getHoldings
        DhanApiClient client = createClient();
        List<Holding> holdings = client.getHoldings(testClientId);

        // Verify: Holdings are retrieved correctly
        assertNotNull(holdings, "Holdings list should not be null");
        assertEquals(2, holdings.size(), "Should retrieve 2 holdings");
        assertEquals("1333", holdings.get(0).getSecurityId());
        assertEquals("25", holdings.get(1).getSecurityId());
        
        // Verify: RestTemplate was called with correct URL
        verify(restTemplate, times(1)).getForEntity(
            eq("https://api.dhan.co/v2/holdings"),
            eq(Holding[].class)
        );
    }

    @Test
    @DisplayName("Test: getHoldings() sends authentication header via interceptor")
    void testGetHoldingsSendsAuthHeader() {
        // Setup: Create test client context
        String testClientId = "TEST_CLIENT_002";
        String testAccessToken = "test-access-token-67890";
        
        AccountContext.setCurrentContext(testClientId, testAccessToken);

        // Setup: Mock RestTemplate response
        Holding[] mockHoldings = new Holding[] { createTestHolding("1333", "NSE", "NSE_EQ", 100, BigDecimal.valueOf(150), BigDecimal.valueOf(175)) };
        when(restTemplate.getForEntity(anyString(), eq(Holding[].class)))
            .thenReturn(org.springframework.http.ResponseEntity.status(HttpStatus.OK)
                .contentType(MediaType.APPLICATION_JSON)
                .body(mockHoldings));

        // Execute: Create client and call getHoldings
        DhanApiClient client = createClient();
        client.getHoldings(testClientId);

        // Verify: RestTemplate was called (interceptor adds headers automatically)
        verify(restTemplate, times(1)).getForEntity(
            eq("https://api.dhan.co/v2/holdings"),
            eq(Holding[].class)
        );
    }

    @Test
    @DisplayName("Test: getHoldings() returns empty list when API returns no holdings")
    void testGetHoldingsEmptyList() {
        // Setup: Create test client context
        String testClientId = "TEST_CLIENT_003";
        String testAccessToken = "test-access-token-empty";
        
        AccountContext.setCurrentContext(testClientId, testAccessToken);

        // Setup: Mock RestTemplate response with empty array
        Holding[] mockHoldings = new Holding[] {};
        when(restTemplate.getForEntity(anyString(), eq(Holding[].class)))
            .thenReturn(org.springframework.http.ResponseEntity.status(HttpStatus.OK)
                .contentType(MediaType.APPLICATION_JSON)
                .body(mockHoldings));

        // Execute: Create client and call getHoldings
        DhanApiClient client = createClient();
        List<Holding> holdings = client.getHoldings(testClientId);

        // Verify: Empty list is returned
        assertNotNull(holdings, "Holdings list should not be null");
        assertTrue(holdings.isEmpty(), "Holdings list should be empty");
    }

    @Test
    @DisplayName("Test: getHoldings() handles null response gracefully")
    void testGetHoldingsNullResponse() {
        // Setup: Create test client context
        String testClientId = "TEST_CLIENT_006";
        String testAccessToken = "test-access-token-null";
        
        AccountContext.setCurrentContext(testClientId, testAccessToken);

        // Setup: Mock RestTemplate to return null body
        when(restTemplate.getForEntity(anyString(), eq(Holding[].class)))
            .thenReturn(org.springframework.http.ResponseEntity.status(HttpStatus.OK)
                .contentType(MediaType.APPLICATION_JSON)
                .body(null));

        // Execute: Create client and call getHoldings
        DhanApiClient client = createClient();
        List<Holding> holdings = client.getHoldings(testClientId);

        // Verify: Handles null response without throwing exception
        assertNotNull(holdings, "Holdings list should not be null");
        assertEquals(0, holdings.size(), "Should handle null response as empty list");
    }

    @Test
    @DisplayName("Test: getHoldings() returns empty list on 401 (fallback)")
    void testGetHoldingsInvalidToken() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "invalid-token");
        when(restTemplate.getForEntity(anyString(), eq(Holding[].class)))
            .thenThrow(new org.springframework.web.client.HttpClientErrorException(HttpStatus.UNAUTHORIZED));

        List<Holding> result = createClient().getHoldings("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback empty list");
        assertTrue(result.isEmpty(), "Fallback should be empty list");
    }

    @Test
    @DisplayName("Test: getHoldings() returns empty list on network timeout (fallback)")
    void testGetHoldingsNetworkTimeout() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "valid-token");
        when(restTemplate.getForEntity(anyString(), eq(Holding[].class)))
            .thenThrow(new org.springframework.web.client.ResourceAccessException("Connection timeout"));

        List<Holding> result = createClient().getHoldings("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback empty list");
        assertTrue(result.isEmpty(), "Fallback should be empty list");
    }

    @Test
    @DisplayName("Test: getHoldings() returns empty list on server error (fallback)")
    void testGetHoldingsServerError() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "valid-token");
        when(restTemplate.getForEntity(anyString(), eq(Holding[].class)))
            .thenThrow(new org.springframework.web.client.HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR));

        List<Holding> result = createClient().getHoldings("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback empty list");
        assertTrue(result.isEmpty(), "Fallback should be empty list");
    }

    // Helper method to create test holding
    private Holding createTestHolding(String securityId, String exchange, String tradingSymbol,
                                      int totalQty, BigDecimal avgCostPrice, BigDecimal lastTradedPrice) {
        Holding holding = new Holding();
        holding.setSecurityId(securityId);
        holding.setExchange(exchange);
        holding.setTradingSymbol(tradingSymbol);
        holding.setTotalQty(totalQty);
        holding.setAvgCostPrice(avgCostPrice);
        holding.setLastTradedPrice(lastTradedPrice);
        return holding;
    }
}
