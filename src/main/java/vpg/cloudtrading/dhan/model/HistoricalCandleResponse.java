package vpg.cloudtrading.dhan.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Response from Dhan historical data API (both daily and intraday).
 * Data is returned as parallel arrays — each index represents one candle.
 */
public class HistoricalCandleResponse {

    private List<Double> open;
    private List<Double> high;
    private List<Double> low;
    private List<Double> close;
    private List<Long> volume;
    private List<Long> timestamp;

    @JsonProperty("open_interest")
    private List<Long> openInterest;

    public List<Double> getOpen() { return open; }
    public void setOpen(List<Double> open) { this.open = open; }
    public List<Double> getHigh() { return high; }
    public void setHigh(List<Double> high) { this.high = high; }
    public List<Double> getLow() { return low; }
    public void setLow(List<Double> low) { this.low = low; }
    public List<Double> getClose() { return close; }
    public void setClose(List<Double> close) { this.close = close; }
    public List<Long> getVolume() { return volume; }
    public void setVolume(List<Long> volume) { this.volume = volume; }
    public List<Long> getTimestamp() { return timestamp; }
    public void setTimestamp(List<Long> timestamp) { this.timestamp = timestamp; }
    public List<Long> getOpenInterest() { return openInterest; }
    public void setOpenInterest(List<Long> openInterest) { this.openInterest = openInterest; }

    /** Number of candles in the response. */
    public int size() {
        return (timestamp != null) ? timestamp.size() : 0;
    }
}
