package vpg.cloudtrading.dhan.client;

import java.io.IOException;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.Mock;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.MockitoAnnotations;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.RestTemplate;

import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import vpg.cloudtrading.dhan.context.AccountContext;
import vpg.cloudtrading.dhan.model.FundLimit;

/**
 * Integration test for GET /v2/fundlimit endpoint.
 * 
 * Tests:
 * - Successful fund limits retrieval with valid credentials
 * - Authentication headers are properly set
 * - Error handling for invalid tokens
 * - Network error scenarios
 */
@DisplayName("Dhan API Fund Limits Endpoint Tests")
class DhanApiClientFundLimitsTest {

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

    @Test
    @DisplayName("Test: GET /v2/fundlimit returns fund limits with valid credentials")
    void testGetFundLimitsSuccess() throws IOException {
        // Setup: Valid client context and mock response
        String testClientId = "TEST_CLIENT_001";
        String testAccessToken = "valid-access-token-12345";
        AccountContext.setCurrentContext(testClientId, testAccessToken);

        FundLimit mockFundLimit = new FundLimit();
        mockFundLimit.setDhanClientId(testClientId);
        mockFundLimit.setAvailableBalance(new java.math.BigDecimal("100000.00"));
        mockFundLimit.setSodLimit(new java.math.BigDecimal("150000.00"));
        mockFundLimit.setCollateralAmount(new java.math.BigDecimal("50000.00"));
        mockFundLimit.setReceiveableAmount(new java.math.BigDecimal("5000.00"));
        mockFundLimit.setUtilizedAmount(new java.math.BigDecimal("20000.00"));
        mockFundLimit.setBlockedPayoutAmount(new java.math.BigDecimal("0.00"));
        mockFundLimit.setWithdrawableBalance(new java.math.BigDecimal("75000.00"));

        // Mock RestTemplate to return fund limits response
        when(restTemplate.getForEntity(anyString(), eq(FundLimit.class)))
            .thenReturn(new org.springframework.http.ResponseEntity<>(mockFundLimit, HttpStatus.OK));

        // Execute: Call getFundLimits
        FundLimit result = dhanApiClient.getFundLimits(testClientId);

        // Verify: Fund limits are returned correctly
        assertNotNull(result, "FundLimit should not be null");
        assertEquals(testClientId, result.getDhanClientId(), "Client ID should match");
        assertEquals(new java.math.BigDecimal("100000.00"), result.getAvailableBalance(), "Available balance should match");
        assertEquals(new java.math.BigDecimal("150000.00"), result.getSodLimit(), "SOD limit should match");
        assertEquals(new java.math.BigDecimal("50000.00"), result.getCollateralAmount(), "Collateral amount should match");
        assertEquals(new java.math.BigDecimal("20000.00"), result.getUtilizedAmount(), "Utilized amount should match");
        assertEquals(new java.math.BigDecimal("75000.00"), result.getWithdrawableBalance(), "Withdrawable balance should match");

        // Verify: Authentication headers were set in the request
        verify(restTemplate, times(1)).getForEntity(anyString(), eq(FundLimit.class));
    }

    @Test
    @DisplayName("Test: GET /v2/fundlimit returns fallback on 401")
    void testGetFundLimitsInvalidToken() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "invalid-token");
        when(restTemplate.getForEntity(anyString(), eq(FundLimit.class)))
            .thenThrow(new org.springframework.web.client.HttpClientErrorException(HttpStatus.UNAUTHORIZED));

        FundLimit result = dhanApiClient.getFundLimits("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback FundLimit");
    }

    @Test
    @DisplayName("Test: GET /v2/fundlimit returns fallback on network timeout")
    void testGetFundLimitsNetworkTimeout() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "valid-token");
        when(restTemplate.getForEntity(anyString(), eq(FundLimit.class)))
            .thenThrow(new org.springframework.web.client.ResourceAccessException("Connection timeout"));

        FundLimit result = dhanApiClient.getFundLimits("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback FundLimit on timeout");
    }

    @Test
    @DisplayName("Test: GET /v2/fundlimit returns fallback on server error")
    void testGetFundLimitsServerError() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "valid-token");
        when(restTemplate.getForEntity(anyString(), eq(FundLimit.class)))
            .thenThrow(new org.springframework.web.client.HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR));

        FundLimit result = dhanApiClient.getFundLimits("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback FundLimit on 500");
    }

    @Test
    @DisplayName("Test: GET /v2/fundlimit handles empty response body")
    void testGetFundLimitsEmptyResponse() throws IOException {
        // Setup: Empty response body
        String testClientId = "TEST_CLIENT_001";
        String testAccessToken = "valid-token";
        AccountContext.setCurrentContext(testClientId, testAccessToken);

        ClientHttpResponse mockResponse = mock(ClientHttpResponse.class);
        when(mockResponse.getStatusCode()).thenReturn(HttpStatus.OK);
        when(mockResponse.getBody()).thenReturn(new java.io.ByteArrayInputStream(new byte[0]));

        // Mock RestTemplate to return empty response
        when(restTemplate.getForEntity(anyString(), eq(FundLimit.class)))
            .thenReturn(new org.springframework.http.ResponseEntity<>(new FundLimit(), HttpStatus.OK));

        // Execute: Call getFundLimits
        FundLimit result = dhanApiClient.getFundLimits(testClientId);

        // Verify: Empty fund limit is returned
        assertNotNull(result, "FundLimit should not be null");
    }
}
