package vpg.cloudtrading.dhan.strategy;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Configuration for a trading strategy.
 * Contains all parameters needed to initialize and run a strategy.
 */
public class StrategyConfig {
    
    private String clientId;
    private String strategyId;
    private List<String> universe;
    private Map<String, Object> parameters;
    private LocalDateTime assignedAt;
    private boolean enabled;
    
    public StrategyConfig() {
        this.parameters = new HashMap<>();
        this.enabled = true;
    }
    
    public StrategyConfig(String clientId, String strategyId, List<String> universe) {
        this();
        this.clientId = clientId;
        this.strategyId = strategyId;
        this.universe = universe;
        this.assignedAt = LocalDateTime.now();
    }
    
    public String getClientId() {
        return clientId;
    }
    
    public void setClientId(String clientId) {
        this.clientId = clientId;
    }
    
    public String getStrategyId() {
        return strategyId;
    }
    
    public void setStrategyId(String strategyId) {
        this.strategyId = strategyId;
    }
    
    public List<String> getUniverse() {
        return universe;
    }
    
    public void setUniverse(List<String> universe) {
        this.universe = universe;
    }
    
    public Map<String, Object> getParameters() {
        return parameters;
    }
    
    public void setParameters(Map<String, Object> parameters) {
        this.parameters = parameters;
    }
    
    public LocalDateTime getAssignedAt() {
        return assignedAt;
    }
    
    public void setAssignedAt(LocalDateTime assignedAt) {
        this.assignedAt = assignedAt;
    }
    
    public boolean isEnabled() {
        return enabled;
    }
    
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
    
    /**
     * Get a parameter value by key.
     * @param key parameter key
     * @return parameter value or null if not found
     */
    public Object getParameter(String key) {
        return parameters.get(key);
    }
    
    /**
     * Get a parameter value with type casting.
     * @param key parameter key
     * @param type expected type
     * @param <T> type parameter
     * @return parameter value cast to type, or null if not found
     */
    @SuppressWarnings("unchecked")
    public <T> T getParameter(String key, Class<T> type) {
        Object value = parameters.get(key);
        if (value == null) {
            return null;
        }
        return (T) value;
    }
    
    /**
     * Get a parameter value with default.
     * @param key parameter key
     * @param defaultValue default value if not found
     * @param <T> type parameter
     * @return parameter value or default
     */
    @SuppressWarnings("unchecked")
    public <T> T getParameterOrDefault(String key, T defaultValue) {
        Object value = parameters.get(key);
        if (value == null) {
            return defaultValue;
        }
        return (T) value;
    }
    
    /**
     * Set a parameter value.
     * @param key parameter key
     * @param value parameter value
     */
    public void setParameter(String key, Object value) {
        parameters.put(key, value);
    }
    
    /**
     * Check if a parameter exists.
     * @param key parameter key
     * @return true if parameter exists
     */
    public boolean hasParameter(String key) {
        return parameters.containsKey(key);
    }
}
