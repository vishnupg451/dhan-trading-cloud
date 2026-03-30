package vpg.cloudtrading.dhan.strategy.ta4j;

import java.util.List;

public record IndicatorMetadata(
    String type,
    String description,
    List<ParamMetadata> requiredParams
) {}
