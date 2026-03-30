package vpg.cloudtrading.dhan.controller;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * Unit tests for multi-strategy assignment behavior.
 * Feature: multi-strategy-per-client
 * Property 6: Duplicate Assignment Rejection — Validates: Requirements 1.3
 * Property 10: Instrument Universe Limit with Deduplication — Validates: Requirements 10.1, 10.3
 */
class StrategyControllerMultiAssignTest {

    private StrategyRegistry strategyRegistry;
    private StrategyAssignmentStore assignmentStore;
    private StrategyLimitProperties limitProperties;
    private StrategyController controller;

    @BeforeEach
    void setUp() {
        strategyRegistry = mock(StrategyRegistry.class);
        assignmentStore = mock(StrategyAssignmentStore.class);
        limitProperties = new StrategyLimitProperties();
        limitProperties.setMaxInstrumentsPerClient(10); // low limit for testing
        controller = new StrategyController(strategyRegistry, assignmentStore, limitProperties);
    }

    private TradingStrategy createMockStrategy(String id, String name) {
        TradingStrategy s = mock(TradingStrategy.class);
        when(s.getStrategyId()).thenReturn(id);
        when(s.getStrategyName()).thenReturn(name);
        when(s.getStatus()).thenReturn(StrategyStatus.CREATED);
        when(s.isRunning()).thenReturn(false);
        return s;
    }

    @Test
    void assignMultipleStrategiesToSameClient() {
        TradingStrategy s1 = createMockStrategy("strat-a", "Strategy A");
        TradingStrategy s2 = createMockStrategy("strat-b", "Strategy B");
        when(strategyRegistry.isRegistered("strat-a")).thenReturn(true);
        when(strategyRegistry.isRegistered("strat-b")).thenReturn(true);
        when(strategyRegistry.createStrategy("strat-a")).thenReturn(s1);
        when(strategyRegistry.createStrategy("strat-b")).thenReturn(s2);

        StrategyController.AssignStrategyRequest req1 = new StrategyController.AssignStrategyRequest();
        req1.setStrategyId("strat-a");
        req1.setUniverse(List.of("1001", "1002"));

        StrategyController.AssignStrategyRequest req2 = new StrategyController.AssignStrategyRequest();
        req2.setStrategyId("strat-b");
        req2.setUniverse(List.of("1003"));

        ResponseEntity<?> r1 = controller.assignStrategy("client-1", req1);
        ResponseEntity<?> r2 = controller.assignStrategy("client-1", req2);

        assertEquals(HttpStatus.OK, r1.getStatusCode());
        assertEquals(HttpStatus.OK, r2.getStatusCode());

        // Both should appear in active list
        ResponseEntity<List<StrategyController.ActiveStrategyInfo>> active =
                controller.getActiveStrategy("client-1");
        assertEquals(2, active.getBody().size());
    }

    @Test
    void duplicateAssignmentReturns409() {
        TradingStrategy s1 = createMockStrategy("strat-a", "Strategy A");
        when(strategyRegistry.isRegistered("strat-a")).thenReturn(true);
        when(strategyRegistry.createStrategy("strat-a")).thenReturn(s1);

        StrategyController.AssignStrategyRequest req = new StrategyController.AssignStrategyRequest();
        req.setStrategyId("strat-a");
        req.setUniverse(List.of("1001"));

        ResponseEntity<?> r1 = controller.assignStrategy("client-1", req);
        assertEquals(HttpStatus.OK, r1.getStatusCode());

        // Second assign of same strategyId should be 409
        ResponseEntity<?> r2 = controller.assignStrategy("client-1", req);
        assertEquals(HttpStatus.CONFLICT, r2.getStatusCode());
    }

    @Test
    void universeExceedsLimitReturns400() {
        TradingStrategy s1 = createMockStrategy("strat-a", "Strategy A");
        TradingStrategy s2 = createMockStrategy("strat-b", "Strategy B");
        when(strategyRegistry.isRegistered("strat-a")).thenReturn(true);
        when(strategyRegistry.isRegistered("strat-b")).thenReturn(true);
        when(strategyRegistry.createStrategy("strat-a")).thenReturn(s1);
        when(strategyRegistry.createStrategy("strat-b")).thenReturn(s2);

        // First strategy uses 8 instruments (limit is 10)
        StrategyController.AssignStrategyRequest req1 = new StrategyController.AssignStrategyRequest();
        req1.setStrategyId("strat-a");
        req1.setUniverse(List.of("1", "2", "3", "4", "5", "6", "7", "8"));

        ResponseEntity<?> r1 = controller.assignStrategy("client-1", req1);
        assertEquals(HttpStatus.OK, r1.getStatusCode());

        // Second strategy adds 3 unique instruments → total 11 > 10
        StrategyController.AssignStrategyRequest req2 = new StrategyController.AssignStrategyRequest();
        req2.setStrategyId("strat-b");
        req2.setUniverse(List.of("9", "10", "11"));

        ResponseEntity<?> r2 = controller.assignStrategy("client-1", req2);
        assertEquals(HttpStatus.BAD_REQUEST, r2.getStatusCode());
    }

    @Test
    void universeDeduplicationAllowsOverlappingInstruments() {
        TradingStrategy s1 = createMockStrategy("strat-a", "Strategy A");
        TradingStrategy s2 = createMockStrategy("strat-b", "Strategy B");
        when(strategyRegistry.isRegistered("strat-a")).thenReturn(true);
        when(strategyRegistry.isRegistered("strat-b")).thenReturn(true);
        when(strategyRegistry.createStrategy("strat-a")).thenReturn(s1);
        when(strategyRegistry.createStrategy("strat-b")).thenReturn(s2);

        // First strategy uses 8 instruments
        StrategyController.AssignStrategyRequest req1 = new StrategyController.AssignStrategyRequest();
        req1.setStrategyId("strat-a");
        req1.setUniverse(List.of("1", "2", "3", "4", "5", "6", "7", "8"));

        controller.assignStrategy("client-1", req1);

        // Second strategy shares 6 instruments, adds 2 new → total unique = 10 ≤ 10
        StrategyController.AssignStrategyRequest req2 = new StrategyController.AssignStrategyRequest();
        req2.setStrategyId("strat-b");
        req2.setUniverse(List.of("3", "4", "5", "6", "7", "8", "9", "10"));

        ResponseEntity<?> r2 = controller.assignStrategy("client-1", req2);
        assertEquals(HttpStatus.OK, r2.getStatusCode());
    }
}
