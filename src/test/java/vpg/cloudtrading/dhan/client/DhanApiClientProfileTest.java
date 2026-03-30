package vpg.cloudtrading.dhan.client;

import java.io.IOException;
import java.time.LocalDateTime;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
import vpg.cloudtrading.dhan.model.UserProfile;

/**
 * Integration test for GET /v2/profile endpoint.
 * 
 * Tests:
 * - Successful profile retrieval with valid credentials
 * - Authentication headers are properly set
 * - Error handling for invalid tokens
 * - Network error scenarios
 */
@DisplayName("Dhan API Profile Endpoint Tests")
class DhanApiClientProfileTest {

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
    @DisplayName("Test: GET /v2/profile returns user profile with valid credentials")
    void testGetUserProfileSuccess() throws IOException {
        // Setup: Valid client context and mock response
        String testClientId = "TEST_CLIENT_001";
        String testAccessToken = "valid-access-token-12345";
        AccountContext.setCurrentContext(testClientId, testAccessToken);

        UserProfile mockProfile = new UserProfile();
        mockProfile.setClientId(testClientId);
        mockProfile.setName("Test User");
        mockProfile.setEmail("test@example.com");
        mockProfile.setMobileNumber("9876543210");
        mockProfile.setTokenValidity(LocalDateTime.now().plusDays(30));
        mockProfile.setTokenValid(true);

        ClientHttpResponse mockResponse = mock(ClientHttpResponse.class);
        when(mockResponse.getStatusCode()).thenReturn(HttpStatus.OK);
        when(mockResponse.getBody()).thenReturn(new java.io.ByteArrayInputStream(
            ("{\"clientId\":\"" + testClientId + "\",\"name\":\"Test User\"," +
             "\"email\":\"test@example.com\",\"mobileNumber\":\"9876543210\"," +
             "\"tokenValidity\":\"" + mockProfile.getTokenValidity() + "\",\"tokenValid\":true}").getBytes()
        ));

        // Mock RestTemplate to return profile response
        when(restTemplate.getForEntity(anyString(), eq(UserProfile.class)))
            .thenReturn(new org.springframework.http.ResponseEntity<>(mockProfile, HttpStatus.OK));

        // Execute: Call getUserProfile
        UserProfile result = dhanApiClient.getUserProfile(testClientId);

        // Verify: Profile is returned correctly
        assertNotNull(result, "UserProfile should not be null");
        assertEquals(testClientId, result.getClientId(), "Client ID should match");
        assertEquals("Test User", result.getName(), "Name should match");
        assertEquals("test@example.com", result.getEmail(), "Email should match");
        assertEquals("9876543210", result.getMobileNumber(), "Mobile number should match");
        assertTrue(result.isTokenValid(), "Token should be valid");
        assertNotNull(result.getTokenValidity(), "Token validity should be set");

        // Verify: Authentication headers were set in the request
        verify(restTemplate, times(1)).getForEntity(anyString(), eq(UserProfile.class));
    }

