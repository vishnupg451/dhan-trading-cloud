package vpg.cloudtrading.dhan.validation;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import vpg.cloudtrading.dhan.model.DepthData;
import vpg.cloudtrading.dhan.model.DepthLevel;
import vpg.cloudtrading.dhan.model.QuoteData;
import vpg.cloudtrading.dhan.model.TickerData;

/**
 * Default implementation of MessageValidator.
 * Validates market data messages according to configured rules.
 */
@Component
public class DefaultMessageValidator implements MessageValidator {
    
    private static final Logger logger = LoggerFactory.getLogger(DefaultMessageValidator.class);
    
    private final MessageValidationConfig config;
    
    public DefaultMessageValidator(MessageValidationConfig config) {
        this.config = config;
    }
    
    @Override
    public void validateTickerData(TickerData data) {
        if (data == null) {
            throw new MessageValidationException("Ticker data cannot be null");
        }
        
        validateInstrumentToken(data.instrumentToken(), "ticker");
        validateExchangeSegment(data.exchangeSegment(), "ticker");
        validateLtp(data.ltp(), "ticker");
        validateVolume(data.volume(), "ticker");
        validatePrice(data.open(), "ticker.open");
        validatePrice(data.high(), "ticker.high");
        validatePrice(data.low(), "ticker.low");
        validatePrice(data.close(), "ticker.close");
        
        // Validate price change if both close and ltp are available
        if (data.close() != null && data.close() != 0 && data.ltp() != null) {
            double percentChange = ((data.ltp() - data.close()) / data.close()) * 100;
            validatePriceChange(percentChange, "ticker");
        }
    }
    
    @Override
    public void validateQuoteData(QuoteData data) {
        if (data == null) {
            throw new MessageValidationException("Quote data cannot be null");
        }
        
        validateInstrumentToken(data.instrumentToken(), "quote");
        validateExchangeSegment(data.exchangeSegment(), "quote");
        validateLtp(data.ltp(), "quote");
        validateVolume(data.volume(), "quote");
        validatePrice(data.buyPrice(), "quote.buyPrice");
        validatePrice(data.sellPrice(), "quote.sellPrice");
        validatePrice(data.open(), "quote.open");
        validatePrice(data.high(), "quote.high");
        validatePrice(data.low(), "quote.low");
        validatePrice(data.close(), "quote.close");
        
        // Validate price change
        if (data.close() != null && data.close() != 0 && data.pChange() != null) {
            validatePriceChange(data.pChange(), "quote");
        }
    }
    
    @Override
    public void validateDepthData(DepthData data) {
        if (data == null) {
            throw new MessageValidationException("Depth data cannot be null");
        }
        
        validateInstrumentToken(data.instrumentToken(), "depth");
        validateExchangeSegment(data.exchangeSegment(), "depth");
        validateLtp(data.ltp(), "depth");
        
        // Validate bids
        validateDepthLevels(data.bids(), "bids");
        
        // Validate asks
        validateDepthLevels(data.asks(), "asks");
        
        // Validate bid-ask spread
        validateBidAskSpread(data.bids(), data.asks());
    }
    
    // Private validation methods
    
    private void validateInstrumentToken(String instrumentToken, String dataType) {
        if (instrumentToken == null || instrumentToken.trim().isEmpty()) {
            throw new MessageValidationException(
                String.format("Invalid %s: instrumentToken is null or empty", dataType));
        }
        try {
            long token = Long.parseLong(instrumentToken);
            if (token <= 0) {
                throw new MessageValidationException(
                    String.format("Invalid %s: instrumentToken must be positive", dataType));
            }
        } catch (NumberFormatException e) {
            throw new MessageValidationException(
                String.format("Invalid %s: instrumentToken is not a valid number", dataType), e);
        }
    }
    
    private void validateExchangeSegment(String exchangeSegment, String dataType) {
        if (exchangeSegment == null || exchangeSegment.trim().isEmpty()) {
            throw new MessageValidationException(
                String.format("Invalid %s: exchangeSegment is null or empty", dataType));
        }
        try {
            long segment = Long.parseLong(exchangeSegment);
            if (segment <= 0) {
                throw new MessageValidationException(
                    String.format("Invalid %s: exchangeSegment must be positive", dataType));
            }
        } catch (NumberFormatException e) {
            throw new MessageValidationException(
                String.format("Invalid %s: exchangeSegment is not a valid number", dataType), e);
        }
    }
    
    private void validateLtp(Double ltp, String dataType) {
        if (ltp == null) {
            throw new MessageValidationException(
                String.format("Invalid %s: ltp is null", dataType));
        }
        if (ltp < 0) {
            throw new MessageValidationException(
                String.format("Invalid %s: ltp cannot be negative", dataType));
        }
    }
    
