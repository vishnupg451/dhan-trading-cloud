package vpg.cloudtrading.dhan.validation;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuration properties for message validation.
 */
@Component
@ConfigurationProperties(prefix = "dhan.validation")
public class MessageValidationConfig {
    
    /**
     * Maximum allowed price change percentage (positive or negative).
     * Used to detect anomalous price movements.
     */
    private double maxPriceChangePercent = 10.0;
    
    /**
     * Maximum allowed volume spike multiplier.
     * Volume should not exceed average volume by this factor.
     */
    private double maxVolumeSpikeMultiplier = 100.0;
    
    /**
     * Minimum number of bid/ask levels required for depth data.
     */
    private int minDepthLevels = 1;
    
    /**
     * Maximum number of bid/ask levels allowed for depth data.
     */
    private int maxDepthLevels = 20;
    
    /**
     * Maximum allowed price difference between consecutive depth levels.
     */
    private double maxLevelPriceDifferencePercent = 5.0;
    
    // Getters and setters
    
    public double getMaxPriceChangePercent() {
        return maxPriceChangePercent;
    }
    
    public void setMaxPriceChangePercent(double maxPriceChangePercent) {
        this.maxPriceChangePercent = maxPriceChangePercent;
    }
    
    public double getMaxVolumeSpikeMultiplier() {
        return maxVolumeSpikeMultiplier;
    }
    
    public void setMaxVolumeSpikeMultiplier(double maxVolumeSpikeMultiplier) {
        this.maxVolumeSpikeMultiplier = maxVolumeSpikeMultiplier;
    }
    
    public int getMinDepthLevels() {
        return minDepthLevels;
    }
    
    public void setMinDepthLevels(int minDepthLevels) {
        this.minDepthLevels = minDepthLevels;
    }
    
    public int getMaxDepthLevels() {
        return maxDepthLevels;
    }
    
    public void setMaxDepthLevels(int maxDepthLevels) {
        this.maxDepthLevels = maxDepthLevels;
    }
    
    public double getMaxLevelPriceDifferencePercent() {
        return maxLevelPriceDifferencePercent;
    }
    
    public void setMaxLevelPriceDifferencePercent(double maxLevelPriceDifferencePercent) {
        this.maxLevelPriceDifferencePercent = maxLevelPriceDifferencePercent;
    }
}
