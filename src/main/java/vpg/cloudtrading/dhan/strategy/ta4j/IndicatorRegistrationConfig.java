package vpg.cloudtrading.dhan.strategy.ta4j;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.lang.Nullable;
import org.ta4j.core.BarSeries;
import org.ta4j.core.Indicator;
import org.ta4j.core.indicators.ATRIndicator;
import org.ta4j.core.indicators.CCIIndicator;
import org.ta4j.core.indicators.MACDIndicator;
import org.ta4j.core.indicators.ROCIndicator;
import org.ta4j.core.indicators.RSIIndicator;
import org.ta4j.core.indicators.StochasticOscillatorDIndicator;
import org.ta4j.core.indicators.StochasticOscillatorKIndicator;
import org.ta4j.core.indicators.WilliamsRIndicator;
import org.ta4j.core.indicators.adx.ADXIndicator;
import org.ta4j.core.indicators.aroon.AroonDownIndicator;
import org.ta4j.core.indicators.aroon.AroonUpIndicator;
import org.ta4j.core.indicators.averages.DoubleEMAIndicator;
import org.ta4j.core.indicators.averages.EMAIndicator;
import org.ta4j.core.indicators.averages.KAMAIndicator;
import org.ta4j.core.indicators.averages.SMAIndicator;
import org.ta4j.core.indicators.averages.WMAIndicator;
import org.ta4j.core.indicators.bollinger.BollingerBandsLowerIndicator;
import org.ta4j.core.indicators.bollinger.BollingerBandsMiddleIndicator;
import org.ta4j.core.indicators.bollinger.BollingerBandsUpperIndicator;
import org.ta4j.core.indicators.donchian.DonchianChannelMiddleIndicator;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;
import org.ta4j.core.indicators.helpers.HighPriceIndicator;
import org.ta4j.core.indicators.helpers.LowPriceIndicator;
import org.ta4j.core.indicators.helpers.OpenPriceIndicator;
import org.ta4j.core.indicators.helpers.VolumeIndicator;
import org.ta4j.core.indicators.ichimoku.IchimokuSenkouSpanAIndicator;
import org.ta4j.core.indicators.ichimoku.IchimokuSenkouSpanBIndicator;
import org.ta4j.core.indicators.keltner.KeltnerChannelLowerIndicator;
import org.ta4j.core.indicators.keltner.KeltnerChannelMiddleIndicator;
import org.ta4j.core.indicators.keltner.KeltnerChannelUpperIndicator;
import org.ta4j.core.indicators.statistics.StandardDeviationIndicator;
import org.ta4j.core.indicators.volume.AccumulationDistributionIndicator;
import org.ta4j.core.indicators.volume.ChaikinMoneyFlowIndicator;
import org.ta4j.core.indicators.volume.ChaikinOscillatorIndicator;
import org.ta4j.core.indicators.volume.MVWAPIndicator;
import org.ta4j.core.indicators.volume.MoneyFlowIndexIndicator;
import org.ta4j.core.indicators.volume.OnBalanceVolumeIndicator;
import org.ta4j.core.indicators.volume.VWAPIndicator;
import org.ta4j.core.num.Num;

import jakarta.annotation.PostConstruct;

@Configuration
public class IndicatorRegistrationConfig {

    private final IndicatorRegistry registry;
    private final MarketDataBridge marketDataBridge;

    public IndicatorRegistrationConfig(IndicatorRegistry registry,
                                       @Autowired(required = false) @Nullable MarketDataBridge marketDataBridge) {
        this.registry = registry;
        this.marketDataBridge = marketDataBridge;
    }

    @PostConstruct
    public void registerAllIndicators() {
        registerVolumeIndicators();
        registerMovingAverageIndicators();
        registerMomentumIndicators();
        registerVolatilityIndicators();
        registerTrendIndicators();
        registerCustomIndicators();
    }

    // --- Helper methods ---

