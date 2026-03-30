package vpg.cloudtrading.dhan.strategy;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import vpg.cloudtrading.dhan.service.OrderManagementService;

/**
 * Registry for managing trading strategy implementations.
 * Provides strategy registration, lookup, and instantiation capabilities.
 */
@Component
public class StrategyRegistry {
    
    private static final Logger logger = LoggerFactory.getLogger(StrategyRegistry.class);
    
    private final OrderManagementService orderManagementService;
    
    /**
     * Map of strategy ID to strategy class.
     * Thread-safe for concurrent access.
     */
    private final Map<String, Class<? extends TradingStrategy>> strategies = new ConcurrentHashMap<>();

    /**
     * Map of strategy ID to pre-built strategy instances (for ta4j JSON-defined strategies).
     */
    private final Map<String, TradingStrategy> strategyInstances = new ConcurrentHashMap<>();
    
    public StrategyRegistry(OrderManagementService orderManagementService) {
        this.orderManagementService = orderManagementService;
    }
    
    /**
     * Register a strategy implementation.
     * 
     * @param strategyClass the strategy class to register
     * @throws IllegalArgumentException if strategy ID is null or already registered
     */
    public void registerStrategy(Class<? extends TradingStrategy> strategyClass) {
        try {
            // Instantiate temporarily to get strategy ID
            TradingStrategy instance = instantiateStrategy(strategyClass);
            String strategyId = instance.getStrategyId();
            
            if (strategyId == null || strategyId.trim().isEmpty()) {
                throw new IllegalArgumentException("Strategy ID cannot be null or empty");
            }
            
            if (strategies.containsKey(strategyId)) {
                logger.warn("Strategy with ID '{}' is already registered. Overwriting.", strategyId);
            }
            
            strategies.put(strategyId, strategyClass);
            logger.info("Registered strategy: {} ({})", instance.getStrategyName(), strategyId);
            
        } catch (ReflectiveOperationException e) {
            logger.error("Failed to register strategy class: {}", strategyClass.getName(), e);
            throw new IllegalArgumentException("Failed to register strategy: " + e.getMessage(), e);
        }
    }
    
    /**
     * Look up a strategy class by ID.
     * 
     * @param strategyId the strategy ID
     * @return Optional containing the strategy class if found
     */
    public Optional<Class<? extends TradingStrategy>> getStrategyClass(String strategyId) {
        return Optional.ofNullable(strategies.get(strategyId));
    }
    
    /**
     * Register a pre-built strategy instance (e.g., ta4j JSON-defined strategies).
     *
     * @param strategyId the strategy ID
     * @param instance the strategy instance
     */
    public void registerStrategyInstance(String strategyId, TradingStrategy instance) {
        if (strategyId == null || strategyId.trim().isEmpty()) {
            throw new IllegalArgumentException("Strategy ID cannot be null or empty");
        }
        strategyInstances.put(strategyId, instance);
        logger.info("Registered strategy instance: {}", strategyId);
    }

    /**
     * Unregister a strategy instance.
     *
     * @param strategyId the strategy ID to unregister
     */
    public void unregisterStrategyInstance(String strategyId) {
        if (strategyInstances.remove(strategyId) != null) {
            logger.info("Unregistered strategy instance: {}", strategyId);
        }
    }

    /**
     * Create a new instance of a strategy by ID.
     * Checks instance-based strategies first, then falls back to class-based reflection.
     * 
     * @param strategyId the strategy ID
     * @return new strategy instance
     * @throws IllegalArgumentException if strategy not found or instantiation fails
     */
    public TradingStrategy createStrategy(String strategyId) {
        // Check instance-based strategies first
        TradingStrategy instance = strategyInstances.get(strategyId);
        if (instance != null) {
            logger.debug("Returning instance-based strategy: {}", strategyId);
            return instance;
        }

        Class<? extends TradingStrategy> strategyClass = strategies.get(strategyId);
        
        if (strategyClass == null) {
            throw new IllegalArgumentException("Strategy not found: " + strategyId);
        }
        
        try {
            TradingStrategy strategy = instantiateStrategy(strategyClass);
            logger.debug("Created new instance of strategy: {}", strategyId);
            return strategy;
        } catch (ReflectiveOperationException e) {
            logger.error("Failed to instantiate strategy: {}", strategyId, e);
            throw new IllegalArgumentException("Failed to instantiate strategy: " + e.getMessage(), e);
        }
    }
    
    /**
     * Instantiate a strategy with dependency injection.
     * Handles different constructor signatures.
     */
    private TradingStrategy instantiateStrategy(Class<? extends TradingStrategy> strategyClass) 
            throws ReflectiveOperationException {
        // Try constructor with OrderManagementService first (for BuyAndHoldStrategy)
        try {
            return strategyClass.getDeclaredConstructor(OrderManagementService.class)
                .newInstance(orderManagementService);
        } catch (NoSuchMethodException e) {
            // Fall back to no-arg constructor for other strategies
            return strategyClass.getDeclaredConstructor().newInstance();
        }
    }
    
    /**
     * Check if a strategy is registered (class-based or instance-based).
     * 
     * @param strategyId the strategy ID
     * @return true if strategy is registered
     */
    public boolean isRegistered(String strategyId) {
        return strategies.containsKey(strategyId) || strategyInstances.containsKey(strategyId);
    }
    
    /**
     * Get all registered strategy IDs.
     * 
     * @return map of strategy ID to strategy class
     */
    public Map<String, Class<? extends TradingStrategy>> getAllStrategies() {
        return Map.copyOf(strategies);
    }
    
    /**
     * Unregister a strategy (class-based).
     * For instance-based strategies, use {@link #unregisterStrategyInstance(String)}.
     * 
     * @param strategyId the strategy ID to unregister
     * @return true if strategy was removed
     */
    public boolean unregisterStrategy(String strategyId) {
        boolean removedClass = strategies.remove(strategyId) != null;
        boolean removedInstance = strategyInstances.remove(strategyId) != null;
        if (removedClass || removedInstance) {
            logger.info("Unregistered strategy: {}", strategyId);
            return true;
        }
        return false;
    }
    
    /**
     * Get the count of registered strategies (class-based + instance-based).
     * 
     * @return number of registered strategies
     */
    public int getStrategyCount() {
        return strategies.size() + strategyInstances.size();
    }

    /**
     * Get all instance-based strategies.
     *
     * @return unmodifiable map of strategy ID to instance
     */
    public Map<String, TradingStrategy> getAllStrategyInstances() {
        return Map.copyOf(strategyInstances);
    }
}
