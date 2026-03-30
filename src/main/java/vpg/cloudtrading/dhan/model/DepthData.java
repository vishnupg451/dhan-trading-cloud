package vpg.cloudtrading.dhan.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Model representing depth data from Dhan WebSocket.
 * Depth data includes bid/ask prices and quantities at multiple levels.
 */
public record DepthData(
    @JsonProperty("instrumentToken") String instrumentToken,
    @JsonProperty("exchangeSegment") String exchangeSegment,
    @JsonProperty("timestamp") String timestamp,
    @JsonProperty("ltp") Double ltp,
    @JsonProperty("bids") List<DepthLevel> bids,
    @JsonProperty("asks") List<DepthLevel> asks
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
}
