package vpg.cloudtrading.dhan.strategy;

/**
 * Interface for trading strategies.
 * Implement this interface to create custom trading strategies.
 */
public interface TradingStrategy {
    
    /**
     * Get the unique identifier for this strategy.
     * @return strategy ID
     */
    String getStrategyId();
    
    /**
     * Get the display name for this strategy.
     * @return strategy name
     */
    String getStrategyName();
    
    /**
     * Get a description of what this strategy does.
     * @return strategy description
     */
    String getDescription();
    
    /**
     * Initialize the strategy with configuration.
     * Called once when strategy is assigned to a client.
     * @param config strategy configuration
     */
    void initialize(StrategyConfig config);
    
    /**
     * Start the strategy execution.
     * Called when strategy should begin trading.
     */
    void start();
    
    /**
     * Stop the strategy execution.
     * Called when strategy should stop trading.
     */
    void stop();
    
    /**
     * Pause the strategy temporarily.
     * Strategy state is preserved but no new orders are placed.
     */
    void pause();
    
    /**
     * Resume a paused strategy.
     */
    void resume();
    
    /**
     * Check if the strategy is currently running.
     * @return true if running
     */
    boolean isRunning();
    
    /**
     * Get the current status of the strategy.
     * @return strategy status
     */
    StrategyStatus getStatus();
    
    /**
     * Get strategy metrics.
     * @return strategy metrics
     */
    StrategyMetrics getMetrics();
    
    /**
     * Clean up resources when strategy is removed.
     */
    void destroy();
}