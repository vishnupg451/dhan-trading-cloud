package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.LocalDateTime;

public record StrategyDefinitionSummary(
    String strategyId,
    String strategyName,
    String description,
    LocalDateTime createdAt,
    LocalDateTime updatedAt
) {}