    private Indicator<Num> resolvePriceSource(BarSeries series, Map<String, Object> params,
                                               Map<String, Indicator<Num>> resolved) {
        String source = (String) params.getOrDefault("source", "CLOSE");
        return switch (source) {
            case "OPEN" -> new OpenPriceIndicator(series);
            case "HIGH" -> new HighPriceIndicator(series);
            case "LOW" -> new LowPriceIndicator(series);
            case "CLOSE" -> new ClosePriceIndicator(series);
            case "VOLUME" -> new VolumeIndicator(series);
            default -> {
                Indicator<Num> ref = resolved.get(source);
                if (ref == null) throw new IllegalArgumentException("Unknown source: " + source);
                yield ref;
            }
        };
    }

    private int getIntParam(Map<String, Object> params, String name, int defaultValue) {
        Object val = params.get(name);
        if (val == null) return defaultValue;
        if (val instanceof Number n) return n.intValue();
        return Integer.parseInt(val.toString());
    }

    private double getDoubleParam(Map<String, Object> params, String name, double defaultValue) {
        Object val = params.get(name);
        if (val == null) return defaultValue;
        if (val instanceof Number n) return n.doubleValue();
        return Double.parseDouble(val.toString());
    }

    // --- Phase 1: Volume / Order-Flow Indicators (Task 2.2) ---

    private void registerVolumeIndicators() {
        registry.register("OBV",
            (series, params, resolved) -> new OnBalanceVolumeIndicator(series),
            new IndicatorMetadata("OBV", "On Balance Volume", List.of())
        );

        registry.register("ACCUMULATION_DISTRIBUTION",
            (series, params, resolved) -> new AccumulationDistributionIndicator(series),
            new IndicatorMetadata("ACCUMULATION_DISTRIBUTION", "Accumulation/Distribution Line", List.of())
        );

        registry.register("CMF",
            (series, params, resolved) -> {
                int period = getIntParam(params, "period", 20);
                return new ChaikinMoneyFlowIndicator(series, period);
            },
            new IndicatorMetadata("CMF", "Chaikin Money Flow", List.of(
                new ParamMetadata("period", "int", "Number of bars", true)
            ))
        );

        registry.register("CHAIKIN_OSCILLATOR",
            (series, params, resolved) -> {
                int shortPeriod = getIntParam(params, "shortPeriod", 3);
                int longPeriod = getIntParam(params, "longPeriod", 10);
                return new ChaikinOscillatorIndicator(series, shortPeriod, longPeriod);
            },
            new IndicatorMetadata("CHAIKIN_OSCILLATOR", "Chaikin Oscillator", List.of(
                new ParamMetadata("shortPeriod", "int", "Short bar count", false),
                new ParamMetadata("longPeriod", "int", "Long bar count", false)
            ))
        );

        registry.register("MFI",
            (series, params, resolved) -> {
                int period = getIntParam(params, "period", 14);
                return new MoneyFlowIndexIndicator(series, period);
            },
            new IndicatorMetadata("MFI", "Money Flow Index", List.of(
                new ParamMetadata("period", "int", "Number of bars", true)
            ))
        );

        registry.register("VWAP",
            (series, params, resolved) -> {
                int period = getIntParam(params, "period", 14);
                return new VWAPIndicator(series, period);
            },
            new IndicatorMetadata("VWAP", "Volume Weighted Average Price", List.of(
                new ParamMetadata("period", "int", "Number of bars", true)
            ))
        );

        registry.register("MVWAP",
            (series, params, resolved) -> {
                int vwapPeriod = getIntParam(params, "vwapPeriod", 14);
                int mvwapPeriod = getIntParam(params, "mvwapPeriod", 14);
                VWAPIndicator vwap = new VWAPIndicator(series, vwapPeriod);
                return new MVWAPIndicator(vwap, mvwapPeriod);
            },
            new IndicatorMetadata("MVWAP", "Moving Volume Weighted Average Price", List.of(
                new ParamMetadata("vwapPeriod", "int", "VWAP bar count", true),
                new ParamMetadata("mvwapPeriod", "int", "MVWAP bar count", true)
            ))
        );

        // TODO: AnchoredVWAP, VWAPBand, VWAPZScore, VolumeProfileKDE — not standard ta4j classes
        // TODO: WyckoffPhase, WyckoffCycleFacade, WyckoffEventDetector — custom indicators for future task
    }

