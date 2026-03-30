package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBarSeriesBuilder;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import vpg.cloudtrading.dhan.model.OrderResponse;
import vpg.cloudtrading.dhan.service.OrderManagementService;
import vpg.cloudtrading.dhan.strategy.StrategyMetrics;
import vpg.cloudtrading.dhan.websocket.WebSocketHandler;

/**
 * Property 15: Metrics Invariant After Order
 *
 * For any sequence of order placements by the engine,
 * metrics.totalOrders SHALL equal metrics.successfulOrders + metrics.failedOrders,
 * and each value SHALL be non-negative.
 *
 * Validates: Requirements 11.4
 */
class MetricsInvariantTest {

    @Property(tries = 100)
    void metricsInvariantHoldsAfterOrders(@ForAll("orderOutcomeSequence") List<Boolean> outcomes) {
        OrderManagementService oms = mock(OrderManagementService.class);

        // Configure OMS to succeed or fail based on the outcome sequence
        final int[] callIndex = {0};
        when(oms.placeOrder(any(), any())).thenAnswer(invocation -> {
            int idx = callIndex[0]++;
            if (idx < outcomes.size() && outcomes.get(idx)) {
                OrderResponse resp = new OrderResponse();
                resp.setOrderId("ORD-" + idx);
                return resp;
            } else {
                // Simulate failure — return response without orderId
                return new OrderResponse();
            }
        });

        MarketDataBridge bridge = mock(MarketDataBridge.class);

        // Build a price series that triggers entry then exit repeatedly
        List<Double> prices = buildEntryExitCyclePrices(outcomes.size());
        BarSeries series = buildSeries(prices);
        when(bridge.getBarSeries(EngineTestHelper.INSTRUMENT)).thenReturn(series);

        StrategyDefinition def = EngineTestHelper.simpleSmaCrossoverDefinition("metrics-test");
        Ta4jStrategyEngine engine = new Ta4jStrategyEngine(
                def,
                EngineTestHelper.createIndicatorRegistry(),
                EngineTestHelper.createRuleRegistry(),
                new CompositionExpressionParser(),
                oms, bridge, mock(WebSocketHandler.class));

        engine.initialize(EngineTestHelper.testConfig());
        engine.start();

        for (int i = 0; i < series.getBarCount(); i++) {
            engine.onBarAdded(EngineTestHelper.INSTRUMENT, series.getBar(i));
        }

        StrategyMetrics metrics = engine.getMetrics();

        // Invariant: totalOrders == successfulOrders + failedOrders
        assertThat(metrics.getTotalOrders())
                .as("totalOrders should equal successfulOrders + failedOrders")
                .isEqualTo(metrics.getSuccessfulOrders() + metrics.getFailedOrders());

        // All non-negative
        assertThat(metrics.getTotalOrders()).isGreaterThanOrEqualTo(0);
        assertThat(metrics.getSuccessfulOrders()).isGreaterThanOrEqualTo(0);
        assertThat(metrics.getFailedOrders()).isGreaterThanOrEqualTo(0);

        engine.stop();
    }

    @Provide
    Arbitrary<List<Boolean>> orderOutcomeSequence() {
        // Generate 1-10 boolean outcomes (true = success, false = failure)
        return Arbitraries.of(true, false).list().ofMinSize(1).ofMaxSize(10);
    }

    /**
     * Build prices that cycle between low (entry trigger) and high (exit trigger).
     */
    private List<Double> buildEntryExitCyclePrices(int cycles) {
        List<Double> prices = new ArrayList<>();
        // Baseline: 5 bars at 50
        for (int i = 0; i < 5; i++) {
            prices.add(50.0);
        }
        // Cycles of entry (jump up) then exit (drop down)
        for (int c = 0; c < Math.max(cycles, 2); c++) {
            prices.add(80.0); // cross above SMA → entry
            prices.add(82.0);
            prices.add(30.0); // cross below SMA → exit
            prices.add(28.0);
        }
        return prices;
    }

    private BarSeries buildSeries(List<Double> closePrices) {
        BarSeries series = new BaseBarSeriesBuilder().withName("test").build();
        ZonedDateTime time = ZonedDateTime.of(2025, 1, 15, 9, 30, 0, 0, EngineTestHelper.IST);
        for (double close : closePrices) {
            series.barBuilder()
                    .timePeriod(Duration.ofMinutes(1))
                    .endTime(time.toInstant())
                    .openPrice(close)
                    .highPrice(close + 1)
                    .lowPrice(close - 1)
                    .closePrice(close)
                    .volume(1000.0)
                    .add();
            time = time.plusMinutes(1);
        }
        return series;
    }
}
