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
 * Parser for Dhan WebSocket depth data messages (5-level).
 * Depth data includes bid/ask prices and quantities at multiple levels.
 */
@Component
public class DepthDataParser {

    private static final Logger logger = LoggerFactory.getLogger(DepthDataParser.class);

    private final DefaultMessageValidator validator;

    // Constants for 5-level depth message format
    private static final int LEVEL_SIZE = 10; // price(4) + quantity(4) + orders(2) per level
    private static final int BID_ASK_LEVELS = 5; // 5 bid levels + 5 ask levels

    public DepthDataParser(DefaultMessageValidator validator) {
        this.validator = validator;
    }

    public DepthData parse(byte[] rawMessage) {
        // Dhan depth packet (Full packet code 8): 162 bytes total
        // Header: [code(1), length(2), segment(1), securityId(4)] = 8 bytes
        // Trade data: 54 bytes (LTP, LTQ, LTT, ATP, Volume, OI, OHLC)
        // Market depth: 100 bytes = 5 levels × 20 bytes per level
        // Each level: bidQty(4) + askQty(4) + bidOrders(2) + askOrders(2) + bidPrice(4) + askPrice(4) = 20 bytes
        if (rawMessage == null || rawMessage.length < 162) {
            logger.warn("Invalid binary message: null or too short ({} bytes)", 
                rawMessage != null ? rawMessage.length : 0);
            return null;
        }

        try {
            ByteBuffer buffer = ByteBuffer.wrap(rawMessage).order(ByteOrder.LITTLE_ENDIAN);

            // Parse header (8 bytes)
            byte feedCode = buffer.get();
            short messageLength = buffer.getShort();
            byte exchangeSegment = buffer.get();
            int securityId = buffer.getInt();
            
            // Skip trade data (54 bytes) - bytes 8-61
            // Trade data contains: LTP(4), LTQ(2), LTT(4), ATP(4), Volume(4), 
            // TotalSellQty(4), TotalBuyQty(4), OI(4), HighOI(4), LowOI(4), 
            // Open(4), Close(4), High(4), Low(4) = 54 bytes
            buffer.position(62); // Skip to depth data at byte 62 (0-indexed)
            
            // Parse 5 levels of market depth (100 bytes total)
            List<DepthLevel> bids = new ArrayList<>();
            List<DepthLevel> asks = new ArrayList<>();
            
            for (int i = 0; i < BID_ASK_LEVELS; i++) {
                if (buffer.remaining() < 20) {
                    logger.warn("Insufficient data for depth level {}", i);
                    break;
                }
                
                // Each level: bidQty + askQty + bidOrders + askOrders + bidPrice + askPrice
                int bidQuantity = buffer.getInt();
                int askQuantity = buffer.getInt();
                short bidOrders = buffer.getShort();
                short askOrders = buffer.getShort();
                float bidPrice = buffer.getFloat();
                float askPrice = buffer.getFloat();
                
                bids.add(new DepthLevel(
                    BigDecimal.valueOf(bidPrice),
                    bidQuantity,
                    bidOrders & 0xFFFF
                ));
                
                asks.add(new DepthLevel(
                    BigDecimal.valueOf(askPrice),
                    askQuantity,
                    askOrders & 0xFFFF
                ));
            }

            String timestamp = java.time.Instant.now()
                .atZone(java.time.ZoneId.of("Asia/Kolkata"))
                .toLocalDateTime()
                .toString();

            DepthData depthData = new DepthData(
                String.valueOf(securityId),
                String.valueOf(exchangeSegment),
                timestamp,
                0.0, // LTP not extracted (in trade data section)
                bids,
                asks
            );

            // Validate parsed data
            validator.validateDepthData(depthData);

            logger.debug("Parsed 5-level depth data for instrument {}: Bids={}, Asks={}", 
                securityId, bids.size(), asks.size());

            return depthData;

        } catch (MessageValidationException e) {
            logger.error("Failed to validate depth data: {}", e.getMessage());
            return null;
        } catch (Exception e) {
            logger.error("Failed to parse binary depth message", e);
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
        // Minimum: 8-byte header + 2-byte level count + 5 levels on each side
        int minSize = 8 + 2 + (BID_ASK_LEVELS * LEVEL_SIZE * 2);
        return rawMessage.length >= minSize;
    }
}
