package vpg.cloudtrading.dhan.strategy.ta4j;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.ta4j.core.Indicator;
import org.ta4j.core.Rule;
import org.ta4j.core.num.Num;

@Component
public class RuleRegistry {

    @FunctionalInterface
    public interface RuleFactory {
        Rule create(Map<String, Object> params,
                    Map<String, Indicator<Num>> resolvedIndicators);
    }

    private final Map<String, RuleFactory> factories = new LinkedHashMap<>();
    private final Map<String, RuleMetadata> metadata = new LinkedHashMap<>();

    public void register(String type, RuleFactory factory, RuleMetadata meta) {
        factories.put(type, factory);
        metadata.put(type, meta);
    }

    public Rule createRule(String type, Map<String, Object> params,
                           Map<String, Indicator<Num>> resolved) {
        RuleFactory factory = factories.get(type);
        if (factory == null) {
            throw new IllegalArgumentException("Unknown rule type: " + type);
        }
        return factory.create(params, resolved);
    }

    public boolean isRegistered(String type) {
        return factories.containsKey(type);
    }

    public Map<String, RuleMetadata> getAllMetadata() {
        return Collections.unmodifiableMap(metadata);
    }
}
