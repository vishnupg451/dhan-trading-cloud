package vpg.cloudtrading.dhan.client;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.Mock;
import static org.mockito.Mockito.when;
import org.mockito.MockitoAnnotations;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestTemplate;

import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import vpg.cloudtrading.dhan.context.AccountContext;
import vpg.cloudtrading.dhan.model.FundLimit;
import vpg.cloudtrading.dhan.model.Holding;
import vpg.cloudtrading.dhan.model.IpFlag;
import vpg.cloudtrading.dhan.model.IpRegistrationResponse;
import vpg.cloudtrading.dhan.model.OrderRequest;
import vpg.cloudtrading.dhan.model.OrderResponse;
import vpg.cloudtrading.dhan.model.OrderType;
import vpg.cloudtrading.dhan.model.Position;
import vpg.cloudtrading.dhan.model.ProductType;
import vpg.cloudtrading.dhan.model.TokenRenewalResponse;
import vpg.cloudtrading.dhan.model.TransactionType;
import vpg.cloudtrading.dhan.model.UserProfile;

/**
 * Test class for DhanApiClient error handling scenarios.
 * 
 * With programmatic retry, errors are caught and fallback values returned:
 * - HttpClientErrorException (4xx) → immediate fallback, no retry
 * - HttpServerErrorException (5xx) → retry then fallback
 * - ResourceAccessException (network) → retry then fallback
 */
@DisplayName("Dhan API Error Handling Tests")
class DhanApiClientErrorHandlingTest {

    private AutoCloseable closeable;

    @Mock
    private RestTemplate restTemplate;

    private DhanApiClient dhanApiClient;

    @BeforeEach
    void setUp() {
        closeable = MockitoAnnotations.openMocks(this);
        RateLimiter noOpLimiter = RateLimiterRegistry.of(RateLimiterConfig.custom()
            .limitForPeriod(Integer.MAX_VALUE).build()).rateLimiter("test");
        dhanApiClient = new DhanApiClientImpl(restTemplate, "https://api.dhan.co/v2", 1, noOpLimiter, noOpLimiter);
    }

    @AfterEach
    void tearDown() throws Exception {
        closeable.close();
        AccountContext.clearContext();
    }

    // ========== Invalid Token Tests (4xx → fallback, no retry) ==========

