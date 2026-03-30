package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBarSeriesBuilder;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import vpg.cloudtrading.dhan.model.OrderRequest;
import vpg.cloudtrading.dhan.model.OrderResponse;
import vpg.cloudtrading.dhan.model.TransactionType;
import vpg.cloudtrading.dhan.service.OrderManagementService;
import vpg.cloudtrading.dhan.websocket.WebSocketHandler;

/**
 * Property 20: Risk Management Stop-Loss Enforcement
 *
 * For any Ta4jStrategyEngine in RUNNING status with an open position and a
 * configured stopLossPercent, when the price drops by at least stopLossPercent
 * from the entry price, the engine SHALL place a SELL order to close the position.
 *
 * Validates: Requirements 11.5
 */
class StopLossEnforcementTest {

    /**
     * Bars are added incrementally so the entry crossing is detected at its
     * actual bar index, opening a position. Then the price drops beyond the
     * stop-loss threshold, triggering a SELL.
     */
    @Property(tries = 100)
    void stopLossTriggersExitWhenPriceDrops(@ForAll("stopLossPercents") double stopLossPercent) {
        OrderManagementService oms = mock(OrderManagementService.class);
        OrderResponse successResponse = new OrderResponse();
        successResponse.setOrderId("ORD-SL");
        when(oms.placeOrder(any(), any())).thenReturn(successResponse);

        MarketDataBridge bridge = mock(MarketDataBridge.class);

        RiskManagement risk = new RiskManagement(stopLossPercent, null, null);
        StrategyDefinition def = EngineTestHelper.simpleSmaCrossoverDefinition("stoploss-test", risk);

        BarSeries series = new BaseBarSeriesBuilder().withName("test").build();
        when(bridge.getBarSeries(EngineTestHelper.INSTRUMENT)).thenReturn(series);

        double basePrice = 50.0;
        double jump = 30.0;
        double entryPrice = basePrice + jump; // 80.0
        double dropPrice = entryPrice * (1.0 - (stopLossPercent + 2.0) / 100.0);

        List<Double> prices = new ArrayList<>();
        // 6 stable bars
        for (int i = 0; i < 6; i++) prices.add(basePrice);
        // Dip bar (close < SMA for CrossedUp strict inequality)
        prices.add(basePrice - 1.0);
        // Entry trigger
        prices.add(entryPrice);
        // Stay at entry price (position open)
        prices.add(entryPrice);
        // Drop to trigger stop-loss
        prices.add(dropPrice);

        Ta4jStrategyEngine engine = new Ta4jStrategyEngine(
                def,
                EngineTestHelper.createIndicatorRegistry(),
                EngineTestHelper.createRuleRegistry(),
                new CompositionExpressionParser(),
                oms, bridge, mock(WebSocketHandler.class));

        engine.initialize(EngineTestHelper.testConfig());
        engine.start();

        // Add bars incrementally
        ZonedDateTime time = ZonedDateTime.of(2025, 1, 15, 9, 30, 0, 0, EngineTestHelper.IST);
        for (double close : prices) {
            series.barBuilder()
                    .timePeriod(Duration.ofMinutes(1))
                    .endTime(time.toInstant())
                    .openPrice(close)
                    .highPrice(close + 0.5)
                    .lowPrice(close - 0.5)
                    .closePrice(close)
                    .volume(1000.0)
                    .add();
            engine.onBarAdded(EngineTestHelper.INSTRUMENT, series.getLastBar());
            time = time.plusMinutes(1);
        }

        ArgumentCaptor<OrderRequest> captor = ArgumentCaptor.forClass(OrderRequest.class);
        verify(oms, atLeastOnce()).placeOrder(eq(EngineTestHelper.CLIENT_ID), captor.capture());

        boolean hasSell = captor.getAllValues().stream()
                .anyMatch(r -> r.getTransactionType() == TransactionType.SELL);

        assertThat(hasSell)
                .as("Stop-loss should trigger a SELL order when price drops by %s%%", stopLossPercent)
                .isTrue();

        engine.stop();
    }

    @Provide
    Arbitrary<Double> stopLossPercents() {
        return Arbitraries.doubles().between(1.0, 10.0);
    }
}
