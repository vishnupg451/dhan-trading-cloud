package vpg.cloudtrading.dhan.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import vpg.cloudtrading.dhan.model.AccountContext;
import vpg.cloudtrading.dhan.model.AccountStatus;
import vpg.cloudtrading.dhan.model.ClientConfig;

class AccountManagerRateLimitTest {

    private AccountManager accountManager;
    private ClientRegistryService clientRegistry;

    private ClientConfig createTestClientConfig(String clientId) {
        ClientConfig config = new ClientConfig();
        config.setClientId(clientId);
        config.setAccessToken("test-token-" + clientId);
        config.setEnabled(true);
        config.setExchangeSegments(List.of("NSE_EQ", "NSE_FNO"));
        config.setUniverse(Set.of("1333", "25"));
        return config;
    }

    @BeforeEach
    void setUp() {
        clientRegistry = mock(ClientRegistryService.class);
        accountManager = new AccountManagerImpl(clientRegistry);
    }

    @Test
    @DisplayName("Rate limit check passes when below limit")
    void testRateLimitCheckPassesWhenBelowLimit() {
        // Given
        String clientId = "test-client-1";
        int rateLimit = 10;

        // When/Then
        for (int i = 0; i < rateLimit; i++) {
            assertTrue(accountManager.checkAndIncrementRateLimit(clientId, rateLimit),
                "Request " + (i + 1) + " should pass when below limit");
        }
    }

    @Test
    @DisplayName("Rate limit check fails when at/above limit")
    void testRateLimitCheckFailsWhenAtLimit() {
        // Given
        String clientId = "test-client-2";
        int rateLimit = 5;

        // When - reach the limit
        for (int i = 0; i < rateLimit; i++) {
            accountManager.checkAndIncrementRateLimit(clientId, rateLimit);
        }

        // Then - next request should fail
        assertFalse(accountManager.checkAndIncrementRateLimit(clientId, rateLimit),
            "Request should fail when at limit");
    }

    @Test
    @DisplayName("Rate limit counter increments correctly")
    void testRateLimitCounterIncrementsCorrectly() {
        // Given - need to initialize account first to create AccountContext
        String clientId = "test-client-3";
        int rateLimit = 10;

        // Initialize account to create the context
        when(clientRegistry.getClient(clientId)).thenReturn(createTestClientConfig(clientId));
        accountManager.initializeAccount(clientId);

        // When
        accountManager.checkAndIncrementRateLimit(clientId, rateLimit);
        accountManager.checkAndIncrementRateLimit(clientId, rateLimit);
        accountManager.checkAndIncrementRateLimit(clientId, rateLimit);

        // Then - verify counter was incremented
        AccountContext context = accountManager.getAccountContext(clientId);
        assertNotNull(context);
        // The rateLimiter is an AtomicInteger, verify it has the correct value
        Object rateLimiter = context.getRateLimiter();
        assertTrue(rateLimiter instanceof java.util.concurrent.atomic.AtomicInteger,
            "Rate limiter should be AtomicInteger");
        assertEquals(3, ((java.util.concurrent.atomic.AtomicInteger) rateLimiter).get(),
            "Counter should be 3 after 3 increments");
    }

    @Test
    @DisplayName("Rate limit reset works correctly")
    void testRateLimitResetWorksCorrectly() {
        // Given
        String clientId = "test-client-4";
        int rateLimit = 5;

        // When - reach the limit
        for (int i = 0; i < rateLimit; i++) {
            accountManager.checkAndIncrementRateLimit(clientId, rateLimit);
        }

        // Then - should be at limit
        assertFalse(accountManager.checkAndIncrementRateLimit(clientId, rateLimit));

        // When - reset
        accountManager.resetRateLimit(clientId);

        // Then - should pass again
        assertTrue(accountManager.checkAndIncrementRateLimit(clientId, rateLimit));
    }

    @Test
    @DisplayName("Null clientId throws IllegalArgumentException")
    void testNullClientIdThrowsException() {
        // When/Then
        assertThrows(IllegalArgumentException.class,
            () -> accountManager.checkAndIncrementRateLimit(null, 10),
            "Null clientId should throw IllegalArgumentException");

        assertThrows(IllegalArgumentException.class,
            () -> accountManager.resetRateLimit(null),
            "Null clientId should throw IllegalArgumentException");
    }

    @Test
    @DisplayName("Empty clientId throws IllegalArgumentException")
    void testEmptyClientIdThrowsException() {
        // When/Then
        assertThrows(IllegalArgumentException.class,
            () -> accountManager.checkAndIncrementRateLimit("", 10),
            "Empty clientId should throw IllegalArgumentException");

        assertThrows(IllegalArgumentException.class,
            () -> accountManager.resetRateLimit("   "),
            "Whitespace clientId should throw IllegalArgumentException");
    }

    @Test
    @DisplayName("Invalid rate limit values are handled gracefully")
    void testInvalidRateLimitValues() {
        String clientId = "test-client-5";

        // When - rate limit is zero
        boolean result = accountManager.checkAndIncrementRateLimit(clientId, 0);
        // Then - should allow request when rate limit is invalid
        assertTrue(result, "Request should be allowed when rate limit is 0");

        // When - rate limit is negative
        result = accountManager.checkAndIncrementRateLimit(clientId, -5);
        // Then - should allow request when rate limit is invalid
        assertTrue(result, "Request should be allowed when rate limit is negative");
    }

    @Test
    @DisplayName("Multiple clients have independent rate limiters")
    void testMultipleClientsHaveIndependentRateLimiters() {
        // Given
        String client1 = "client-a";
        String client2 = "client-b";
        int rateLimit = 3;

        // When - client1 reaches limit
        for (int i = 0; i < rateLimit; i++) {
            accountManager.checkAndIncrementRateLimit(client1, rateLimit);
        }

        // Then - client1 should be blocked
        assertFalse(accountManager.checkAndIncrementRateLimit(client1, rateLimit));

        // But client2 should still work
        assertTrue(accountManager.checkAndIncrementRateLimit(client2, rateLimit));
        assertTrue(accountManager.checkAndIncrementRateLimit(client2, rateLimit));
    }

    @Test
    @DisplayName("Rate limit works correctly with concurrent access")
    void testRateLimitThreadSafety() throws InterruptedException {
        // Given
        String clientId = "concurrent-client";
        int rateLimit = 100;
        int numThreads = 10;
        int requestsPerThread = 20;
        boolean[] results = new boolean[numThreads * requestsPerThread];
        int[] successCount = {0};
        int[] failureCount = {0};
        Object lock = new Object();

        // When - multiple threads access simultaneously
        Thread[] threads = new Thread[numThreads];
        for (int t = 0; t < numThreads; t++) {
            final int threadId = t;
            threads[t] = new Thread(() -> {
                for (int i = 0; i < requestsPerThread; i++) {
                    int index = threadId * requestsPerThread + i;
                    boolean result = accountManager.checkAndIncrementRateLimit(clientId, rateLimit);
                    results[index] = result;
                    synchronized (lock) {
                        if (result) {
                            successCount[0]++;
                        } else {
                            failureCount[0]++;
                        }
                    }
                }
            });
            threads[t].start();
        }

        // Wait for all threads to complete
        for (Thread thread : threads) {
            thread.join();
        }

        // Then - total should equal rate limit
        assertEquals(rateLimit, successCount[0],
            "Exactly " + rateLimit + " requests should succeed");
        assertEquals((numThreads * requestsPerThread) - rateLimit, failureCount[0],
            "Remaining requests should fail");
    }
}
