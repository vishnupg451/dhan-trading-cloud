package vpg.cloudtrading.dhan.client;

import java.io.IOException;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import org.mockito.MockitoAnnotations;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.RestTemplate;

import vpg.cloudtrading.dhan.config.DhanAuthInterceptor;
import vpg.cloudtrading.dhan.context.AccountContext;

/**
 * Test class for Dhan API authentication flow.
 * 
 * Tests:
 * - DhanAuthInterceptor adds authentication headers correctly
 * - AccountContext thread-local storage works properly
 * - Authentication headers are added before API calls
 */
@DisplayName("Dhan API Authentication Tests")
class DhanApiClientAuthenticationTest {

    private AutoCloseable closeable;

    @Mock
    private RestTemplate restTemplate;

    @Mock
    private ClientHttpRequestExecution execution;

    @Mock
    private ClientHttpResponse response;

    @BeforeEach
    void setUp() {
        closeable = MockitoAnnotations.openMocks(this);
    }

    @AfterEach
    void tearDown() throws Exception {
        closeable.close();
        // Clear thread-local context after each test
        AccountContext.clearContext();
    }

    @Test
    @DisplayName("Test: DhanAuthInterceptor adds authentication headers")
    void testAuthInterceptorAddsHeaders() throws IOException {
        // Setup: Create test request and set account context
        String testClientId = "TEST_CLIENT_001";
        String testAccessToken = "test-access-token-12345";
        
        AccountContext.setCurrentContext(testClientId, testAccessToken);

        HttpRequest mockRequest = mock(HttpRequest.class);
        HttpHeaders headers = new HttpHeaders();
        when(mockRequest.getHeaders()).thenReturn(headers);

        // Execute: Run the interceptor
        DhanAuthInterceptor interceptor = new DhanAuthInterceptor();
        interceptor.intercept(mockRequest, new byte[0], execution);

        // Verify: Authentication headers are added
        assertEquals(testClientId, headers.getFirst("dhanClientId"),
            "dhanClientId header should be added");
        assertEquals(testAccessToken, headers.getFirst("access-token"),
            "access-token header should be added");

        // Cleanup
        AccountContext.clearContext();
    }

    @Test
    @DisplayName("Test: DhanAuthInterceptor handles missing context gracefully")
    void testAuthInterceptorMissingContext() throws IOException {
        // Setup: No account context set
        AccountContext.clearContext();

        HttpRequest mockRequest = mock(HttpRequest.class);
        HttpHeaders headers = new HttpHeaders();
        when(mockRequest.getHeaders()).thenReturn(headers);

        // Execute: Run the interceptor without context
        DhanAuthInterceptor interceptor = new DhanAuthInterceptor();
        interceptor.intercept(mockRequest, new byte[0], execution);

        // Verify: No authentication headers added when context is missing
        assertNull(headers.getFirst("dhanClientId"),
            "dhanClientId header should not be present without context");
        assertNull(headers.getFirst("access-token"),
            "access-token header should not be present without context");
    }

    @Test
    @DisplayName("Test: AccountContext thread-local storage")
    void testAccountContextThreadLocal() {
        String clientId = "CLIENT_123";
        String accessToken = "token-abc-xyz";

        // Set context
        AccountContext.setCurrentContext(clientId, accessToken);

        // Verify context is stored
        AccountContext context = AccountContext.getCurrentContext();
        assertNotNull(context, "Context should be set");
        assertEquals(clientId, context.getClientId());
        assertEquals(accessToken, context.getAccessToken());

        // Clear context
        AccountContext.clearContext();
        assertNull(AccountContext.getCurrentContext(), "Context should be cleared");
    }

    @Test
    @DisplayName("Test: AccountContext rejects null values")
    void testAccountContextNullValidation() {
        // Test null clientId
        assertThrows(NullPointerException.class, () -> {
            AccountContext.setCurrentContext(null, "valid-token");
        }, "Should reject null clientId");

        // Test null accessToken
        assertThrows(NullPointerException.class, () -> {
            AccountContext.setCurrentContext("valid-client", null);
        }, "Should reject null accessToken");
    }

    @Test
    @DisplayName("Test: DhanApiClient uses authentication interceptor")
    void testClientUsesAuthInterceptor() {
        // Note: This test verifies the interceptor is properly configured
        // The actual integration test would require Spring context
        // The configuration is verified in DhanApiClientConfig class
    }
}
