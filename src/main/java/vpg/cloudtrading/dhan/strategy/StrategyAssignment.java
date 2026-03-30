package vpg.cloudtrading.dhan.strategy;

import java.util.List;
import java.util.Map;

/**
 * Immutable record representing a client's strategy assignment.
 * Persisted to Parameter Store for cross-restart recovery.
 */
public record StrategyAssignment(
    String clientId,
    String strategyId,
    List<String> universe,
    Map<String, Object> parameters
) {}
