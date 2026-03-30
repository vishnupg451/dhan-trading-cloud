package vpg.cloudtrading.dhan.controller;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import vpg.cloudtrading.dhan.strategy.StrategyRegistry;
import vpg.cloudtrading.dhan.strategy.ta4j.IndicatorDefinition;
import vpg.cloudtrading.dhan.strategy.ta4j.OrderConfig;
import vpg.cloudtrading.dhan.strategy.ta4j.RiskManagement;
import vpg.cloudtrading.dhan.strategy.ta4j.RuleDefinition;
import vpg.cloudtrading.dhan.strategy.ta4j.StrategyDefinition;
import vpg.cloudtrading.dhan.strategy.ta4j.StrategyDefinitionStore;
import vpg.cloudtrading.dhan.strategy.ta4j.StrategyDefinitionSummary;
import vpg.cloudtrading.dhan.strategy.ta4j.StrategyDefinitionValidator;
import vpg.cloudtrading.dhan.strategy.ta4j.Ta4jStrategyEngine;
import vpg.cloudtrading.dhan.strategy.ta4j.Ta4jStrategyEngineFactory;
import vpg.cloudtrading.dhan.strategy.ta4j.ValidationError;
import vpg.cloudtrading.dhan.strategy.ta4j.ValidationResult;

/**
 * Unit tests for StrategyDefinitionController HTTP responses.
 * Validates: Requirements 8.1, 8.2, 8.3, 8.4, 8.5, 8.6
 */
class StrategyDefinitionControllerTest {

    private StrategyDefinitionValidator validator;
    private StrategyDefinitionStore store;
    private StrategyRegistry registry;
    private StrategyController strategyController;
    private Ta4jStrategyEngineFactory engineFactory;
    private StrategyDefinitionController controller;

    @BeforeEach
    void setUp() {
        validator = mock(StrategyDefinitionValidator.class);
        store = mock(StrategyDefinitionStore.class);
        registry = mock(StrategyRegistry.class);
        strategyController = mock(StrategyController.class);
        engineFactory = mock(Ta4jStrategyEngineFactory.class);
        when(engineFactory.create(any())).thenReturn(mock(Ta4jStrategyEngine.class));
        controller = new StrategyDefinitionController(validator, store, registry, strategyController, engineFactory);
    }

    // --- POST (create) ---

    @Test
    void postReturns201OnValidDefinition() {
        StrategyDefinition def = createDefinition("test-1");
        when(validator.validate(any())).thenReturn(new ValidationResult(true, List.of()));

        ResponseEntity<?> response = controller.createDefinition(def);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        verify(store).save(any());
    }

    @Test
    void postReturns400OnInvalidDefinition() {
        StrategyDefinition def = createDefinition("bad");
        List<ValidationError> errors = List.of(
                new ValidationError("strategyId", "strategyId is required"),
                new ValidationError("indicators", "indicators must not be empty"));
        when(validator.validate(any())).thenReturn(new ValidationResult(false, errors));

        ResponseEntity<?> response = controller.createDefinition(def);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        verify(store, never()).save(any());
        // Body should contain the errors list
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertNotNull(body);
        assertNotNull(body.get("errors"));
    }

    // --- GET (by id) ---

    @Test
    void getReturns200WhenFound() {
        StrategyDefinition def = createDefinition("found-1");
        when(store.load("found-1")).thenReturn(Optional.of(def));

        ResponseEntity<?> response = controller.getDefinition("found-1");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(def, response.getBody());
    }

    @Test
    void getReturns404WhenNotFound() {
        when(store.load("missing")).thenReturn(Optional.empty());

        ResponseEntity<?> response = controller.getDefinition("missing");

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
    }

    // --- GET (list) ---

    @Test
    void listReturns200WithSummaries() {
        List<StrategyDefinitionSummary> summaries = List.of(
                new StrategyDefinitionSummary("s1", "Strategy 1", "desc", LocalDateTime.now(), LocalDateTime.now()));
        when(store.listAll()).thenReturn(summaries);

        ResponseEntity<List<StrategyDefinitionSummary>> response = controller.listDefinitions();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(1, response.getBody().size());
    }

    // --- PUT (update) ---

    @Test
    void putReturns200OnValidUpdate() {
        StrategyDefinition existing = createDefinition("upd-1");
        StrategyDefinition updated = createDefinition("upd-1");
        when(store.load("upd-1")).thenReturn(Optional.of(existing));
        when(validator.validate(any())).thenReturn(new ValidationResult(true, List.of()));

        ResponseEntity<?> response = controller.updateDefinition("upd-1", updated);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(store).save(any());
    }

    @Test
    void putReturns404WhenNotFound() {
        when(store.load("missing")).thenReturn(Optional.empty());

        ResponseEntity<?> response = controller.updateDefinition("missing", createDefinition("missing"));

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        verify(store, never()).save(any());
    }

    @Test
    void putReturns400OnInvalidUpdate() {
        StrategyDefinition existing = createDefinition("upd-bad");
        when(store.load("upd-bad")).thenReturn(Optional.of(existing));
        when(validator.validate(any())).thenReturn(new ValidationResult(false,
                List.of(new ValidationError("indicators", "indicators must not be empty"))));

        ResponseEntity<?> response = controller.updateDefinition("upd-bad", createDefinition("upd-bad"));

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        verify(store, never()).save(any());
    }

    // --- DELETE ---

    @Test
    void deleteReturns204WhenInactive() {
        when(store.load("del-1")).thenReturn(Optional.of(createDefinition("del-1")));
        when(strategyController.isStrategyActive("del-1")).thenReturn(false);

        ResponseEntity<?> response = controller.deleteDefinition("del-1");

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        verify(store).delete("del-1");
        verify(registry).unregisterStrategy("del-1");
    }

    @Test
    void deleteReturns404WhenNotFound() {
        when(store.load("missing")).thenReturn(Optional.empty());

        ResponseEntity<?> response = controller.deleteDefinition("missing");

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        verify(store, never()).delete(anyString());
    }

    @Test
    void deleteReturns409WhenActive() {
        when(store.load("active-1")).thenReturn(Optional.of(createDefinition("active-1")));
        when(strategyController.isStrategyActive("active-1")).thenReturn(true);

        ResponseEntity<?> response = controller.deleteDefinition("active-1");

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        verify(store, never()).delete(anyString());
    }

    // --- Helper ---

    private StrategyDefinition createDefinition(String strategyId) {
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
