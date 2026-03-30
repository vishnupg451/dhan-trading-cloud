package vpg.cloudtrading.dhan.strategy;

/**
 * Enum representing the status of a trading strategy.
 */
public enum StrategyStatus {
    /**
     * Strategy is initialized but not started.
     */
    CREATED,
    
    /**
     * Strategy is actively running and placing orders.
     */
    RUNNING,
    
    /**
     * Strategy is temporarily paused.
     */
    PAUSED,
    
    /**
     * Strategy has been stopped.
     */
    STOPPED,
    
    /**
     * Strategy encountered an error.
     */
    ERROR
}