package vpg.cloudtrading.dhan.strategy.ta4j;

import java.util.List;

public record RuleMetadata(
    String type,
    String description,
    List<ParamMetadata> requiredParams
) {}
