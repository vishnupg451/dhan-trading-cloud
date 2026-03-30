package vpg.cloudtrading.dhan.service;

import java.nio.ByteBuffer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import vpg.cloudtrading.dhan.model.QuoteData;
import vpg.cloudtrading.dhan.validation.DefaultMessageValidator;
import vpg.cloudtrading.dhan.validation.MessageValidationException;

/**
 * Parser for Dhan WebSocket quote data messages.
 */
@Component
public class QuoteDataParser {

    private static final Logger logger = LoggerFactory.getLogger(QuoteDataParser.class);

    private final DefaultMessageValidator validator;

    public QuoteDataParser(DefaultMessageValidator validator) {
        this.validator = validator;
    }

    public QuoteData parse(byte[] rawMessage) {
        // Dhan quote packet: 8-byte header + 42-byte payload = 50 bytes total
        // Header: [code(1), length(2), segment(1), securityId(4)]
        // Payload: [ltp(4), ltq(2), ltt(4), atp(4), volume(4), totalSellQty(4), 
        //           totalBuyQty(4), open(4), close(4), high(4), low(4)]
        if (rawMessage == null || rawMessage.length < 50) {
            logger.warn("Invalid binary message: null or too short ({} bytes)", 
                rawMessage != null ? rawMessage.length : 0);
            return null;
        }

        try {
            ByteBuffer buffer = ByteBuffer.wrap(rawMessage);
            buffer.order(java.nio.ByteOrder.LITTLE_ENDIAN);

            // Parse header (8 bytes)
            byte feedCode = buffer.get();
            short messageLength = buffer.getShort();
            byte exchangeSegment = buffer.get();
            int securityId = buffer.getInt();
            
            // Parse payload (42 bytes) - following Dhan's exact format
            float ltp = buffer.getFloat();              // bytes 9-12: LTP
            short ltq = buffer.getShort();              // bytes 13-14: Last Traded Quantity
            int ltt = buffer.getInt();                  // bytes 15-18: Last Trade Time (EPOCH)
            float atp = buffer.getFloat();              // bytes 19-22: Average Trade Price
            int volume = buffer.getInt();               // bytes 23-26: Volume
            int totalSellQuantity = buffer.getInt();    // bytes 27-30: Total Sell Quantity
            int totalBuyQuantity = buffer.getInt();     // bytes 31-34: Total Buy Quantity
            float open = buffer.getFloat();             // bytes 35-38: Day Open
            float close = buffer.getFloat();            // bytes 39-42: Day Close
            float high = buffer.getFloat();             // bytes 43-46: Day High
            float low = buffer.getFloat();              // bytes 47-50: Day Low

            String timestamp = java.time.Instant.ofEpochSecond(ltt)
                .atZone(java.time.ZoneId.of("Asia/Kolkata"))
                .toLocalDateTime()
                .toString();

            QuoteData quoteData = new QuoteData(
                String.valueOf(securityId),
                String.valueOf(exchangeSegment),
                timestamp,
                (double) ltp,
                timestamp,  // ltt same as timestamp
                (long) ltq,
                (long) volume,
                (long) totalBuyQuantity,
                (long) totalSellQuantity,
                (double) atp,
                0.0, // change not available in quote packet
                0.0, // pChange not available in quote packet
                (double) open,
                (double) high,
                (double) low,
                (double) close,
                0.0, // yearHigh not available in quote packet
                0.0, // yearLow not available in quote packet
                0.0, // buyPrice not available in quote packet
                0.0, // sellPrice not available in quote packet
                0L,  // buyQuantity not available in quote packet
                0L   // sellQuantity not available in quote packet
            );

            // Validate parsed data
            validator.validateQuoteData(quoteData);

            logger.debug("Parsed quote data for instrument {}: LTP={}, Volume={}, ATP={}", 
                securityId, ltp, volume, atp);

            return quoteData;

        } catch (MessageValidationException e) {
            logger.error("Failed to validate quote data: {}", e.getMessage());
            return null;
        } catch (Exception e) {
            logger.error("Failed to parse binary quote message", e);
            return null;
        }
    }

    public QuoteData parse(String rawMessage) {
        if (rawMessage == null || rawMessage.trim().isEmpty()) {
            logger.warn("Invalid text message: null or empty");
            return null;
        }
        logger.debug("Text message received, expecting binary format");
        return null;
    }

    public boolean validate(byte[] rawMessage) {
        return rawMessage != null && rawMessage.length >= 50;
    }
}