    // --- Moving Average Indicators (Task 2.3) ---

    private void registerMovingAverageIndicators() {
        registry.register("SMA",
            (series, params, resolved) -> {
                Indicator<Num> source = resolvePriceSource(series, params, resolved);
                int period = getIntParam(params, "period", 14);
                return new SMAIndicator(source, period);
            },
            new IndicatorMetadata("SMA", "Simple Moving Average", List.of(
                new ParamMetadata("period", "int", "Number of bars", true),
                new ParamMetadata("source", "string", "Price source or indicator ID", false)
            ))
        );

        registry.register("EMA",
            (series, params, resolved) -> {
                Indicator<Num> source = resolvePriceSource(series, params, resolved);
                int period = getIntParam(params, "period", 14);
                return new EMAIndicator(source, period);
            },
            new IndicatorMetadata("EMA", "Exponential Moving Average", List.of(
                new ParamMetadata("period", "int", "Number of bars", true),
                new ParamMetadata("source", "string", "Price source or indicator ID", false)
            ))
        );

        registry.register("WMA",
            (series, params, resolved) -> {
                Indicator<Num> source = resolvePriceSource(series, params, resolved);
                int period = getIntParam(params, "period", 14);
                return new WMAIndicator(source, period);
            },
            new IndicatorMetadata("WMA", "Weighted Moving Average", List.of(
                new ParamMetadata("period", "int", "Number of bars", true),
                new ParamMetadata("source", "string", "Price source or indicator ID", false)
            ))
        );

        registry.register("DOUBLE_EMA",
            (series, params, resolved) -> {
                Indicator<Num> source = resolvePriceSource(series, params, resolved);
                int period = getIntParam(params, "period", 14);
                return new DoubleEMAIndicator(source, period);
            },
            new IndicatorMetadata("DOUBLE_EMA", "Double Exponential Moving Average", List.of(
                new ParamMetadata("period", "int", "Number of bars", true),
                new ParamMetadata("source", "string", "Price source or indicator ID", false)
            ))
        );

        registry.register("KAMA",
            (series, params, resolved) -> {
                Indicator<Num> source = resolvePriceSource(series, params, resolved);
                int period = getIntParam(params, "period", 10);
                int fastSC = getIntParam(params, "fastSC", 2);
                int slowSC = getIntParam(params, "slowSC", 30);
                return new KAMAIndicator(source, period, fastSC, slowSC);
            },
            new IndicatorMetadata("KAMA", "Kaufman Adaptive Moving Average", List.of(
                new ParamMetadata("period", "int", "Number of bars", true),
                new ParamMetadata("fastSC", "int", "Fast smoothing constant", false),
                new ParamMetadata("slowSC", "int", "Slow smoothing constant", false),
                new ParamMetadata("source", "string", "Price source or indicator ID", false)
            ))
        );

        // TODO: HMA (HMAIndicator) — may not exist in ta4j 0.22.3, will verify at compile time
        // TODO: VIDYA (VIDYAIndicator) — may not exist in ta4j 0.22.3, will verify at compile time
    }

    // --- Momentum Indicators (Task 2.3) ---

