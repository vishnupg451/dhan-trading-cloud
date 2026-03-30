package vpg.cloudtrading.dhan.strategy.ta4j;

public record OrderConfig(
    int quantity,
    String orderType,
    String productType,
    String exchangeSegment
) {}