    @Test
    @DisplayName("Test: 401 Unauthorized returns fallback profile")
    void testInvalidToken401() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "invalid-token");
        when(restTemplate.getForEntity(anyString(), eq(UserProfile.class)))
            .thenThrow(new org.springframework.web.client.HttpClientErrorException(HttpStatus.UNAUTHORIZED));

        UserProfile result = dhanApiClient.getUserProfile("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback UserProfile");
    }

    @Test
    @DisplayName("Test: 403 Forbidden returns fallback profile")
    void testInvalidToken403() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "forbidden-token");
        when(restTemplate.getForEntity(anyString(), eq(UserProfile.class)))
            .thenThrow(new org.springframework.web.client.HttpClientErrorException(HttpStatus.FORBIDDEN));

        UserProfile result = dhanApiClient.getUserProfile("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback UserProfile");
    }

    // ========== Rate Limit Tests (429 → fallback, no retry) ==========

    @Test
    @DisplayName("Test: 429 Rate Limit returns fallback (no retry for 4xx)")
    void testRateLimit429() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "valid-token");
        when(restTemplate.getForEntity(anyString(), eq(UserProfile.class)))
            .thenThrow(new org.springframework.web.client.HttpClientErrorException(HttpStatus.TOO_MANY_REQUESTS));

        UserProfile result = dhanApiClient.getUserProfile("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback UserProfile on 429");
    }

    @Test
    @DisplayName("Test: 429 is not retried (HttpClientErrorException skips retry)")
    void testRateLimitNoRetry() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "valid-token");
        when(restTemplate.getForEntity(anyString(), eq(UserProfile.class)))
            .thenThrow(new org.springframework.web.client.HttpClientErrorException(HttpStatus.TOO_MANY_REQUESTS));

        UserProfile result = dhanApiClient.getUserProfile("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback without retrying");
        // Verify only called once (no retry for 4xx)
        org.mockito.Mockito.verify(restTemplate, org.mockito.Mockito.times(1))
            .getForEntity(anyString(), eq(UserProfile.class));
    }

    // ========== Circuit Breaker / Repeated Failure Tests ==========

    @Test
    @DisplayName("Test: Multiple server errors return fallback each time")
    void testRepeatedServerErrors() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "valid-token");
        when(restTemplate.getForEntity(anyString(), eq(UserProfile.class)))
            .thenThrow(new org.springframework.web.client.HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR));

        for (int i = 0; i < 5; i++) {
            UserProfile result = dhanApiClient.getUserProfile("TEST_CLIENT_001");
            assertNotNull(result, "Should return fallback on each failure");
        }
    }

    @Test
    @DisplayName("Test: Server error returns fallback UserProfile")
    void testFallbackOnServerError() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "valid-token");
        when(restTemplate.getForEntity(anyString(), eq(UserProfile.class)))
            .thenThrow(new org.springframework.web.client.HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR));

        UserProfile result = dhanApiClient.getUserProfile("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback UserProfile");
    }

    // ========== Network Error Tests (retried then fallback) ==========

    @Test
    @DisplayName("Test: Network timeout returns fallback profile")
    void testNetworkTimeout() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "valid-token");
        when(restTemplate.getForEntity(anyString(), eq(UserProfile.class)))
            .thenThrow(new org.springframework.web.client.ResourceAccessException("Connection timeout"));

        UserProfile result = dhanApiClient.getUserProfile("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback UserProfile on timeout");
    }

    @Test
    @DisplayName("Test: Connection refused returns fallback profile")
    void testConnectionRefused() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "valid-token");
        when(restTemplate.getForEntity(anyString(), eq(UserProfile.class)))
            .thenThrow(new org.springframework.web.client.ResourceAccessException("Connection refused"));

        UserProfile result = dhanApiClient.getUserProfile("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback UserProfile on connection refused");
    }

    // ========== Server Error Tests ==========

    @Test
    @DisplayName("Test: 500 Internal Server Error returns fallback")
    void testInternalServerError500() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "valid-token");
        when(restTemplate.getForEntity(anyString(), eq(UserProfile.class)))
            .thenThrow(new org.springframework.web.client.HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR));

        UserProfile result = dhanApiClient.getUserProfile("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback UserProfile on 500");
    }

    @Test
    @DisplayName("Test: 503 Service Unavailable returns fallback")
    void testServiceUnavailable503() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "valid-token");
        when(restTemplate.getForEntity(anyString(), eq(UserProfile.class)))
            .thenThrow(new org.springframework.web.client.HttpServerErrorException(HttpStatus.SERVICE_UNAVAILABLE));

        UserProfile result = dhanApiClient.getUserProfile("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback UserProfile on 503");
    }

    // ========== Order Operations Error Tests ==========

    @Test
    @DisplayName("Test: Order placement with invalid token returns FAILED status")
    void testPlaceOrderInvalidToken() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "invalid-token");
        OrderRequest request = new OrderRequest();
        request.setSecurityId("1333");
        request.setExchangeSegment("NSE_EQ");
        request.setTransactionType(TransactionType.BUY);
        request.setOrderType(OrderType.MARKET);
        request.setProductType(ProductType.INTRADAY);
        request.setQuantity(1);
        request.setPrice(new java.math.BigDecimal("100.00"));

        when(restTemplate.postForEntity(anyString(), any(), eq(OrderResponse.class)))
            .thenThrow(new org.springframework.web.client.HttpClientErrorException(HttpStatus.UNAUTHORIZED));

        OrderResponse result = dhanApiClient.placeOrder("TEST_CLIENT_001", request);
        assertNotNull(result, "Should return fallback OrderResponse");
        assertEquals("FAILED", result.getOrderStatus(), "Fallback should have FAILED status");
    }

    @Test
    @DisplayName("Test: Order cancellation with rate limit returns FAILED status")
    void testCancelOrderRateLimit() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "valid-token");
        when(restTemplate.exchange(anyString(), eq(org.springframework.http.HttpMethod.DELETE), 
                any(HttpEntity.class), eq(OrderResponse.class)))
            .thenThrow(new org.springframework.web.client.HttpClientErrorException(HttpStatus.TOO_MANY_REQUESTS));

        OrderResponse result = dhanApiClient.cancelOrder("TEST_CLIENT_001", "ORDER_123");
        assertNotNull(result, "Should return fallback OrderResponse");
        assertEquals("FAILED", result.getOrderStatus(), "Fallback should have FAILED status");
    }

    // ========== Position Operations Error Tests ==========

    @Test
    @DisplayName("Test: Get positions with server error returns empty list")
    void testGetPositionsServerError() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "valid-token");
        when(restTemplate.getForEntity(anyString(), eq(Position[].class)))
            .thenThrow(new org.springframework.web.client.HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR));

        List<Position> result = dhanApiClient.getPositions("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback empty list");
        assertTrue(result.isEmpty(), "Fallback should be empty list");
    }

    // ========== Holdings Operations Error Tests ==========

    @Test
    @DisplayName("Test: Get holdings with connection error returns empty list")
    void testGetHoldingsConnectionError() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "valid-token");
        when(restTemplate.getForEntity(anyString(), eq(Holding[].class)))
            .thenThrow(new org.springframework.web.client.ResourceAccessException("Connection failed"));

        List<Holding> result = dhanApiClient.getHoldings("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback empty list");
        assertTrue(result.isEmpty(), "Fallback should be empty list");
    }

    // ========== Fund Operations Error Tests ==========

    @Test
    @DisplayName("Test: Get fund limits with invalid token returns empty FundLimit")
    void testGetFundLimitsInvalidToken() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "invalid-token");
        when(restTemplate.getForEntity(anyString(), eq(FundLimit.class)))
            .thenThrow(new org.springframework.web.client.HttpClientErrorException(HttpStatus.UNAUTHORIZED));

        FundLimit result = dhanApiClient.getFundLimits("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback FundLimit");
    }

    // ========== Profile Operations Error Tests ==========

    @Test
    @DisplayName("Test: Get profile with 401 returns fallback")
    void testGetProfile401() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "invalid-token");
        when(restTemplate.getForEntity(anyString(), eq(UserProfile.class)))
            .thenThrow(new org.springframework.web.client.HttpClientErrorException(HttpStatus.UNAUTHORIZED));

        UserProfile result = dhanApiClient.getUserProfile("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback UserProfile");
    }

    // ========== Static IP Operations Error Tests ==========

    @Test
    @DisplayName("Test: Set static IP with rate limit returns fallback")
    void testSetStaticIpRateLimit() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "valid-token");
        when(restTemplate.postForEntity(anyString(), any(Map.class), eq(IpRegistrationResponse.class)))
            .thenThrow(new org.springframework.web.client.HttpClientErrorException(HttpStatus.TOO_MANY_REQUESTS));

        IpRegistrationResponse result = dhanApiClient.setStaticIp("TEST_CLIENT_001", "2001:db8::1", IpFlag.PRIMARY);
        assertNotNull(result, "Should return fallback IpRegistrationResponse");
    }

    // ========== Token Operations Error Tests ==========

    @Test
    @DisplayName("Test: Renew token with invalid token returns fallback")
    void testRenewTokenInvalidToken() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "expired-token");
        when(restTemplate.postForEntity(anyString(), any(Map.class), eq(TokenRenewalResponse.class)))
            .thenThrow(new org.springframework.web.client.HttpClientErrorException(HttpStatus.UNAUTHORIZED));

        TokenRenewalResponse result = dhanApiClient.renewToken("TEST_CLIENT_001", "expired-token");
        assertNotNull(result, "Should return fallback TokenRenewalResponse");
    }
}