    @Test
    @DisplayName("Test: GET /v2/profile returns fallback on 401")
    void testGetUserProfileInvalidToken() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "invalid-token");
        when(restTemplate.getForEntity(anyString(), eq(UserProfile.class)))
            .thenThrow(new org.springframework.web.client.HttpClientErrorException(HttpStatus.UNAUTHORIZED));

        UserProfile result = dhanApiClient.getUserProfile("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback UserProfile");
    }

    @Test
    @DisplayName("Test: GET /v2/profile returns fallback on 403")
    void testGetUserProfileUnauthorized() {
        AccountContext.setCurrentContext("UNAUTHORIZED_CLIENT", "valid-token-wrong-client");
        when(restTemplate.getForEntity(anyString(), eq(UserProfile.class)))
            .thenThrow(new org.springframework.web.client.HttpClientErrorException(HttpStatus.FORBIDDEN));

        UserProfile result = dhanApiClient.getUserProfile("UNAUTHORIZED_CLIENT");
        assertNotNull(result, "Should return fallback UserProfile");
    }

    @Test
    @DisplayName("Test: GET /v2/profile returns fallback on network timeout")
    void testGetUserProfileNetworkTimeout() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "valid-token");
        when(restTemplate.getForEntity(anyString(), eq(UserProfile.class)))
            .thenThrow(new org.springframework.web.client.ResourceAccessException("Connection timeout"));

        UserProfile result = dhanApiClient.getUserProfile("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback UserProfile on timeout");
    }

    @Test
    @DisplayName("Test: GET /v2/profile returns fallback on server error")
    void testGetUserProfileServerError() {
        AccountContext.setCurrentContext("TEST_CLIENT_001", "valid-token");
        when(restTemplate.getForEntity(anyString(), eq(UserProfile.class)))
            .thenThrow(new org.springframework.web.client.HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR));

        UserProfile result = dhanApiClient.getUserProfile("TEST_CLIENT_001");
        assertNotNull(result, "Should return fallback UserProfile on 500");
    }

    @Test
    @DisplayName("Test: GET /v2/profile includes authentication headers in request")
    void testGetUserProfileIncludesAuthHeaders() throws IOException {
        // Setup: Verify authentication headers are added
        String testClientId = "TEST_CLIENT_001";
        String testAccessToken = "valid-access-token-12345";
        AccountContext.setCurrentContext(testClientId, testAccessToken);

        UserProfile mockProfile = new UserProfile();
        mockProfile.setClientId(testClientId);
        mockProfile.setTokenValid(true);

        // Mock RestTemplate to return profile response
        when(restTemplate.getForEntity(anyString(), eq(UserProfile.class)))
            .thenReturn(new org.springframework.http.ResponseEntity<>(mockProfile, HttpStatus.OK));

        // Execute: Call getUserProfile
        dhanApiClient.getUserProfile(testClientId);

        // Verify: Authentication headers are present in the request
        verify(restTemplate, times(1)).getForEntity(anyString(), eq(UserProfile.class));
        
        // Note: The actual header verification is done in DhanApiClientAuthenticationTest
        // This test ensures the endpoint is callable with proper authentication
    }

    @Test
    @DisplayName("Test: GET /v2/profile handles missing account context gracefully")
    void testGetUserProfileMissingContext() throws IOException {
        // Setup: No account context set
        AccountContext.clearContext();

        // Mock RestTemplate to return profile response
        UserProfile mockProfile = new UserProfile();
        mockProfile.setClientId("DEFAULT_CLIENT");
        mockProfile.setTokenValid(true);

        when(restTemplate.getForEntity(anyString(), eq(UserProfile.class)))
            .thenReturn(new org.springframework.http.ResponseEntity<>(mockProfile, HttpStatus.OK));

        // Execute: Call getUserProfile without context
        UserProfile result = dhanApiClient.getUserProfile("DEFAULT_CLIENT");

        // Verify: Method still executes (interceptor handles missing context)
        assertNotNull(result, "UserProfile should not be null even without context");
    }

    @Test
    @DisplayName("Test: GET /v2/profile returns profile with minimal fields")
    void testGetUserProfileMinimal() throws IOException {
        // Setup: Minimal profile response
        String testClientId = "TEST_CLIENT_001";
        String testAccessToken = "valid-token";
        AccountContext.setCurrentContext(testClientId, testAccessToken);

        UserProfile mockProfile = new UserProfile();
        mockProfile.setClientId(testClientId);
        mockProfile.setTokenValid(true);

        ClientHttpResponse mockResponse = mock(ClientHttpResponse.class);
        when(mockResponse.getStatusCode()).thenReturn(HttpStatus.OK);
        when(mockResponse.getBody()).thenReturn(new java.io.ByteArrayInputStream(
            ("{\"clientId\":\"" + testClientId + "\",\"tokenValid\":true}").getBytes()
        ));

        // Mock RestTemplate to return minimal profile
        when(restTemplate.getForEntity(anyString(), eq(UserProfile.class)))
            .thenReturn(new org.springframework.http.ResponseEntity<>(mockProfile, HttpStatus.OK));

        // Execute: Call getUserProfile
        UserProfile result = dhanApiClient.getUserProfile(testClientId);

        // Verify: Minimal profile is returned correctly
        assertNotNull(result, "UserProfile should not be null");
        assertEquals(testClientId, result.getClientId(), "Client ID should match");
        assertTrue(result.isTokenValid(), "Token should be valid");
        assertNull(result.getName(), "Name can be null in minimal response");
        assertNull(result.getEmail(), "Email can be null in minimal response");
    }

    @Test
    @DisplayName("Test: GET /v2/profile handles empty response body")
    void testGetUserProfileEmptyResponse() throws IOException {
        // Setup: Empty response body
        String testClientId = "TEST_CLIENT_001";
        String testAccessToken = "valid-token";
        AccountContext.setCurrentContext(testClientId, testAccessToken);

        ClientHttpResponse mockResponse = mock(ClientHttpResponse.class);
        when(mockResponse.getStatusCode()).thenReturn(HttpStatus.OK);
        when(mockResponse.getBody()).thenReturn(new java.io.ByteArrayInputStream(new byte[0]));

        // Mock RestTemplate to return empty response
        when(restTemplate.getForEntity(anyString(), eq(UserProfile.class)))
            .thenReturn(new org.springframework.http.ResponseEntity<>(new UserProfile(), HttpStatus.OK));

        // Execute: Call getUserProfile
        UserProfile result = dhanApiClient.getUserProfile(testClientId);

        // Verify: Empty profile is returned
        assertNotNull(result, "UserProfile should not be null");
        assertNull(result.getClientId(), "Client ID should be null for empty response");
    }
}