    private void registerMomentumIndicators() {
        registry.register("RSI",
            (series, params, resolved) -> {
                Indicator<Num> source = resolvePriceSource(series, params, resolved);
                int period = getIntParam(params, "period", 14);
                return new RSIIndicator(source, period);
            },
            new IndicatorMetadata("RSI", "Relative Strength Index", List.of(
                new ParamMetadata("period", "int", "Number of bars", true),
                new ParamMetadata("source", "string", "Price source or indicator ID", false)
            ))
        );

        registry.register("MACD",
            (series, params, resolved) -> {
                Indicator<Num> source = resolvePriceSource(series, params, resolved);
                int shortPeriod = getIntParam(params, "shortPeriod", 12);
                int longPeriod = getIntParam(params, "longPeriod", 26);
                return new MACDIndicator(source, shortPeriod, longPeriod);
            },
            new IndicatorMetadata("MACD", "Moving Average Convergence Divergence", List.of(
                new ParamMetadata("shortPeriod", "int", "Short EMA period", false),
                new ParamMetadata("longPeriod", "int", "Long EMA period", false),
                new ParamMetadata("source", "string", "Price source or indicator ID", false)
            ))
        );

        registry.register("STOCHASTIC_K",
            (series, params, resolved) -> {
                int period = getIntParam(params, "period", 14);
                return new StochasticOscillatorKIndicator(series, period);
            },
            new IndicatorMetadata("STOCHASTIC_K", "Stochastic Oscillator %K", List.of(
                new ParamMetadata("period", "int", "Number of bars", true)
            ))
        );

        registry.register("STOCHASTIC_D",
            (series, params, resolved) -> {
                int kPeriod = getIntParam(params, "kPeriod", 14);
                StochasticOscillatorKIndicator kIndicator = new StochasticOscillatorKIndicator(series, kPeriod);
                return new StochasticOscillatorDIndicator(kIndicator);
            },
            new IndicatorMetadata("STOCHASTIC_D", "Stochastic Oscillator %D", List.of(
                new ParamMetadata("kPeriod", "int", "Stochastic K period", false)
            ))
        );

        registry.register("CCI",
            (series, params, resolved) -> {
                int period = getIntParam(params, "period", 20);
                return new CCIIndicator(series, period);
            },
            new IndicatorMetadata("CCI", "Commodity Channel Index", List.of(
                new ParamMetadata("period", "int", "Number of bars", true)
            ))
        );

        registry.register("ROC",
            (series, params, resolved) -> {
                Indicator<Num> source = resolvePriceSource(series, params, resolved);
                int period = getIntParam(params, "period", 12);
                return new ROCIndicator(source, period);
            },
            new IndicatorMetadata("ROC", "Rate of Change", List.of(
                new ParamMetadata("period", "int", "Number of bars", true),
                new ParamMetadata("source", "string", "Price source or indicator ID", false)
            ))
        );

        registry.register("WILLIAMS_R",
            (series, params, resolved) -> {
                int period = getIntParam(params, "period", 14);
                return new WilliamsRIndicator(series, period);
            },
            new IndicatorMetadata("WILLIAMS_R", "Williams %R", List.of(
                new ParamMetadata("period", "int", "Number of bars", true)
            ))
        );
    }

    // --- Volatility Indicators (Task 2.3) ---

