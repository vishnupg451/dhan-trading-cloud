package vpg.cloudtrading.dhan.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;

/**
 * Model representing ticker data from Dhan WebSocket.
 */
public record TickerData(
    @JsonProperty("instrumentToken") String instrumentToken,
    @JsonProperty("exchangeSegment") String exchangeSegment,
    @JsonProperty("timestamp") String timestamp,
    @JsonProperty("ltp") Double ltp,
    @JsonProperty("volume") Long volume,
    @JsonProperty("open") Double open,
    @JsonProperty("high") Double high,
    @JsonProperty("low") Double low,
    @JsonProperty("close") Double close,
    @JsonProperty("change") Double change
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
        if (close == null || close == 0 || ltp == null) {
            return null;
        }
        return ((ltp - close) / close) * 100;
    }
}
