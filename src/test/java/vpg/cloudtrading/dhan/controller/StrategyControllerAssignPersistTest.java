package vpg.cloudtrading.dhan.controller;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import vpg.cloudtrading.dhan.config.StrategyLimitProperties;
import vpg.cloudtrading.dhan.strategy.StrategyAssignment;
import vpg.cloudtrading.dhan.strategy.StrategyAssignmentStore;
import vpg.cloudtrading.dhan.strategy.StrategyRegistry;
import vpg.cloudtrading.dhan.strategy.StrategyStatus;
import vpg.cloudtrading.dhan.strategy.TradingStrategy;

/**
 * Unit tests for StrategyController assign endpoint persistence behavior.
 * Validates: Requirements 2.1, 2.2
 */
class StrategyControllerAssignPersistTest {

    private StrategyRegistry strategyRegistry;
    private StrategyAssignmentStore assignmentStore;
    private StrategyController controller;
    private TradingStrategy mockStrategy;

    @BeforeEach
    void setUp() {
        strategyRegistry = mock(StrategyRegistry.class);
        assignmentStore = mock(StrategyAssignmentStore.class);
        controller = new StrategyController(strategyRegistry, assignmentStore, new StrategyLimitProperties());

        mockStrategy = mock(TradingStrategy.class);
        when(mockStrategy.getStrategyId()).thenReturn("test-strategy");
        when(mockStrategy.getStatus()).thenReturn(StrategyStatus.CREATED);
    }

    @Test
    void assignStrategy_savesAssignmentToStore() {
        String clientId = "client-1";
        String strategyId = "test-strategy";
        List<String> universe = List.of("11536");
        Map<String, Object> parameters = Map.of("rsiPeriod", 14);

        when(strategyRegistry.isRegistered(strategyId)).thenReturn(true);
        when(strategyRegistry.createStrategy(strategyId)).thenReturn(mockStrategy);

        StrategyController.AssignStrategyRequest request = new StrategyController.AssignStrategyRequest();
        request.setStrategyId(strategyId);
        request.setUniverse(universe);
        request.setParameters(parameters);

        ResponseEntity<?> response = controller.assignStrategy(clientId, request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(assignmentStore).save(new StrategyAssignment(clientId, strategyId, universe, parameters));
    }

    @Test
    void assignStrategy_storeFailureDoesNotBreakResponse() {
        String clientId = "client-2";
        String strategyId = "test-strategy";

        when(strategyRegistry.isRegistered(strategyId)).thenReturn(true);
        when(strategyRegistry.createStrategy(strategyId)).thenReturn(mockStrategy);
        doThrow(new RuntimeException("SSM unavailable")).when(assignmentStore).save(any());

        StrategyController.AssignStrategyRequest request = new StrategyController.AssignStrategyRequest();
        request.setStrategyId(strategyId);
        request.setUniverse(List.of("11536"));

        ResponseEntity<?> response = controller.assignStrategy(clientId, request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(assignmentStore).save(any(StrategyAssignment.class));
    }
}
