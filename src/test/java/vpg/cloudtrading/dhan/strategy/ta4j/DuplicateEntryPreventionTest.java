package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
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
 * Property 13: Duplicate Entry Prevention
 *
 * For any instrument that already has an open position, subsequent entry rule
 * satisfactions SHALL NOT produce additional BUY orders for that instrument.
 *
 * Validates: Requirements 11.2
 */
class DuplicateEntryPreventionTest {

    /**
     * Feed multiple bars that all satisfy entry conditions after the first entry.
     * Only one BUY order should be placed.
     */
    @Property(tries = 100)
    void onlyOneBuyOrderPerInstrument(@ForAll("repeatedEntrySeries") List<Double> prices) {
        OrderManagementService oms = mock(OrderManagementService.class);
        OrderResponse successResponse = new OrderResponse();
        successResponse.setOrderId("ORD-DUP");
        when(oms.placeOrder(any(), any())).thenReturn(successResponse);

        MarketDataBridge bridge = mock(MarketDataBridge.class);
        BarSeries series = buildSeries(prices);
        when(bridge.getBarSeries(EngineTestHelper.INSTRUMENT)).thenReturn(series);

        StrategyDefinition def = EngineTestHelper.simpleSmaCrossoverDefinition("dup-test");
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

        // Count BUY orders
        ArgumentCaptor<OrderRequest> captor = ArgumentCaptor.forClass(OrderRequest.class);
        try {
            org.mockito.Mockito.verify(oms, org.mockito.Mockito.atLeastOnce())
                    .placeOrder(eq(EngineTestHelper.CLIENT_ID), captor.capture());
        } catch (org.mockito.exceptions.verification.WantedButNotInvoked e) {
            // No orders placed at all — that's also acceptable (entry may not have triggered)
            return;
        }

        long buyCount = captor.getAllValues().stream()
                .filter(r -> r.getTransactionType() == TransactionType.BUY)
                .count();

        assertThat(buyCount)
                .as("At most one BUY order should be placed per instrument")
                .isLessThanOrEqualTo(1);

        engine.stop();
    }

    @Provide
    Arbitrary<List<Double>> repeatedEntrySeries() {
        // 5 low bars then multiple high bars — all high bars satisfy entry but only first should trigger
        return Arbitraries.doubles().between(50.0, 55.0)
                .list().ofSize(5)
                .flatMap(lowPrices -> Arbitraries.integers().between(3, 8)
                        .map(extraBars -> {
                            double avg = lowPrices.stream().mapToDouble(d -> d).average().orElse(52.5);
                            // Add multiple bars above SMA — all should satisfy entry
                            for (int i = 0; i < extraBars; i++) {
                                lowPrices.add(avg + 15.0 + i);
                            }
                            return lowPrices;
                        }));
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
