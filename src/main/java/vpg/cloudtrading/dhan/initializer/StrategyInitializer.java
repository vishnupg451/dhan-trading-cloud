package vpg.cloudtrading.dhan.initializer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import vpg.cloudtrading.dhan.strategy.BuyAndHoldStrategy;
import vpg.cloudtrading.dhan.strategy.StrategyRegistry;

/**
 * Initializer for registering class-based trading strategies on application startup.
 * Runs before Ta4jStrategyDefinitionInitializer.
 */
@Component
@Order(1)
public class StrategyInitializer implements CommandLineRunner {
    
    private static final Logger logger = LoggerFactory.getLogger(StrategyInitializer.class);
    
    private final StrategyRegistry strategyRegistry;
    
    public StrategyInitializer(StrategyRegistry strategyRegistry) {
        this.strategyRegistry = strategyRegistry;
    }
    
    @Override
    public void run(String... args) {
        logger.info("Registering trading strategies...");
        
        try {
            // Register BuyAndHoldStrategy
            strategyRegistry.registerStrategy(BuyAndHoldStrategy.class);
            
            logger.info("Successfully registered {} strategies", strategyRegistry.getStrategyCount());
            
        } catch (Exception e) {
            logger.error("Failed to register strategies", e);
        }
    }
}