    private void registerVolatilityIndicators() {
        registry.register("ATR",
            (series, params, resolved) -> {
                int period = getIntParam(params, "period", 14);
                return new ATRIndicator(series, period);
            },
            new IndicatorMetadata("ATR", "Average True Range", List.of(
                new ParamMetadata("period", "int", "Number of bars", true)
            ))
        );

        registry.register("BOLLINGER_MIDDLE",
            (series, params, resolved) -> {
                Indicator<Num> source = resolvePriceSource(series, params, resolved);
                int period = getIntParam(params, "period", 20);
                SMAIndicator sma = new SMAIndicator(source, period);
                return new BollingerBandsMiddleIndicator(sma);
            },
            new IndicatorMetadata("BOLLINGER_MIDDLE", "Bollinger Bands Middle (SMA)", List.of(
                new ParamMetadata("period", "int", "SMA period", true),
                new ParamMetadata("source", "string", "Price source or indicator ID", false)
            ))
        );

        registry.register("BOLLINGER_UPPER",
            (series, params, resolved) -> {
                Indicator<Num> source = resolvePriceSource(series, params, resolved);
                int period = getIntParam(params, "period", 20);
                double k = getDoubleParam(params, "k", 2.0);
                SMAIndicator sma = new SMAIndicator(source, period);
                StandardDeviationIndicator stdDev = new StandardDeviationIndicator(source, period);
                BollingerBandsMiddleIndicator middle = new BollingerBandsMiddleIndicator(sma);
                return new BollingerBandsUpperIndicator(middle, stdDev, series.numFactory().numOf(k));
            },
            new IndicatorMetadata("BOLLINGER_UPPER", "Bollinger Bands Upper", List.of(
                new ParamMetadata("period", "int", "SMA period", true),
                new ParamMetadata("k", "double", "Standard deviation multiplier", false),
                new ParamMetadata("source", "string", "Price source or indicator ID", false)
            ))
        );

        registry.register("BOLLINGER_LOWER",
            (series, params, resolved) -> {
                Indicator<Num> source = resolvePriceSource(series, params, resolved);
                int period = getIntParam(params, "period", 20);
                double k = getDoubleParam(params, "k", 2.0);
                SMAIndicator sma = new SMAIndicator(source, period);
                StandardDeviationIndicator stdDev = new StandardDeviationIndicator(source, period);
                BollingerBandsMiddleIndicator middle = new BollingerBandsMiddleIndicator(sma);
                return new BollingerBandsLowerIndicator(middle, stdDev, series.numFactory().numOf(k));
            },
            new IndicatorMetadata("BOLLINGER_LOWER", "Bollinger Bands Lower", List.of(
                new ParamMetadata("period", "int", "SMA period", true),
                new ParamMetadata("k", "double", "Standard deviation multiplier", false),
                new ParamMetadata("source", "string", "Price source or indicator ID", false)
            ))
        );

        registry.register("KELTNER_MIDDLE",
            (series, params, resolved) -> {
                int period = getIntParam(params, "period", 20);
                return new KeltnerChannelMiddleIndicator(series, period);
            },
            new IndicatorMetadata("KELTNER_MIDDLE", "Keltner Channel Middle", List.of(
                new ParamMetadata("period", "int", "EMA period", true)
            ))
        );

        registry.register("KELTNER_UPPER",
            (series, params, resolved) -> {
                int period = getIntParam(params, "period", 20);
                double ratio = getDoubleParam(params, "ratio", 2.0);
                int atrPeriod = getIntParam(params, "atrPeriod", 14);
                KeltnerChannelMiddleIndicator middle = new KeltnerChannelMiddleIndicator(series, period);
                return new KeltnerChannelUpperIndicator(middle, ratio, atrPeriod);
            },
            new IndicatorMetadata("KELTNER_UPPER", "Keltner Channel Upper", List.of(
                new ParamMetadata("period", "int", "EMA period", true),
                new ParamMetadata("ratio", "double", "ATR multiplier", false),
                new ParamMetadata("atrPeriod", "int", "ATR period", false)
            ))
        );

        registry.register("KELTNER_LOWER",
            (series, params, resolved) -> {
                int period = getIntParam(params, "period", 20);
                double ratio = getDoubleParam(params, "ratio", 2.0);
                int atrPeriod = getIntParam(params, "atrPeriod", 14);
                KeltnerChannelMiddleIndicator middle = new KeltnerChannelMiddleIndicator(series, period);
                return new KeltnerChannelLowerIndicator(middle, ratio, atrPeriod);
            },
            new IndicatorMetadata("KELTNER_LOWER", "Keltner Channel Lower", List.of(
                new ParamMetadata("period", "int", "EMA period", true),
                new ParamMetadata("ratio", "double", "ATR multiplier", false),
                new ParamMetadata("atrPeriod", "int", "ATR period", false)
            ))
        );

        registry.register("DONCHIAN_MIDDLE",
            (series, params, resolved) -> {
                int period = getIntParam(params, "period", 20);
                return new DonchianChannelMiddleIndicator(series, period);
            },
            new IndicatorMetadata("DONCHIAN_MIDDLE", "Donchian Channel Middle", List.of(
                new ParamMetadata("period", "int", "Number of bars", true)
            ))
        );
    }

