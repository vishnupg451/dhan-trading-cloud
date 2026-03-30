package vpg.cloudtrading.dhan.initializer;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import vpg.cloudtrading.dhan.controller.StrategyController;
import vpg.cloudtrading.dhan.model.ClientConfig;
import vpg.cloudtrading.dhan.service.ClientRegistryService;
import vpg.cloudtrading.dhan.strategy.StrategyAssignment;
import vpg.cloudtrading.dhan.strategy.StrategyAssignmentStore;
import vpg.cloudtrading.dhan.strategy.StrategyRegistry;

/**
 * Unit tests for StrategyAssignmentInitializer (multi-strategy support).
 * Feature: multi-strategy-per-client
 * Validates: Requirements 5.1, 5.2, 5.3, 5.4, 6.1, 6.2, 6.3
 */
class StrategyAssignmentInitializerTest {

    private StrategyAssignmentStore assignmentStore;
    private StrategyController strategyController;
    private ClientRegistryService clientRegistryService;
    private StrategyRegistry strategyRegistry;
    private StrategyAssignmentInitializer initializer;

    @BeforeEach
    void setUp() {
        assignmentStore = mock(StrategyAssignmentStore.class);
        strategyController = mock(StrategyController.class);
        clientRegistryService = mock(ClientRegistryService.class);
        strategyRegistry = mock(StrategyRegistry.class);
        initializer = new StrategyAssignmentInitializer(
                assignmentStore, strategyController, clientRegistryService, strategyRegistry);
    }

    private ClientConfig enabledClient(String clientId) {
        return new ClientConfig(clientId, "Test", "token", true, LocalDateTime.now());
    }

    private ClientConfig disabledClient(String clientId) {
        return new ClientConfig(clientId, "Test", "token", false, LocalDateTime.now());
    }

    @Test
    void restoresAssignmentsForEnabledClientsWithValidPersistedData() throws Exception {
        ClientConfig client = enabledClient("c1");
        StrategyAssignment assignment = new StrategyAssignment(
                "c1", "rsi-v1", List.of("11536"), Map.of("period", 14));

        when(clientRegistryService.getAllClients()).thenReturn(List.of(client));
        when(assignmentStore.loadAll("c1")).thenReturn(List.of(assignment));
        when(strategyRegistry.isRegistered("rsi-v1")).thenReturn(true);

        initializer.run();

        verify(strategyController).assignStrategyProgrammatically(
                "c1", "rsi-v1", List.of("11536"), Map.of("period", 14));
        verify(strategyController).startStrategy("c1", "rsi-v1");
    }

    @Test
    void skipsClientsWithNoPersistedAssignment() throws Exception {
        ClientConfig client = enabledClient("c1");

        when(clientRegistryService.getAllClients()).thenReturn(List.of(client));
        when(assignmentStore.loadAll("c1")).thenReturn(List.of());

        initializer.run();

        verify(strategyController, never()).assignStrategyProgrammatically(any(), any(), any(), any());
        verify(strategyController, never()).startStrategy(any(), any());
    }

    @Test
    void skipsDisabledClients() throws Exception {
        ClientConfig client = disabledClient("c1");

        when(clientRegistryService.getAllClients()).thenReturn(List.of(client));

        initializer.run();

        verify(assignmentStore, never()).loadAll(any());
        verify(strategyController, never()).assignStrategyProgrammatically(any(), any(), any(), any());
    }

    @Test
    void skipsClientsWithUnregisteredStrategyId() throws Exception {
        ClientConfig client = enabledClient("c1");
        StrategyAssignment assignment = new StrategyAssignment(
                "c1", "unknown-strategy", List.of("11536"), Map.of());

        when(clientRegistryService.getAllClients()).thenReturn(List.of(client));
        when(assignmentStore.loadAll("c1")).thenReturn(List.of(assignment));
        when(strategyRegistry.isRegistered("unknown-strategy")).thenReturn(false);

        initializer.run();

        verify(strategyController, never()).assignStrategyProgrammatically(any(), any(), any(), any());
        verify(strategyController, never()).startStrategy(any(), any());
    }

    @Test
    void continuesProcessingWhenOneClientFails() throws Exception {
        ClientConfig client1 = enabledClient("c1");
        ClientConfig client2 = enabledClient("c2");
        StrategyAssignment a1 = new StrategyAssignment("c1", "rsi-v1", List.of("11536"), Map.of());
        StrategyAssignment a2 = new StrategyAssignment("c2", "rsi-v1", List.of("11537"), Map.of());

        when(clientRegistryService.getAllClients()).thenReturn(List.of(client1, client2));
        when(assignmentStore.loadAll("c1")).thenReturn(List.of(a1));
        when(assignmentStore.loadAll("c2")).thenReturn(List.of(a2));
        when(strategyRegistry.isRegistered("rsi-v1")).thenReturn(true);

        doThrow(new RuntimeException("assign failed")).when(strategyController)
                .assignStrategyProgrammatically(eq("c1"), any(), any(), any());

        initializer.run();

        // c2 should still be restored despite c1 failure
        verify(strategyController).assignStrategyProgrammatically(
                "c2", "rsi-v1", List.of("11537"), Map.of());
        verify(strategyController).startStrategy("c2", "rsi-v1");
    }

