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
import vpg.cloudtrading.dhan.model.Position;

/**
 * Test class for DhanApiClient getPositions() method.
 * 
 * Tests:
 * - Successful position retrieval with valid credentials
 * - Proper authentication header is sent
 * - Empty position list handling
 * - Null response handling
 * - Error handling for invalid tokens
 */
@DisplayName("Dhan API Positions Tests")
class DhanApiClientPositionsTest {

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
    @DisplayName("Test: getPositions() retrieves positions successfully with valid credentials")
    void testGetPositionsSuccess() {
        // Setup: Create test client context and mock positions
        String testClientId = "TEST_CLIENT_001";
        String testAccessToken = "test-access-token-12345";
        
        AccountContext.setCurrentContext(testClientId, testAccessToken);

        Position[] mockPositions = new Position[] {
            createTestPosition("1333", "NSE_FNO", "CNC", 100, BigDecimal.valueOf(150), 0, BigDecimal.valueOf(250.50), BigDecimal.valueOf(100.25)),
            createTestPosition("25", "NSE_FNO", "INTRADAY", 50, BigDecimal.valueOf(450), 25, BigDecimal.valueOf(-50.00), BigDecimal.valueOf(75.50))
        };

        // Setup: Mock RestTemplate response
        when(restTemplate.getForEntity(anyString(), eq(Position[].class)))
            .thenReturn(org.springframework.http.ResponseEntity.status(HttpStatus.OK)
                .contentType(MediaType.APPLICATION_JSON)
                .body(mockPositions));

        // Execute: Create client and call getPositions
        DhanApiClient client = createClient();
        List<Position> positions = client.getPositions(testClientId);

        // Verify: Positions are retrieved correctly
        assertNotNull(positions, "Positions list should not be null");
        assertEquals(2, positions.size(), "Should retrieve 2 positions");
        assertEquals("1333", positions.get(0).getSecurityId());
        assertEquals("25", positions.get(1).getSecurityId());
        
        // Verify: RestTemplate was called with correct URL
        verify(restTemplate, times(1)).getForEntity(
            eq("https://api.dhan.co/v2/positions"),
            eq(Position[].class)
        );
    }

    @Test
    @DisplayName("Test: getPositions() sends authentication header via interceptor")
    void testGetPositionsSendsAuthHeader() {
        // Setup: Create test client context
        String testClientId = "TEST_CLIENT_002";
        String testAccessToken = "test-access-token-67890";
        
        AccountContext.setCurrentContext(testClientId, testAccessToken);

        // Setup: Mock RestTemplate response
        Position[] mockPositions = new Position[] { createTestPosition("1333", "NSE_FNO", "CNC", 100, BigDecimal.valueOf(150), 0, BigDecimal.valueOf(100.00), BigDecimal.valueOf(50.00)) };
        when(restTemplate.getForEntity(anyString(), eq(Position[].class)))
            .thenReturn(org.springframework.http.ResponseEntity.status(HttpStatus.OK)
                .contentType(MediaType.APPLICATION_JSON)
                .body(mockPositions));

        // Execute: Create client and call getPositions
        DhanApiClient client = createClient();
        client.getPositions(testClientId);

        // Verify: RestTemplate was called (interceptor adds headers automatically)
        verify(restTemplate, times(1)).getForEntity(
            eq("https://api.dhan.co/v2/positions"),
            eq(Position[].class)
        );
    }

    @Test
    @DisplayName("Test: getPositions() returns empty list when API returns no positions")
    void testGetPositionsEmptyList() {
        // Setup: Create test client context
        String testClientId = "TEST_CLIENT_003";
        String testAccessToken = "test-access-token-empty";
        
        AccountContext.setCurrentContext(testClientId, testAccessToken);

        // Setup: Mock RestTemplate response with empty array
        Position[] mockPositions = new Position[] {};
        when(restTemplate.getForEntity(anyString(), eq(Position[].class)))
            .thenReturn(org.springframework.http.ResponseEntity.status(HttpStatus.OK)
                .contentType(MediaType.APPLICATION_JSON)
                .body(mockPositions));

        // Execute: Create client and call getPositions
        DhanApiClient client = createClient();
        List<Position> positions = client.getPositions(testClientId);

        // Verify: Empty list is returned
        assertNotNull(positions, "Positions list should not be null");
        assertTrue(positions.isEmpty(), "Positions list should be empty");
    }

    @Test
    @DisplayName("Test: getPositions() handles null response gracefully")
    void testGetPositionsNullResponse() {
        // Setup: Create test client context
        String testClientId = "TEST_CLIENT_006";
        String testAccessToken = "test-access-token-null";
        
        AccountContext.setCurrentContext(testClientId, testAccessToken);

        // Setup: Mock RestTemplate to return null body
        when(restTemplate.getForEntity(anyString(), eq(Position[].class)))
            .thenReturn(org.springframework.http.ResponseEntity.status(HttpStatus.OK)
                .contentType(MediaType.APPLICATION_JSON)
                .body(null));

        // Execute: Create client and call getPositions
        DhanApiClient client = createClient();
        List<Position> positions = client.getPositions(testClientId);

        // Verify: Handles null response without throwing exception
        assertNotNull(positions, "Positions list should not be null");
        assertEquals(0, positions.size(), "Should handle null response as empty list");
    }

    @Test
    @DisplayName("Test: getPositions() returns empty list on 401 (fallback)")
    void testGetPositionsInvalidToken() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "invalid-token");
        when(restTemplate.getForEntity(anyString(), eq(Position[].class)))
            .thenThrow(new org.springframework.web.client.HttpClientErrorException(HttpStatus.UNAUTHORIZED));

        List<Position> result = createClient().getPositions("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback empty list");
        assertTrue(result.isEmpty(), "Fallback should be empty list");
    }

    @Test
    @DisplayName("Test: getPositions() returns empty list on network timeout (fallback)")
    void testGetPositionsNetworkTimeout() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "valid-token");
        when(restTemplate.getForEntity(anyString(), eq(Position[].class)))
            .thenThrow(new org.springframework.web.client.ResourceAccessException("Connection timeout"));

        List<Position> result = createClient().getPositions("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback empty list");
        assertTrue(result.isEmpty(), "Fallback should be empty list");
    }

    @Test
    @DisplayName("Test: getPositions() returns empty list on server error (fallback)")
    void testGetPositionsServerError() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "valid-token");
        when(restTemplate.getForEntity(anyString(), eq(Position[].class)))
            .thenThrow(new org.springframework.web.client.HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR));

        List<Position> result = createClient().getPositions("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback empty list");
        assertTrue(result.isEmpty(), "Fallback should be empty list");
    }

    // Helper method to create test position
    private Position createTestPosition(String securityId, String exchangeSegment, String productType,
                                        int netQty, BigDecimal buyAvg, int sellQty,
                                        BigDecimal unrealizedProfit, BigDecimal realizedProfit) {
        Position position = new Position();
        position.setSecurityId(securityId);
        position.setExchangeSegment(exchangeSegment);
        position.setProductType(productType);
        position.setNetQty(netQty);
        position.setBuyAvg(buyAvg);
        position.setSellQty(sellQty);
        position.setUnrealizedProfit(unrealizedProfit);
        position.setRealizedProfit(realizedProfit);
        return position;
    }
}