    // --- Trend Indicators (Task 2.3) ---

    private void registerTrendIndicators() {
        registry.register("ADX",
            (series, params, resolved) -> {
                int diPeriod = getIntParam(params, "diPeriod", 14);
                int adxPeriod = getIntParam(params, "adxPeriod", 14);
                return new ADXIndicator(series, diPeriod, adxPeriod);
            },
            new IndicatorMetadata("ADX", "Average Directional Index", List.of(
                new ParamMetadata("diPeriod", "int", "DI period", false),
                new ParamMetadata("adxPeriod", "int", "ADX smoothing period", false)
            ))
        );

        registry.register("AROON_UP",
            (series, params, resolved) -> {
                int period = getIntParam(params, "period", 25);
                return new AroonUpIndicator(series, period);
            },
            new IndicatorMetadata("AROON_UP", "Aroon Up", List.of(
                new ParamMetadata("period", "int", "Number of bars", true)
            ))
        );

        registry.register("AROON_DOWN",
            (series, params, resolved) -> {
                int period = getIntParam(params, "period", 25);
                return new AroonDownIndicator(series, period);
            },
            new IndicatorMetadata("AROON_DOWN", "Aroon Down", List.of(
                new ParamMetadata("period", "int", "Number of bars", true)
            ))
        );

        registry.register("ICHIMOKU_SENKOU_A",
            (series, params, resolved) -> {
                int tenkanPeriod = getIntParam(params, "tenkanPeriod", 9);
                int kijunPeriod = getIntParam(params, "kijunPeriod", 26);
                return new IchimokuSenkouSpanAIndicator(series, tenkanPeriod, kijunPeriod);
            },
            new IndicatorMetadata("ICHIMOKU_SENKOU_A", "Ichimoku Senkou Span A", List.of(
                new ParamMetadata("tenkanPeriod", "int", "Tenkan-sen period", false),
                new ParamMetadata("kijunPeriod", "int", "Kijun-sen period", false)
            ))
        );

        registry.register("ICHIMOKU_SENKOU_B",
            (series, params, resolved) -> {
                int period = getIntParam(params, "period", 52);
                return new IchimokuSenkouSpanBIndicator(series, period);
            },
            new IndicatorMetadata("ICHIMOKU_SENKOU_B", "Ichimoku Senkou Span B", List.of(
                new ParamMetadata("period", "int", "Senkou Span B period", false)
            ))
        );

        // TODO: SuperTrend (SuperTrendIndicator) — may not exist in ta4j 0.22.3, will verify at compile time
    }

    // --- Custom Depth Indicators (Task 6.5) ---

    private void registerCustomIndicators() {
        if (marketDataBridge == null) {
            return; // skip registration when MarketDataBridge is not available (e.g. in tests)
        }

        final MarketDataBridge bridge = this.marketDataBridge;

        registry.register("ORDER_BOOK_IMBALANCE",
            (series, params, resolved) -> {
                String instrumentToken = (String) params.get("instrumentToken");
                return new OrderBookImbalanceIndicator(series, bridge, instrumentToken);
            },
            new IndicatorMetadata("ORDER_BOOK_IMBALANCE",
                "Ratio of total bid volume to total ask volume from order book depth",
                List.of(new ParamMetadata("instrumentToken", "string",
                    "Instrument token for depth data lookup", true)))
        );

        registry.register("BID_ASK_SPREAD",
            (series, params, resolved) -> {
                String instrumentToken = (String) params.get("instrumentToken");
                return new BidAskSpreadIndicator(series, bridge, instrumentToken);
            },
            new IndicatorMetadata("BID_ASK_SPREAD",
                "Difference between best ask and best bid price from order book depth",
                List.of(new ParamMetadata("instrumentToken", "string",
                    "Instrument token for depth data lookup", true)))
        );
    }
}
