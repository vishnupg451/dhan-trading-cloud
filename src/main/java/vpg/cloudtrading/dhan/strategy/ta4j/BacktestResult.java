package vpg.cloudtrading.dhan.strategy.ta4j;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record BacktestResult(
    String strategyId,
    int totalTrades,
    int winningTrades,
    int losingTrades,
    BigDecimal totalProfitLoss,
    BigDecimal maxDrawdown,
    BigDecimal sharpeRatio,
    BigDecimal profitFactor,
    LocalDateTime executedAt
) {}
