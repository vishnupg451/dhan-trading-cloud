package vpg.cloudtrading.dhan.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;

/**
 * Model representing quote data from Dhan WebSocket.
 * Quote data includes bid/ask prices and quantities at multiple levels.
 */
public record QuoteData(
    @JsonProperty("instrumentToken") String instrumentToken,
    @JsonProperty("exchangeSegment") String exchangeSegment,
    @JsonProperty("timestamp") String timestamp,
    @JsonProperty("ltp") Double ltp,
    @JsonProperty("ltt") String ltt,
    @JsonProperty("ltq") Long ltq,
    @JsonProperty("volume") Long volume,
    @JsonProperty("totalBuyQuantity") Long totalBuyQuantity,
    @JsonProperty("totalSellQuantity") Long totalSellQuantity,
    @JsonProperty("avgPrice") Double avgPrice,
    @JsonProperty("change") Double change,
    @JsonProperty("pChange") Double pChange,
    @JsonProperty("open") Double open,
    @JsonProperty("high") Double high,
    @JsonProperty("low") Double low,
    @JsonProperty("close") Double close,
    @JsonProperty("yearHigh") Double yearHigh,
    @JsonProperty("yearLow") Double yearLow,
    @JsonProperty("buyPrice") Double buyPrice,
    @JsonProperty("sellPrice") Double sellPrice,
    @JsonProperty("buyQuantity") Long buyQuantity,
    @JsonProperty("sellQuantity") Long sellQuantity
) {
    public LocalDateTime getTimestampAsLocalDateTime() {
        if (timestamp == null || timestamp.trim().isEmpty()) {
            return null;
        }
        try {
            return LocalDateTime.parse(timestamp);
        } catch (Exception e) {
            return null;
        }
    }

    public Double getPercentageChange() {
        if (close == null || close == 0 || pChange == null) {
            return pChange;
        }
        return pChange;
    }
}
