package vpg.cloudtrading.dhan.strategy.ta4j;

public record ValidationError(
    String field,
    String message
) {}
