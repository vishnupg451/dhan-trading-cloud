package vpg.cloudtrading.dhan.strategy.ta4j;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import vpg.cloudtrading.dhan.model.DepthData;
import vpg.cloudtrading.dhan.model.DepthLevel;

/**
 * Property 9: Depth Data Store Update
 *
 * For any DepthData received by the MarketDataBridge, calling
 * getLatestDepth(instrumentToken) immediately after SHALL return the same
 * DepthData object.
 *
 * Validates: Requirements 6.4
 */
// Feature: ta4j-strategy-engine, Property 9: Depth Data Store Update
class DepthDataStoreUpdateTest {

    /**
     * **Validates: Requirements 6.4**
     *
     * After calling onDepthData(), getLatestDepth() must return the exact same
     * DepthData object (reference equality).
     */
    @Property(tries = 100)
    void getLatestDepthReturnsSameObjectAfterOnDepthData(
            @ForAll("depthDataWithBidsAsks") DepthData depthData) {

        MarketDataBridge bridge = new MarketDataBridge();

        bridge.onDepthData("testClient", depthData);

        DepthData retrieved = bridge.getLatestDepth(depthData.instrumentToken());
        assertThat(retrieved)
                .as("getLatestDepth should return the exact same DepthData object")
                .isSameAs(depthData);
    }

    /**
     * **Validates: Requirements 6.4**
     *
     * Updating depth data for the same instrument replaces the previous value.
     */
    @Property(tries = 100)
    void updatingDepthForSameInstrumentReplacesPreviousValue(
            @ForAll("depthDataWithBidsAsks") DepthData first,
            @ForAll("depthDataWithBidsAsks") DepthData second) {

        // Force both to share the same instrumentToken
        String sharedToken = first.instrumentToken();
        DepthData secondWithSameToken = new DepthData(
                sharedToken,
                second.exchangeSegment(),
                second.timestamp(),
                second.ltp(),
                second.bids(),
                second.asks()
        );

        MarketDataBridge bridge = new MarketDataBridge();

        bridge.onDepthData("testClient", first);
        assertThat(bridge.getLatestDepth(sharedToken)).isSameAs(first);

        bridge.onDepthData("testClient", secondWithSameToken);
        assertThat(bridge.getLatestDepth(sharedToken))
                .as("second update should replace the first")
                .isSameAs(secondWithSameToken)
                .isNotSameAs(first);
    }

    @Provide
    Arbitrary<DepthData> depthDataWithBidsAsks() {
        Arbitrary<String> instrumentTokens = Arbitraries.integers().between(1, 99999)
                .map(i -> "INST_" + i);
        Arbitrary<String> exchangeSegments = Arbitraries.of("NSE_EQ", "BSE_EQ", "NSE_FNO", "MCX_COMM");
        Arbitrary<String> timestamps = Arbitraries.integers().between(0, 23)
                .flatMap(h -> Arbitraries.integers().between(0, 59)
                        .map(m -> String.format("2025-01-15T%02d:%02d:00", h, m)));
        Arbitrary<Double> ltps = Arbitraries.doubles().between(0.01, 50000.0);

        Arbitrary<DepthLevel> depthLevelArb = Combinators.combine(
                Arbitraries.bigDecimals().between(BigDecimal.valueOf(0.01), BigDecimal.valueOf(50000.0)),
                Arbitraries.longs().between(1, 100_000),
                Arbitraries.integers().between(1, 500)
        ).as(DepthLevel::new);

        Arbitrary<List<DepthLevel>> bidsArb = depthLevelArb.list().ofMinSize(1).ofMaxSize(5);
        Arbitrary<List<DepthLevel>> asksArb = depthLevelArb.list().ofMinSize(1).ofMaxSize(5);

        return Combinators.combine(instrumentTokens, exchangeSegments, timestamps, ltps, bidsArb, asksArb)
                .as(DepthData::new);
    }
}
