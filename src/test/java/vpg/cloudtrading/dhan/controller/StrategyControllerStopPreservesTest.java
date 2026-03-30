package vpg.cloudtrading.dhan.controller;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import vpg.cloudtrading.dhan.config.StrategyLimitProperties;
import vpg.cloudtrading.dhan.strategy.StrategyAssignmentStore;
import vpg.cloudtrading.dhan.strategy.StrategyRegistry;
import vpg.cloudtrading.dhan.strategy.StrategyStatus;
import vpg.cloudtrading.dhan.strategy.TradingStrategy;

/**
 * Unit tests verifying that stopping a strategy does NOT delete the persisted assignment.
 * Feature: multi-strategy-per-client, Property 5: Stop Preserves Persisted Assignment
 * Validates: Requirements 4.3
 */
class StrategyControllerStopPreservesTest {

    private StrategyRegistry strategyRegistry;
    private StrategyAssignmentStore assignmentStore;
    private StrategyLimitProperties limitProperties;
    private StrategyController controller;
    private TradingStrategy mockStrategy;

    @BeforeEach
    void setUp() {
        strategyRegistry = mock(StrategyRegistry.class);
        assignmentStore = mock(StrategyAssignmentStore.class);
        limitProperties = new StrategyLimitProperties();
        controller = new StrategyController(strategyRegistry, assignmentStore, limitProperties);

        mockStrategy = mock(TradingStrategy.class);
        when(mockStrategy.getStrategyId()).thenReturn("test-strategy");
        when(mockStrategy.getStrategyName()).thenReturn("Test Strategy");
        when(mockStrategy.getStatus()).thenReturn(StrategyStatus.CREATED);
        when(mockStrategy.isRunning()).thenReturn(false);
    }

    private void assignTestStrategy(String clientId, String strategyId) {
        when(strategyRegistry.isRegistered(strategyId)).thenReturn(true);
        when(strategyRegistry.createStrategy(strategyId)).thenReturn(mockStrategy);

        StrategyController.AssignStrategyRequest request = new StrategyController.AssignStrategyRequest();
        request.setStrategyId(strategyId);
        request.setUniverse(List.of("11536"));
        controller.assignStrategy(clientId, request);
        reset(assignmentStore); // clear save() from assign
    }

    @Test
    void stopStrategy_doesNotCallDeleteOnStore() {
        String clientId = "client-1";
        String strategyId = "test-strategy";
        assignTestStrategy(clientId, strategyId);

        ResponseEntity<?> response = controller.stopStrategy(clientId, strategyId);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(assignmentStore, never()).delete(any(), any());
        verify(assignmentStore, never()).save(any());
    }

    @Test
    void stopStrategy_strategyRemainsInActiveList() {
        String clientId = "client-1";
        String strategyId = "test-strategy";
        assignTestStrategy(clientId, strategyId);

        controller.stopStrategy(clientId, strategyId);

        // Strategy should still be in the active list
        ResponseEntity<List<StrategyController.ActiveStrategyInfo>> active =
                controller.getActiveStrategy(clientId);
        assertEquals(HttpStatus.OK, active.getStatusCode());
        assertEquals(1, active.getBody().size());
    }
}
