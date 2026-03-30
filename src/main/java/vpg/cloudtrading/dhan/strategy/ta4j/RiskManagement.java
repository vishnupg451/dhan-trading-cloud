package vpg.cloudtrading.dhan.strategy.ta4j;

public record RiskManagement(
    Double stopLossPercent,
    Double trailingStopPercent,
    String squareOffTime
) {}
