package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.LocalDateTime;
import java.util.List;

public record StrategyDefinition(
    String strategyId,
    String strategyName,
    String description,
    String barPeriod,
    List<IndicatorDefinition> indicators,
    List<RuleDefinition> entryRules,
    String entryComposition,
    List<RuleDefinition> exitRules,
    String exitComposition,
    OrderConfig orderConfig,
    RiskManagement riskManagement,
    List<String> universe,
    LocalDateTime createdAt,
    LocalDateTime updatedAt
) {}
