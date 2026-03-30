package vpg.cloudtrading.dhan.controller;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import vpg.cloudtrading.dhan.strategy.StrategyRegistry;
import vpg.cloudtrading.dhan.strategy.ta4j.StrategyDefinition;
import vpg.cloudtrading.dhan.strategy.ta4j.StrategyDefinitionStore;
import vpg.cloudtrading.dhan.strategy.ta4j.StrategyDefinitionSummary;
import vpg.cloudtrading.dhan.strategy.ta4j.StrategyDefinitionValidator;
import vpg.cloudtrading.dhan.strategy.ta4j.Ta4jStrategyEngine;
import vpg.cloudtrading.dhan.strategy.ta4j.Ta4jStrategyEngineFactory;
import vpg.cloudtrading.dhan.strategy.ta4j.ValidationResult;

/**
 * REST controller for CRUD operations on strategy definitions.
 * Separate from StrategyController which handles strategy lifecycle.
 */
@RestController
@RequestMapping("/api/strategy-definitions")
public class StrategyDefinitionController {

    private static final Logger logger = LoggerFactory.getLogger(StrategyDefinitionController.class);

    private final StrategyDefinitionValidator validator;
    private final StrategyDefinitionStore store;
    private final StrategyRegistry strategyRegistry;
    private final StrategyController strategyController;
    private final Ta4jStrategyEngineFactory engineFactory;

    public StrategyDefinitionController(StrategyDefinitionValidator validator,
                                        StrategyDefinitionStore store,
                                        StrategyRegistry strategyRegistry,
                                        StrategyController strategyController,
                                        Ta4jStrategyEngineFactory engineFactory) {
        this.validator = validator;
        this.store = store;
        this.strategyRegistry = strategyRegistry;
        this.strategyController = strategyController;
        this.engineFactory = engineFactory;
    }

    /**
     * Create a new strategy definition.
     * Validates, persists, and registers in StrategyRegistry.
     */
    @PostMapping
    public ResponseEntity<?> createDefinition(@RequestBody StrategyDefinition definition) {
        logger.info("Creating strategy definition: {}", definition != null ? definition.strategyId() : "null");

        ValidationResult result = validator.validate(definition);
        if (!result.valid()) {
            logger.warn("Validation failed for strategy definition: {}", result.errors());
            return ResponseEntity.badRequest().body(Map.of("errors", result.errors()));
        }

        // Stamp timestamps
        StrategyDefinition toSave = withTimestamps(definition, LocalDateTime.now(), LocalDateTime.now());

        try {
            store.save(toSave);
            registerInStrategyRegistry(toSave);
            logger.info("Strategy definition created: {}", toSave.strategyId());
            return ResponseEntity.status(HttpStatus.CREATED).body(toSummary(toSave));
        } catch (Exception e) {
            logger.error("Failed to create strategy definition: {}", definition.strategyId(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to create strategy definition: " + e.getMessage()));
        }
    }

    /**
     * List all strategy definitions with summary metadata.
     */
    @GetMapping
    public ResponseEntity<List<StrategyDefinitionSummary>> listDefinitions() {
        logger.debug("Listing all strategy definitions");
        List<StrategyDefinitionSummary> summaries = store.listAll();
        return ResponseEntity.ok(summaries);
    }

    /**
     * Get a complete strategy definition by ID.
     */
    @GetMapping("/{strategyId}")
    public ResponseEntity<?> getDefinition(@PathVariable String strategyId) {
        logger.debug("Fetching strategy definition: {}", strategyId);

        Optional<StrategyDefinition> loaded = store.load(strategyId);
        if (loaded.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Strategy definition not found: " + strategyId));
        }
        return ResponseEntity.ok(loaded.get());
    }

    /**
     * Update an existing strategy definition.
     * Validates the updated definition before persisting.
     */
    @PutMapping("/{strategyId}")
    public ResponseEntity<?> updateDefinition(@PathVariable String strategyId,
                                               @RequestBody StrategyDefinition definition) {
        logger.info("Updating strategy definition: {}", strategyId);

        Optional<StrategyDefinition> existing = store.load(strategyId);
        if (existing.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Strategy definition not found: " + strategyId));
        }

        ValidationResult result = validator.validate(definition);
        if (!result.valid()) {
            logger.warn("Validation failed for update of {}: {}", strategyId, result.errors());
            return ResponseEntity.badRequest().body(Map.of("errors", result.errors()));
        }

        StrategyDefinition toSave = withTimestamps(definition,
                existing.get().createdAt(), LocalDateTime.now());

        try {
            store.save(toSave);
            registerInStrategyRegistry(toSave);
            logger.info("Strategy definition updated: {}", strategyId);
            return ResponseEntity.ok(toSummary(toSave));
        } catch (Exception e) {
            logger.error("Failed to update strategy definition: {}", strategyId, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to update strategy definition: " + e.getMessage()));
        }
    }

    /**
     * Delete a strategy definition.
     * Rejects if any active strategy instance is using it.
     */
    @DeleteMapping("/{strategyId}")
    public ResponseEntity<?> deleteDefinition(@PathVariable String strategyId) {
        logger.info("Deleting strategy definition: {}", strategyId);

        Optional<StrategyDefinition> existing = store.load(strategyId);
        if (existing.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Strategy definition not found: " + strategyId));
        }

        if (strategyController.isStrategyActive(strategyId)) {
            logger.warn("Cannot delete active strategy definition: {}", strategyId);
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "Cannot delete strategy definition with active instance: " + strategyId));
        }

        try {
            store.delete(strategyId);
            strategyRegistry.unregisterStrategy(strategyId);
            logger.info("Strategy definition deleted: {}", strategyId);
            return ResponseEntity.noContent().build();
        } catch (Exception e) {
            logger.error("Failed to delete strategy definition: {}", strategyId, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to delete strategy definition: " + e.getMessage()));
        }
    }

    private void registerInStrategyRegistry(StrategyDefinition definition) {
        Ta4jStrategyEngine engine = engineFactory.create(definition);
        strategyRegistry.registerStrategyInstance(definition.strategyId(), engine);
    }

    private StrategyDefinitionSummary toSummary(StrategyDefinition def) {
        return new StrategyDefinitionSummary(
                def.strategyId(), def.strategyName(), def.description(),
                def.createdAt(), def.updatedAt());
    }

    private StrategyDefinition withTimestamps(StrategyDefinition def,
                                               LocalDateTime createdAt, LocalDateTime updatedAt) {
        return new StrategyDefinition(
                def.strategyId(), def.strategyName(), def.description(), def.barPeriod(),
                def.indicators(), def.entryRules(), def.entryComposition(),
                def.exitRules(), def.exitComposition(), def.orderConfig(),
                def.riskManagement(), def.universe(), createdAt, updatedAt);
    }
}