    private void validateVolume(Long volume, String dataType) {
        if (volume == null) {
            throw new MessageValidationException(
                String.format("Invalid %s: volume is null", dataType));
        }
        if (volume < 0) {
            throw new MessageValidationException(
                String.format("Invalid %s: volume cannot be negative", dataType));
        }
    }
    
    private void validatePrice(Double price, String field) {
        if (price == null) {
            return; // Price can be null in some cases
        }
        if (price < 0) {
            throw new MessageValidationException(
                String.format("Invalid %s: price cannot be negative", field));
        }
    }
    
    private void validatePriceChange(double percentChange, String dataType) {
        if (Math.abs(percentChange) > config.getMaxPriceChangePercent()) {
            logger.warn("Price change {}% exceeds threshold {}% for {}", 
                percentChange, config.getMaxPriceChangePercent(), dataType);
            // Don't throw exception, just log warning - price changes can be valid
        }
    }
    
    private void validateDepthLevels(List<DepthLevel> levels, String side) {
        if (levels == null) {
            throw new MessageValidationException(
                String.format("Depth data %s levels cannot be null", side));
        }
        
        int size = levels.size();
        
        // Allow empty lists for DEPTH_20 packets (bid/ask sent separately)
        // Only validate if there are levels present
        if (size > 0) {
            if (size < config.getMinDepthLevels()) {
                throw new MessageValidationException(
                    String.format("Depth data %s levels count %d is below minimum %d", 
                        side, size, config.getMinDepthLevels()));
            }
            if (size > config.getMaxDepthLevels()) {
                throw new MessageValidationException(
                    String.format("Depth data %s levels count %d exceeds maximum %d", 
                        side, size, config.getMaxDepthLevels()));
            }
            
            // Validate each level
            for (int i = 0; i < levels.size(); i++) {
                validateDepthLevel(levels.get(i), side, i);
            }
            
            // Validate ordering (bids should be descending, asks should be ascending)
            validateDepthLevelOrdering(levels, side);
        }
    }
    
    private void validateDepthLevel(DepthLevel level, String side, int index) {
        if (level == null) {
            throw new MessageValidationException(
                String.format("Depth data %s level %d is null", side, index));
        }
        
        if (level.price() == null || level.price().compareTo(java.math.BigDecimal.ZERO) <= 0) {
            throw new MessageValidationException(
                String.format("Depth data %s level %d has invalid price", side, index));
        }
        
        if (level.quantity() < 0) {
            throw new MessageValidationException(
                String.format("Depth data %s level %d has negative quantity", side, index));
        }
        
        if (level.orders() < 0) {
            throw new MessageValidationException(
                String.format("Depth data %s level %d has negative order count", side, index));
        }
    }
    
    private void validateDepthLevelOrdering(List<DepthLevel> levels, String side) {
        if (levels.size() < 2) {
            return; // No ordering to validate with less than 2 levels
        }
        
        if (side.equals("bids")) {
            // Bids should be in descending order (highest price first)
            for (int i = 1; i < levels.size(); i++) {
                if (levels.get(i).price().compareTo(levels.get(i - 1).price()) > 0) {
                    logger.warn("Depth data bids are not in descending order at index {}", i);
                    // Don't throw exception - some APIs may return unordered data
                }
            }
        } else {
            // Asks should be in ascending order (lowest price first)
            for (int i = 1; i < levels.size(); i++) {
                if (levels.get(i).price().compareTo(levels.get(i - 1).price()) < 0) {
                    logger.warn("Depth data asks are not in ascending order at index {}", i);
                    // Don't throw exception - some APIs may return unordered data
                }
            }
        }
    }
    
    private void validateBidAskSpread(List<DepthLevel> bids, List<DepthLevel> asks) {
        if (bids == null || bids.isEmpty() || asks == null || asks.isEmpty()) {
            return; // Can't validate spread without both sides
        }
        
        // Get best bid and best ask
        java.math.BigDecimal bestBid = bids.get(0).price();
        java.math.BigDecimal bestAsk = asks.get(0).price();
        
        // Best bid should be less than best ask
        if (bestBid.compareTo(bestAsk) >= 0) {
            logger.warn("Best bid ({}) is greater than or equal to best ask ({})", 
                bestBid, bestAsk);
            // Don't throw exception - temporary spread inversion can occur
        }
        
        // Calculate spread percentage
        if (bestAsk.compareTo(java.math.BigDecimal.ZERO) > 0) {
            java.math.BigDecimal spreadPercent = bestAsk.subtract(bestBid)
                .divide(bestAsk, 4, java.math.RoundingMode.HALF_UP)
                .multiply(java.math.BigDecimal.valueOf(100));
            
            if (spreadPercent.doubleValue() > config.getMaxLevelPriceDifferencePercent()) {
                logger.warn("Bid-ask spread {}% exceeds threshold {}%", 
                    spreadPercent, config.getMaxLevelPriceDifferencePercent());
                // Don't throw exception - wide spreads can occur in illiquid markets
            }
        }
    }
}
