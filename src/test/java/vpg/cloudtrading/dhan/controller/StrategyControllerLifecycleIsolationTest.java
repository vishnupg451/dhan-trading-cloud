package vpg.cloudtrading.dhan.controller;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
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
 * Unit tests for lifecycle isolation between strategies.
 * Feature: multi-strategy-per-client
 * Property 7: Lifecycle Isolation — Validates: Requirements 1.4, 7.1, 7.2, 7.3, 7.4, 7.6, 7.7
 * Property 8: 404 for Non-Existent Strategy — Validates: Requirements 7.5
 */
class StrategyControllerLifecycleIsolationTest {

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
    void stopOneStrategy_doesNotAffectOther() {
        assignBothStrategies("client-1");

        controller.stopStrategy("client-1", "strat-a");

        verify(stratA).stop();
        verify(stratB, never()).stop();
    }

    @Test
    void startOneStrategy_doesNotAffectOther() {
        assignBothStrategies("client-1");

        controller.startStrategy("client-1", "strat-a");

        verify(stratA).start();
        verify(stratB, never()).start();
    }

    @Test
    void pauseOneStrategy_doesNotAffectOther() {
        assignBothStrategies("client-1");

        controller.pauseStrategy("client-1", "strat-a");

        verify(stratA).pause();
        verify(stratB, never()).pause();
    }

    @Test
    void resumeOneStrategy_doesNotAffectOther() {
        assignBothStrategies("client-1");

        controller.resumeStrategy("client-1", "strat-a");

        verify(stratA).resume();
        verify(stratB, never()).resume();
    }

    @Test
    void lifecycleOnNonExistentStrategy_returns404() {
        assertEquals(HttpStatus.NOT_FOUND, controller.startStrategy("c1", "nope").getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, controller.stopStrategy("c1", "nope").getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, controller.pauseStrategy("c1", "nope").getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, controller.resumeStrategy("c1", "nope").getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, controller.getStrategyStatus("c1", "nope").getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, controller.getStrategyMetrics("c1", "nope").getStatusCode());
    }

    @Test
    void lifecycleOnNonExistentClient_returns404() {
        assertEquals(HttpStatus.NOT_FOUND, controller.startStrategy("no-client", "strat-a").getStatusCode());
    }

    @Test
    void stopOneStrategy_otherStillInActiveList() {
        assignBothStrategies("client-1");

        controller.stopStrategy("client-1", "strat-a");

        ResponseEntity<List<StrategyController.ActiveStrategyInfo>> active =
                controller.getActiveStrategy("client-1");
        assertEquals(HttpStatus.OK, active.getStatusCode());
        assertEquals(2, active.getBody().size());
    }
}
