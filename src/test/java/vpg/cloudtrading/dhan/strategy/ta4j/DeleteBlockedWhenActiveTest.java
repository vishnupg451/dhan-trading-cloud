package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import vpg.cloudtrading.dhan.controller.StrategyController;
import vpg.cloudtrading.dhan.controller.StrategyDefinitionController;
import vpg.cloudtrading.dhan.strategy.StrategyRegistry;
import vpg.cloudtrading.dhan.strategy.StrategyStatus;

/**
 * Property 19: Delete Blocked When Strategy Active
 *
 * For any StrategyDefinition whose strategyId has an active (RUNNING or PAUSED)
 * instance, a DELETE request SHALL be rejected (409).
 * For any definition with no active instance, DELETE SHALL succeed (204).
 *
 * Validates: Requirements 8.5
 */
class DeleteBlockedWhenActiveTest {

    @Property(tries = 100)
    void deleteRejectedWhenStrategyIsActive(
            @ForAll("strategyIds") String strategyId,
            @ForAll("activeStatuses") StrategyStatus activeStatus) {

        // Setup mocks
        StrategyDefinitionValidator validator = mock(StrategyDefinitionValidator.class);
        StrategyDefinitionStore store = mock(StrategyDefinitionStore.class);
        StrategyRegistry registry = mock(StrategyRegistry.class);
        StrategyController strategyController = mock(StrategyController.class);
        Ta4jStrategyEngineFactory factory = mock(Ta4jStrategyEngineFactory.class);

        // Definition exists in store
        StrategyDefinition definition = createMinimalDefinition(strategyId);
        when(store.load(strategyId)).thenReturn(Optional.of(definition));

        // Strategy is active (RUNNING or PAUSED)
        when(strategyController.isStrategyActive(strategyId)).thenReturn(true);

        StrategyDefinitionController controller = new StrategyDefinitionController(
                validator, store, registry, strategyController, factory);

        ResponseEntity<?> response = controller.deleteDefinition(strategyId);

        assert response.getStatusCode() == HttpStatus.CONFLICT :
                "Expected 409 CONFLICT for active strategy, got: " + response.getStatusCode();
        verify(store, never()).delete(anyString());
    }

    @Property(tries = 100)
    void deleteSucceedsWhenStrategyIsInactive(
            @ForAll("strategyIds") String strategyId) {

        // Setup mocks
        StrategyDefinitionValidator validator = mock(StrategyDefinitionValidator.class);
        StrategyDefinitionStore store = mock(StrategyDefinitionStore.class);
        StrategyRegistry registry = mock(StrategyRegistry.class);
        StrategyController strategyController = mock(StrategyController.class);
        Ta4jStrategyEngineFactory factory = mock(Ta4jStrategyEngineFactory.class);

        // Definition exists in store
        StrategyDefinition definition = createMinimalDefinition(strategyId);
        when(store.load(strategyId)).thenReturn(Optional.of(definition));

        // Strategy is NOT active
        when(strategyController.isStrategyActive(strategyId)).thenReturn(false);

        StrategyDefinitionController controller = new StrategyDefinitionController(
                validator, store, registry, strategyController, factory);

        ResponseEntity<?> response = controller.deleteDefinition(strategyId);

        assert response.getStatusCode() == HttpStatus.NO_CONTENT :
                "Expected 204 NO_CONTENT for inactive strategy, got: " + response.getStatusCode();
        verify(store).delete(strategyId);
        verify(registry).unregisterStrategy(strategyId);
    }

    @Provide
    Arbitrary<String> strategyIds() {
        return Arbitraries.strings().alpha().ofMinLength(3).ofMaxLength(20)
                .map(s -> s.toLowerCase() + "-v1");
    }

    @Provide
    Arbitrary<StrategyStatus> activeStatuses() {
        return Arbitraries.of(StrategyStatus.RUNNING, StrategyStatus.PAUSED);
    }

    private StrategyDefinition createMinimalDefinition(String strategyId) {
        return new StrategyDefinition(
                strategyId, "Test Strategy", "desc", "5m",
                List.of(new IndicatorDefinition("sma", "SMA", Map.of("period", 14), "CLOSE")),
                List.of(new RuleDefinition("r1", "CROSSED_UP", Map.of("left", "CLOSE", "right", "sma"))),
                "r1",
                List.of(new RuleDefinition("r2", "CROSSED_DOWN", Map.of("left", "CLOSE", "right", "sma"))),
                "r2",
                new OrderConfig(10, "MARKET", "INTRADAY", "NSE_EQ"),
                new RiskManagement(2.0, 1.5, "15:15"),
                List.of("11536"),
                LocalDateTime.now(), LocalDateTime.now());
    }
}