    @Test
    void handlesParameterStoreUnreachableGracefully() throws Exception {
        when(clientRegistryService.getAllClients()).thenThrow(new RuntimeException("SSM unreachable"));

        // Should not throw — app starts without restored assignments
        initializer.run();

        verify(assignmentStore, never()).loadAll(any());
        verify(strategyController, never()).assignStrategyProgrammatically(any(), any(), any(), any());
    }

    // --- Multi-strategy tests ---

    @Test
    void restoresMultipleAssignmentsForSameClient() throws Exception {
        ClientConfig client = enabledClient("c1");
        StrategyAssignment a1 = new StrategyAssignment("c1", "rsi-v1", List.of("11536"), Map.of("period", 14));
        StrategyAssignment a2 = new StrategyAssignment("c1", "macd-v2", List.of("2885"), Map.of("fast", 12));

        when(clientRegistryService.getAllClients()).thenReturn(List.of(client));
        when(assignmentStore.loadAll("c1")).thenReturn(List.of(a1, a2));
        when(strategyRegistry.isRegistered("rsi-v1")).thenReturn(true);
        when(strategyRegistry.isRegistered("macd-v2")).thenReturn(true);

        initializer.run();

        verify(strategyController).assignStrategyProgrammatically(
                "c1", "rsi-v1", List.of("11536"), Map.of("period", 14));
        verify(strategyController).startStrategy("c1", "rsi-v1");
        verify(strategyController).assignStrategyProgrammatically(
                "c1", "macd-v2", List.of("2885"), Map.of("fast", 12));
        verify(strategyController).startStrategy("c1", "macd-v2");
    }

    @Test
    void skipsUnregisteredStrategyButContinuesWithOthersForSameClient() throws Exception {
        ClientConfig client = enabledClient("c1");
        StrategyAssignment unregistered = new StrategyAssignment("c1", "gone-strategy", List.of("100"), Map.of());
        StrategyAssignment valid = new StrategyAssignment("c1", "rsi-v1", List.of("11536"), Map.of());

        when(clientRegistryService.getAllClients()).thenReturn(List.of(client));
        when(assignmentStore.loadAll("c1")).thenReturn(List.of(unregistered, valid));
        when(strategyRegistry.isRegistered("gone-strategy")).thenReturn(false);
        when(strategyRegistry.isRegistered("rsi-v1")).thenReturn(true);

        initializer.run();

        // unregistered strategy skipped, valid strategy still restored
        verify(strategyController, never()).assignStrategyProgrammatically(eq("c1"), eq("gone-strategy"), any(), any());
        verify(strategyController).assignStrategyProgrammatically("c1", "rsi-v1", List.of("11536"), Map.of());
        verify(strategyController).startStrategy("c1", "rsi-v1");
    }

    @Test
    void oneAssignmentFailureDoesNotBlockRemainingAssignmentsForSameClient() throws Exception {
        ClientConfig client = enabledClient("c1");
        StrategyAssignment a1 = new StrategyAssignment("c1", "failing-strat", List.of("100"), Map.of());
        StrategyAssignment a2 = new StrategyAssignment("c1", "good-strat", List.of("200"), Map.of());

        when(clientRegistryService.getAllClients()).thenReturn(List.of(client));
        when(assignmentStore.loadAll("c1")).thenReturn(List.of(a1, a2));
        when(strategyRegistry.isRegistered("failing-strat")).thenReturn(true);
        when(strategyRegistry.isRegistered("good-strat")).thenReturn(true);

        doThrow(new RuntimeException("boom")).when(strategyController)
                .assignStrategyProgrammatically(eq("c1"), eq("failing-strat"), any(), any());

        initializer.run();

        // good-strat should still be restored despite failing-strat failure
        verify(strategyController).assignStrategyProgrammatically("c1", "good-strat", List.of("200"), Map.of());
        verify(strategyController).startStrategy("c1", "good-strat");
    }

    @Test
    void handlesLoadAllFailureForOneClientAndContinuesWithOthers() throws Exception {
        ClientConfig client1 = enabledClient("c1");
        ClientConfig client2 = enabledClient("c2");
        StrategyAssignment a2 = new StrategyAssignment("c2", "rsi-v1", List.of("11536"), Map.of());

        when(clientRegistryService.getAllClients()).thenReturn(List.of(client1, client2));
        when(assignmentStore.loadAll("c1")).thenThrow(new RuntimeException("SSM timeout"));
        when(assignmentStore.loadAll("c2")).thenReturn(List.of(a2));
        when(strategyRegistry.isRegistered("rsi-v1")).thenReturn(true);

        initializer.run();

        // c2 should still be restored despite c1 loadAll failure
        verify(strategyController).assignStrategyProgrammatically("c2", "rsi-v1", List.of("11536"), Map.of());
        verify(strategyController).startStrategy("c2", "rsi-v1");
    }
}
