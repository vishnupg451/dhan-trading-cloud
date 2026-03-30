package vpg.cloudtrading.dhan.strategy.ta4j;

import java.util.Map;

public record IndicatorDefinition(
    String id,
    String type,
    Map<String, Object> params,
    String source
) {}
