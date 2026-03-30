package vpg.cloudtrading.dhan.service;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import vpg.cloudtrading.dhan.model.DepthData;
import vpg.cloudtrading.dhan.model.DepthLevel;
import vpg.cloudtrading.dhan.validation.DefaultMessageValidator;
import vpg.cloudtrading.dhan.validation.MessageValidationException;

/**
 * Parser for Dhan WebSocket depth data messages (20-level).
 * Depth data includes bid/ask prices and quantities at multiple levels.
 */
@Component
public class Depth20DataParser {

    private static final Logger logger = LoggerFactory.getLogger(Depth20DataParser.class);

    private final DefaultMessageValidator validator;

    // Constants for depth message format
    private static final int LEVEL_SIZE = 10; // price(4) + quantity(4) + orders(2) per level

    public Depth20DataParser(DefaultMessageValidator validator) {
        this.validator = validator;
    }

    public DepthData parse(byte[] rawMessage) {
        // Dhan DEPTH_20 packet: 12-byte header + 320-byte payload (20 levels × 16 bytes)
        // Header: [length(2), code(1), segment(1), securityId(4), sequence(4)]
        // Total: 332 bytes per packet (bid or ask)
        if (rawMessage == null || rawMessage.length < 32) {
            logger.warn("Invalid binary message: null or too short ({} bytes)", 
                rawMessage != null ? rawMessage.length : 0);
            return null;
        }

        try {
            ByteBuffer buffer = ByteBuffer.wrap(rawMessage).order(ByteOrder.LITTLE_ENDIAN);

            // Parse 12-byte header
            int messageLength = buffer.getShort() & 0xFFFF;
            byte feedCode = buffer.get();
            byte exchangeSegment = buffer.get();
            int securityId = buffer.getInt();
            int messageSequence = buffer.getInt(); // Ignore sequence
            
            // Determine if this is bid or ask
            boolean isBid = (feedCode == 41);
            
            logger.debug("DEPTH_20 packet: securityId={}, feedCode={} ({}), messageLength={}", 
                securityId, feedCode, isBid ? "BID" : "ASK", messageLength);

            // Parse depth levels (20 levels × 16 bytes each)
            List<DepthLevel> levels = new ArrayList<>();
            int maxLevels = Math.min(20, (rawMessage.length - 12) / 16);
            
            for (int i = 0; i < maxLevels; i++) {
                if (buffer.remaining() < 16) {
                    logger.warn("Insufficient data for level {}", i);
                    break;
                }
                double price = buffer.getDouble();  // 8 bytes
                long quantity = buffer.getInt() & 0xFFFFFFFFL;  // 4 bytes, unsigned
                long orders = buffer.getInt() & 0xFFFFFFFFL;  // 4 bytes, unsigned
                
                levels.add(new DepthLevel(
                    BigDecimal.valueOf(price),
                    quantity,
                    (int) orders
                ));
            }

            String timestamp = java.time.Instant.now()
                .atZone(java.time.ZoneId.of("Asia/Kolkata"))
                .toLocalDateTime()
                .toString();

            // Create DepthData with either bids or asks populated
            DepthData depthData = new DepthData(
                String.valueOf(securityId),
                String.valueOf(exchangeSegment),
                timestamp,
                0.0, // LTP not available in depth packet
                isBid ? levels : new ArrayList<>(),  // bids
                isBid ? new ArrayList<>() : levels   // asks
            );

            // Validate parsed data
            validator.validateDepthData(depthData);

            logger.debug("Parsed DEPTH_20 data for instrument {}: {} levels ({})", 
                securityId, levels.size(), isBid ? "BID" : "ASK");

            return depthData;

        } catch (MessageValidationException e) {
            logger.error("Failed to validate 20-level depth data: {}", e.getMessage());
            return null;
        } catch (Exception e) {
            logger.error("Failed to parse binary 20-level depth message", e);
            return null;
        }
    }

    public DepthData parse(String rawMessage) {
        if (rawMessage == null || rawMessage.trim().isEmpty()) {
            logger.warn("Invalid text message: null or empty");
            return null;
        }
        logger.debug("Text message received, expecting binary format");
        return null;
    }

    public boolean validate(byte[] rawMessage) {
        if (rawMessage == null) {
            return false;
        }
        // Minimum: 8-byte header + 2-byte level count + at least 1 level on each side
        int minSize = 8 + 2 + (LEVEL_SIZE * 2);
        return rawMessage.length >= minSize;
    }
}
