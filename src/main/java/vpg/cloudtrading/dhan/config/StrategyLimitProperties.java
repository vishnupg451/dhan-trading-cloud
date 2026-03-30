package vpg.cloudtrading.dhan.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuration properties for strategy resource limits.
 * Controls the maximum number of instruments a client can subscribe to
 * across all active strategies (deduplicated).
 */
@Component
@ConfigurationProperties(prefix = "strategy.limits")
public class StrategyLimitProperties {

    private int maxInstrumentsPerClient = 5000;

    public int getMaxInstrumentsPerClient() {
        return maxInstrumentsPerClient;
    }

    public void setMaxInstrumentsPerClient(int maxInstrumentsPerClient) {
        this.maxInstrumentsPerClient = maxInstrumentsPerClient;
    }
}
