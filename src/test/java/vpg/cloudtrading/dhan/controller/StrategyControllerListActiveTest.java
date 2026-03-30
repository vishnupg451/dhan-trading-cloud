package vpg.cloudtrading.dhan.controller;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import vpg.cloudtrading.dhan.config.StrategyLimitProperties;
import vpg.cloudtrading.dhan.strategy.StrategyAssignmentStore;
import vpg.cloudtrading.dhan.strategy.StrategyRegistry;
import vpg.cloudtrading.dhan.strategy.StrategyStatus;
import vpg.cloudtrading.dhan.strategy.TradingStrategy;

/**
 * Unit tests for the list active strategies endpoint.
 * Feature: multi-strategy-per-client
 * Property 9: List Active Strategies Returns Complete Info — Validates: Requirements 8.1, 8.2, 8.3
 */
class StrategyControllerListActiveTest {

    private StrategyRegistry strategyRegistry;
    private StrategyAssignmentStore assignmentStore;
    private StrategyController controller;

    @BeforeEach
    void setUp() {
        strategyRegistry = mock(StrategyRegistry.class);
        assignmentStore = mock(StrategyAssignmentStore.class);
        StrategyLimitProperties limitProperties = new StrategyLimitProperties();
        controller = new StrategyController(strategyRegistry, assignmentStore, limitProperties);
    }

    private TradingStrategy createMockStrategy(String id, String name, StrategyStatus status, boolean running) {
        TradingStrategy s = mock(TradingStrategy.class);
        when(s.getStrategyId()).thenReturn(id);
        when(s.getStrategyName()).thenReturn(name);
        when(s.getStatus()).thenReturn(status);
        when(s.isRunning()).thenReturn(running);
        return s;
    }

    @Test
    void noActiveStrategies_returnsEmptyListWith200() {
        ResponseEntity<List<StrategyController.ActiveStrategyInfo>> response =
                controller.getActiveStrategy("client-1");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().isEmpty());
    }

    @Test
    void listActiveStrategies_returnsAllWithCorrectFields() {
        TradingStrategy s1 = createMockStrategy("strat-a", "Strategy A", StrategyStatus.RUNNING, true);
        TradingStrategy s2 = createMockStrategy("strat-b", "Strategy B", StrategyStatus.PAUSED, false);

        when(strategyRegistry.isRegistered("strat-a")).thenReturn(true);
        when(strategyRegistry.isRegistered("strat-b")).thenReturn(true);
        when(strategyRegistry.createStrategy("strat-a")).thenReturn(s1);
        when(strategyRegistry.createStrategy("strat-b")).thenReturn(s2);

        StrategyController.AssignStrategyRequest reqA = new StrategyController.AssignStrategyRequest();
        reqA.setStrategyId("strat-a");
        reqA.setUniverse(List.of("1001"));
        controller.assignStrategy("client-1", reqA);

        StrategyController.AssignStrategyRequest reqB = new StrategyController.AssignStrategyRequest();
        reqB.setStrategyId("strat-b");
        reqB.setUniverse(List.of("1002"));
        controller.assignStrategy("client-1", reqB);

        ResponseEntity<List<StrategyController.ActiveStrategyInfo>> response =
                controller.getActiveStrategy("client-1");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        List<StrategyController.ActiveStrategyInfo> list = response.getBody();
        assertNotNull(list);
        assertEquals(2, list.size());

        Set<String> ids = list.stream()
                .map(StrategyController.ActiveStrategyInfo::getStrategyId)
                .collect(Collectors.toSet());
        assertTrue(ids.contains("strat-a"));
        assertTrue(ids.contains("strat-b"));

        // Verify each entry has all required fields
        for (StrategyController.ActiveStrategyInfo info : list) {
            assertNotNull(info.getStrategyId());
            assertNotNull(info.getStrategyName());
            assertNotNull(info.getStatus());
        }
    }

    @Test
    void listActiveStrategies_reflectsCorrectRunningState() {
        TradingStrategy s1 = createMockStrategy("strat-a", "Strategy A", StrategyStatus.RUNNING, true);
        when(strategyRegistry.isRegistered("strat-a")).thenReturn(true);
        when(strategyRegistry.createStrategy("strat-a")).thenReturn(s1);

        StrategyController.AssignStrategyRequest req = new StrategyController.AssignStrategyRequest();
        req.setStrategyId("strat-a");
        req.setUniverse(List.of("1001"));
        controller.assignStrategy("client-1", req);

        ResponseEntity<List<StrategyController.ActiveStrategyInfo>> response =
                controller.getActiveStrategy("client-1");

        StrategyController.ActiveStrategyInfo info = response.getBody().get(0);
        assertEquals("RUNNING", info.getStatus());
        assertTrue(info.isRunning());
    }
}
