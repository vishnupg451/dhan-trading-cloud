package vpg.cloudtrading.dhan.service;

import java.nio.ByteBuffer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import vpg.cloudtrading.dhan.model.TickerData;
import vpg.cloudtrading.dhan.validation.DefaultMessageValidator;
import vpg.cloudtrading.dhan.validation.MessageValidationException;

@Component
public class TickerDataParser {

    private static final Logger logger = LoggerFactory.getLogger(TickerDataParser.class);

    private final DefaultMessageValidator validator;

    public TickerDataParser(DefaultMessageValidator validator) {
        this.validator = validator;
    }

    public TickerData parse(byte[] rawMessage) {
        // Dhan ticker packet: 8-byte header + 8-byte payload = 16 bytes total
        // Header: [code(1), length(2), segment(1), securityId(4)]
        // Payload: [ltp(4), ltt(4)]
        if (rawMessage == null || rawMessage.length < 16) {
            logger.warn("Invalid binary message: null or too short ({} bytes)", 
                rawMessage != null ? rawMessage.length : 0);
            return null;
        }

        try {
            ByteBuffer buffer = ByteBuffer.wrap(rawMessage);
            buffer.order(java.nio.ByteOrder.LITTLE_ENDIAN);

            // Skip header (8 bytes) - already validated by router
            byte feedCode = buffer.get();
            short messageLength = buffer.getShort();
            byte exchangeSegment = buffer.get();
            int securityId = buffer.getInt();
            
            // Parse payload (8 bytes)
            float ltp = buffer.getFloat();  // Last Traded Price
            int ltt = buffer.getInt();      // Last Trade Time (EPOCH timestamp)

            String timestamp = java.time.Instant.ofEpochSecond(ltt)
                .atZone(java.time.ZoneId.of("Asia/Kolkata"))
                .toLocalDateTime()
                .toString();

            TickerData tickerData = new TickerData(
                String.valueOf(securityId),
                String.valueOf(exchangeSegment),
                timestamp,
                (double) ltp,
                0L,  // Volume not available in ticker packet
                0.0, // Open not available
                0.0, // High not available
                0.0, // Low not available
                0.0, // Close not available
                0.0  // Change not available
            );

            // Validate parsed data
            validator.validateTickerData(tickerData);

            logger.debug("Parsed ticker data for instrument {}: LTP={}, LTT={}", 
                securityId, ltp, timestamp);

            return tickerData;

        } catch (MessageValidationException e) {
            logger.error("Failed to validate ticker data: {}", e.getMessage());
            return null;
        } catch (Exception e) {
            logger.error("Failed to parse binary ticker message", e);
            return null;
        }
    }

    public TickerData parse(String rawMessage) {
        if (rawMessage == null || rawMessage.trim().isEmpty()) {
            logger.warn("Invalid text message: null or empty");
            return null;
        }
        logger.debug("Text message received, expecting binary format");
        return null;
    }

    public boolean validate(byte[] rawMessage) {
        return rawMessage != null && rawMessage.length >= 16;
    }
}
