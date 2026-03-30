package vpg.cloudtrading.dhan.validation;

import vpg.cloudtrading.dhan.model.DepthData;
import vpg.cloudtrading.dhan.model.QuoteData;
import vpg.cloudtrading.dhan.model.TickerData;

/**
 * Interface for validating market data messages.
 */
public interface MessageValidator {
    
    /**
     * Validates ticker data message.
     * 
     * @param data the ticker data to validate
     * @throws MessageValidationException if validation fails
     */
    void validateTickerData(TickerData data);
    
    /**
     * Validates quote data message.
     * 
     * @param data the quote data to validate
     * @throws MessageValidationException if validation fails
     */
    void validateQuoteData(QuoteData data);
    
    /**
     * Validates depth data message.
     * 
     * @param data the depth data to validate
     * @throws MessageValidationException if validation fails
     */
    void validateDepthData(DepthData data);
}
