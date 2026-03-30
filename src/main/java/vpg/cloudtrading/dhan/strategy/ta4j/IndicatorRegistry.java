package vpg.cloudtrading.dhan.strategy.ta4j;

import org.springframework.stereotype.Component;
import org.ta4j.core.BarSeries;
import org.ta4j.core.Indicator;
import org.ta4j.core.num.Num;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class IndicatorRegistry {

    @FunctionalInterface
    public interface IndicatorFactory {
        Indicator<Num> create(BarSeries series, Map<String, Object> params,
                              Map<String, Indicator<Num>> resolvedIndicators);
    }

    private final Map<String, IndicatorFactory> factories = new LinkedHashMap<>();
    private final Map<String, IndicatorMetadata> metadata = new LinkedHashMap<>();

    public void register(String type, IndicatorFactory factory, IndicatorMetadata meta) {
        factories.put(type, factory);
        metadata.put(type, meta);
    }

    public Indicator<Num> createIndicator(String type, BarSeries series,
                                           Map<String, Object> params,
                                           Map<String, Indicator<Num>> resolved) {
        IndicatorFactory factory = factories.get(type);
        if (factory == null) {
            throw new IllegalArgumentException("Unknown indicator type: " + type);
        }
        return factory.create(series, params, resolved);
    }

    public boolean isRegistered(String type) {
        return factories.containsKey(type);
    }

    public Map<String, IndicatorMetadata> getAllMetadata() {
        return Collections.unmodifiableMap(metadata);
    }
}
