package vpg.cloudtrading.dhan.controller;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.mock;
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
 * Unit tests for the unassign endpoint.
 * Feature: multi-strategy-per-client
 * Validates: unassign calls delete(clientId, strategyId), removes only that strategy.
 */
class StrategyControllerUnassignTest {

    private StrategyRegistry strategyRegistry;
    private StrategyAssignmentStore assignmentStore;
    private StrategyController controller;
    private TradingStrategy stratA;
    private TradingStrategy stratB;

    @BeforeEach
    void setUp() {
        strategyRegistry = mock(StrategyRegistry.class);
        assignmentStore = mock(StrategyAssignmentStore.class);
        StrategyLimitProperties limitProperties = new StrategyLimitProperties();
        controller = new StrategyController(strategyRegistry, assignmentStore, limitProperties);

        stratA = mock(TradingStrategy.class);
        when(stratA.getStrategyId()).thenReturn("strat-a");
        when(stratA.getStrategyName()).thenReturn("Strategy A");
        when(stratA.getStatus()).thenReturn(StrategyStatus.CREATED);
        when(stratA.isRunning()).thenReturn(false);

        stratB = mock(TradingStrategy.class);
        when(stratB.getStrategyId()).thenReturn("strat-b");
        when(stratB.getStrategyName()).thenReturn("Strategy B");
        when(stratB.getStatus()).thenReturn(StrategyStatus.CREATED);
        when(stratB.isRunning()).thenReturn(false);
    }

    private void assignBothStrategies(String clientId) {
        when(strategyRegistry.isRegistered("strat-a")).thenReturn(true);
        when(strategyRegistry.isRegistered("strat-b")).thenReturn(true);
        when(strategyRegistry.createStrategy("strat-a")).thenReturn(stratA);
        when(strategyRegistry.createStrategy("strat-b")).thenReturn(stratB);

        StrategyController.AssignStrategyRequest reqA = new StrategyController.AssignStrategyRequest();
        reqA.setStrategyId("strat-a");
        reqA.setUniverse(List.of("1001"));
        controller.assignStrategy(clientId, reqA);

        StrategyController.AssignStrategyRequest reqB = new StrategyController.AssignStrategyRequest();
        reqB.setStrategyId("strat-b");
        reqB.setUniverse(List.of("1002"));
        controller.assignStrategy(clientId, reqB);
    }

    @Test
    void unassignCallsDeleteWithClientIdAndStrategyId() {
        assignBothStrategies("client-1");

        ResponseEntity<?> response = controller.unassignStrategy("client-1", "strat-a");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(assignmentStore).delete("client-1", "strat-a");
    }

    @Test
    void unassignRemovesOnlyTargetedStrategy() {
        assignBothStrategies("client-1");

        controller.unassignStrategy("client-1", "strat-a");

        // strat-b should still be active
        ResponseEntity<List<StrategyController.ActiveStrategyInfo>> active =
                controller.getActiveStrategy("client-1");
        assertEquals(1, active.getBody().size());
        assertEquals("strat-b", active.getBody().get(0).getStrategyId());
    }

    @Test
    void unassignLastStrategy_removesClientFromOuterMap() {
        when(strategyRegistry.isRegistered("strat-a")).thenReturn(true);
        when(strategyRegistry.createStrategy("strat-a")).thenReturn(stratA);

        StrategyController.AssignStrategyRequest req = new StrategyController.AssignStrategyRequest();
        req.setStrategyId("strat-a");
        req.setUniverse(List.of("1001"));
        controller.assignStrategy("client-1", req);

        controller.unassignStrategy("client-1", "strat-a");

        // Active list should be empty
        ResponseEntity<List<StrategyController.ActiveStrategyInfo>> active =
                controller.getActiveStrategy("client-1");
        assertEquals(0, active.getBody().size());
    }

    @Test
    void unassignNonExistentStrategy_returns404() {
        ResponseEntity<?> response = controller.unassignStrategy("client-1", "nope");
        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
    }

    @Test
    void unassignStopsRunningStrategy() {
        when(stratA.isRunning()).thenReturn(true);
        when(strategyRegistry.isRegistered("strat-a")).thenReturn(true);
        when(strategyRegistry.createStrategy("strat-a")).thenReturn(stratA);

        StrategyController.AssignStrategyRequest req = new StrategyController.AssignStrategyRequest();
        req.setStrategyId("strat-a");
        req.setUniverse(List.of("1001"));
        controller.assignStrategy("client-1", req);

        controller.unassignStrategy("client-1", "strat-a");

        verify(stratA).stop();
        verify(stratA).destroy();
    }
}
