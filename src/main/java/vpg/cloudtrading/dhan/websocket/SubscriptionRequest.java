package vpg.cloudtrading.dhan.websocket;

import java.util.Objects;

/**
 * Represents a WebSocket subscription request for market data.
 * Contains all necessary information to subscribe to a specific instrument
 * with the desired subscription mode and exchange segment.
 */
public class SubscriptionRequest {

    private String instrumentToken;
    private SubscriptionMode mode;
    private String exchangeSegment;

    public SubscriptionRequest() {
    }

    public SubscriptionRequest(String instrumentToken, SubscriptionMode mode, String exchangeSegment) {
        this.instrumentToken = instrumentToken;
        this.mode = mode;
        this.exchangeSegment = exchangeSegment;
    }

    // Getters and Setters

    public String getInstrumentToken() {
        return instrumentToken;
    }

    public void setInstrumentToken(String instrumentToken) {
        this.instrumentToken = instrumentToken;
    }

    public SubscriptionMode getMode() {
        return mode;
    }

    public void setMode(SubscriptionMode mode) {
        this.mode = mode;
    }

    public String getExchangeSegment() {
        return exchangeSegment;
    }

    public void setExchangeSegment(String exchangeSegment) {
        this.exchangeSegment = exchangeSegment;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        SubscriptionRequest that = (SubscriptionRequest) o;
        return Objects.equals(instrumentToken, that.instrumentToken) &&
                mode == that.mode &&
                Objects.equals(exchangeSegment, that.exchangeSegment);
    }

    @Override
    public int hashCode() {
        return Objects.hash(instrumentToken, mode, exchangeSegment);
    }

    @Override
    public String toString() {
        return "SubscriptionRequest{" +
                "instrumentToken='" + instrumentToken + '\'' +
                ", mode=" + mode +
                ", exchangeSegment='" + exchangeSegment + '\'' +
                '}';
    }
}
