package vpg.cloudtrading.dhan.initializer;

import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import vpg.cloudtrading.dhan.strategy.StrategyRegistry;
import vpg.cloudtrading.dhan.strategy.ta4j.StrategyDefinition;
import vpg.cloudtrading.dhan.strategy.ta4j.StrategyDefinitionStore;
import vpg.cloudtrading.dhan.strategy.ta4j.StrategyDefinitionSummary;
import vpg.cloudtrading.dhan.strategy.ta4j.Ta4jStrategyEngine;
import vpg.cloudtrading.dhan.strategy.ta4j.Ta4jStrategyEngineFactory;

/**
 * Loads all stored strategy definitions on startup and registers them
 * as instance-based strategies in the StrategyRegistry.
 * Runs after StrategyInitializer (which registers class-based strategies).
 */
@Component
@Order(2)
public class Ta4jStrategyDefinitionInitializer implements CommandLineRunner {

    private static final Logger logger = LoggerFactory.getLogger(Ta4jStrategyDefinitionInitializer.class);

    private final StrategyDefinitionStore store;
    private final Ta4jStrategyEngineFactory engineFactory;
    private final StrategyRegistry strategyRegistry;

    public Ta4jStrategyDefinitionInitializer(StrategyDefinitionStore store,
                                              Ta4jStrategyEngineFactory engineFactory,
                                              StrategyRegistry strategyRegistry) {
        this.store = store;
        this.engineFactory = engineFactory;
        this.strategyRegistry = strategyRegistry;
    }

    @Override
    public void run(String... args) {
        logger.info("Loading stored ta4j strategy definitions...");

        int registered = 0;
        int failed = 0;

        try {
            List<StrategyDefinitionSummary> summaries = store.listAll();
            logger.info("Found {} stored strategy definitions", summaries.size());

            for (StrategyDefinitionSummary summary : summaries) {
                try {
                    Optional<StrategyDefinition> loaded = store.load(summary.strategyId());
                    if (loaded.isEmpty()) {
                        logger.warn("Strategy definition not found during load: {}", summary.strategyId());
                        failed++;
                        continue;
                    }

                    StrategyDefinition definition = loaded.get();
                    Ta4jStrategyEngine engine = engineFactory.create(definition);
                    strategyRegistry.registerStrategyInstance(definition.strategyId(), engine);
                    registered++;

                } catch (Exception e) {
                    logger.error("Failed to load/register strategy definition: {}", summary.strategyId(), e);
                    failed++;
                }
            }
        } catch (Exception e) {
            logger.error("Failed to list strategy definitions from store", e);
        }

        logger.info("Ta4j strategy initialization complete: {} registered, {} failed", registered, failed);
    }
}
