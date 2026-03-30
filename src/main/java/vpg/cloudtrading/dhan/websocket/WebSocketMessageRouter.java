package vpg.cloudtrading.dhan.websocket;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import vpg.cloudtrading.dhan.service.Depth20DataParser;
import vpg.cloudtrading.dhan.service.DepthDataParser;
import vpg.cloudtrading.dhan.service.QuoteDataParser;
import vpg.cloudtrading.dhan.service.TickerDataParser;

/**
 * Router for Dhan WebSocket binary messages.
 * Reads the 8-byte response header and routes to appropriate parser.
 * 
 * Header structure (8 bytes, Little Endian):
 * - Byte 1: Feed Response Code (2=Ticker, 4=Quote, 5=OI, 6=PrevClose, 8=Full, 50=Disconnect)
 * - Bytes 2-3: Message Length (int16)
 * - Byte 4: Exchange Segment
 * - Bytes 5-8: Security ID (int32)
 */
@Component
public class WebSocketMessageRouter {
    
    private static final Logger logger = LoggerFactory.getLogger(WebSocketMessageRouter.class);
    
    private static final int HEADER_SIZE = 8;
    
    // Feed response codes from Dhan API
    private static final byte FEED_CODE_TICKER = 2;
    private static final byte FEED_CODE_QUOTE = 4;
    private static final byte FEED_CODE_OI = 5;
    private static final byte FEED_CODE_PREV_CLOSE = 6;
    private static final byte FEED_CODE_FULL = 8;
    private static final byte FEED_CODE_DEPTH_20_BID = 41;
    private static final byte FEED_CODE_DEPTH_20_ASK = 51;
    private static final byte FEED_CODE_DISCONNECT = 50;
    
    private final TickerDataParser tickerParser;
    private final QuoteDataParser quoteParser;
    private final DepthDataParser depth5Parser;
    private final Depth20DataParser depth20Parser;
    
    public WebSocketMessageRouter(
            TickerDataParser tickerParser,
            QuoteDataParser quoteParser,
            DepthDataParser depth5Parser,
            Depth20DataParser depth20Parser) {
        this.tickerParser = tickerParser;
        this.quoteParser = quoteParser;
        this.depth5Parser = depth5Parser;
        this.depth20Parser = depth20Parser;
    }
    
    /**
     * Route binary message to appropriate parser based on header.
     * @param rawMessage Binary message from Dhan WebSocket
     * @return Parsed data object or null if invalid
     */
    public Object route(byte[] rawMessage) {
        if (rawMessage == null || rawMessage.length < HEADER_SIZE) {
            logger.warn("Invalid message: null or too short ({} bytes)", 
                rawMessage != null ? rawMessage.length : 0);
            return null;
        }
        
        try {
            // Check if this is a DEPTH_20 packet (12-byte header)
            // DEPTH_20 header: bytes 1-2 = length, byte 3 = code (41 or 51)
            if (rawMessage.length >= 12) {
                ByteBuffer depth20Check = ByteBuffer.wrap(rawMessage).order(ByteOrder.LITTLE_ENDIAN);
                int depth20Length = depth20Check.getShort() & 0xFFFF;
                byte depth20Code = depth20Check.get();
                
                if ((depth20Code == FEED_CODE_DEPTH_20_BID || depth20Code == FEED_CODE_DEPTH_20_ASK) 
                    && rawMessage.length == depth20Length) {
                    // This is a DEPTH_20 packet with 12-byte header
                    logger.debug("DEPTH_20 packet: code={}, length={}", depth20Code, depth20Length);
                    return depth20Parser.parse(rawMessage);
                }
            }
            
            // Standard 8-byte header parsing
            ByteBuffer buffer = ByteBuffer.wrap(rawMessage).order(ByteOrder.LITTLE_ENDIAN);
            
            // Read header
            byte feedResponseCode = buffer.get();
            int messageLength = buffer.getShort() & 0xFFFF; // unsigned short
            byte exchangeSegment = buffer.get();
            int securityId = buffer.getInt();
            
            // Note: Dhan's messageLength appears to include the full packet size (header + payload)
            // So we don't add HEADER_SIZE again
            if (rawMessage.length != messageLength) {
                logger.warn("Message length mismatch: header says {}, actual {}", 
                    messageLength, rawMessage.length);
                return null;
            }
            
            logger.debug("Header: code={}, length={}, segment={}, securityId={}", 
                feedResponseCode, messageLength, exchangeSegment, securityId);
            
            // Route based on feed response code
            switch (feedResponseCode) {
                case FEED_CODE_TICKER:
                    return tickerParser.parse(rawMessage);
                case FEED_CODE_QUOTE:
                    return quoteParser.parse(rawMessage);
                case FEED_CODE_FULL:
                    // Full data can be 5-level or 20-level depth
                    // Determine based on message length
                    // 5-level: 8 header + 2 count + 100 bytes (5×10 bid + 5×10 ask) = 110 bytes minimum
                    // 20-level: 8 header + 2 count + 400 bytes (20×10 bid + 20×10 ask) = 410 bytes minimum
                    if (messageLength <= 200) {
                        return depth5Parser.parse(rawMessage);
                    } else {
                        return depth20Parser.parse(rawMessage);
                    }
                case FEED_CODE_PREV_CLOSE:
                    // Parse prev close packet (16 bytes: 8 header + 4 prev close + 4 OI)
                    return parsePrevClose(rawMessage);
                case FEED_CODE_OI:
                    return parseOI(rawMessage);
                case FEED_CODE_DISCONNECT:
                    logger.info("Server requested disconnect");
                    return null;
                default:
                    logger.warn("Unknown feed response code: {}", feedResponseCode);
                    return null;
            }
            
        } catch (Exception e) {
            logger.error("Failed to route WebSocket message", e);
            return null;
        }
    }
    
    /**
     * Alias for route() method - kept for backward compatibility.
     * @param rawMessage Binary message from Dhan WebSocket
     * @return Parsed data object or null if invalid
     */
    public Object parseAndRoute(byte[] rawMessage) {
        return route(rawMessage);
    }
    
    /**
     * Validate the binary message header without parsing.
     * @param rawMessage Binary message to validate
     * @return true if header is valid
     */
    public boolean validateHeader(byte[] rawMessage) {
        if (rawMessage == null || rawMessage.length < HEADER_SIZE) {
            return false;
        }
        
        try {
            // Check if this is a DEPTH_20 packet (12-byte header)
            // DEPTH_20 header: bytes 1-2 = length, byte 3 = code (41 or 51)
            if (rawMessage.length >= 12) {
                ByteBuffer depth20Check = ByteBuffer.wrap(rawMessage).order(ByteOrder.LITTLE_ENDIAN);
                int depth20Length = depth20Check.getShort() & 0xFFFF;
                byte depth20Code = depth20Check.get();
                
                if ((depth20Code == FEED_CODE_DEPTH_20_BID || depth20Code == FEED_CODE_DEPTH_20_ASK)) {
                    // This is a DEPTH_20 packet with 12-byte header
                    logger.debug("DEPTH_20 packet validation: code={}, length={}, actual={}", 
                        depth20Code, depth20Length, rawMessage.length);
                    
                    // For DEPTH_20, validate length matches expected size (332 bytes)
                    if (rawMessage.length != depth20Length) {
                        logger.warn("DEPTH_20 length mismatch: header says {}, actual {}", 
                            depth20Length, rawMessage.length);
                        return false;
                    }
                    return true;
                }
            }
            
            // Standard 8-byte header validation
            // Debug: Log raw header bytes
            if (rawMessage.length >= HEADER_SIZE) {
                logger.debug("Raw header bytes: [{}, {}, {}, {}, {}, {}, {}, {}]",
                    rawMessage[0] & 0xFF, rawMessage[1] & 0xFF, rawMessage[2] & 0xFF, rawMessage[3] & 0xFF,
                    rawMessage[4] & 0xFF, rawMessage[5] & 0xFF, rawMessage[6] & 0xFF, rawMessage[7] & 0xFF);
            }
            
            ByteBuffer buffer = ByteBuffer.wrap(rawMessage).order(ByteOrder.LITTLE_ENDIAN);
            
            byte feedResponseCode = buffer.get();
            int messageLength = buffer.getShort() & 0xFFFF;
            byte exchangeSegment = buffer.get();
            int securityId = buffer.getInt();
            
            logger.debug("Parsed header: code={}, length={}, segment={}, securityId={}", 
                feedResponseCode, messageLength, exchangeSegment, securityId);
            
            // Validate feed response code
            if (feedResponseCode != FEED_CODE_TICKER && 
                feedResponseCode != FEED_CODE_QUOTE && 
                feedResponseCode != FEED_CODE_OI && 
                feedResponseCode != FEED_CODE_PREV_CLOSE && 
                feedResponseCode != FEED_CODE_FULL &&
                feedResponseCode != FEED_CODE_DISCONNECT) {
                logger.warn("Invalid feed response code: {}", feedResponseCode);
                return false;
            }
            
            // Note: Dhan's messageLength appears to include the full packet size (header + payload)
            // So we don't add HEADER_SIZE again
            if (rawMessage.length != messageLength) {
                logger.warn("Message length mismatch: header says {}, actual {}", 
                    messageLength, rawMessage.length);
                return false;
            }
            
            return true;
            
        } catch (Exception e) {
            logger.error("Failed to validate WebSocket message header", e);
            return false;
        }
    }
    
    /**
     * Parse Prev Close packet (code 6).
     * Structure: 8-byte header + 4-byte prev close price + 4-byte prev OI
     */
    private Object parsePrevClose(byte[] rawMessage) {
        if (rawMessage == null || rawMessage.length < 16) {
            logger.warn("Invalid prev close packet: too short ({} bytes)", 
                rawMessage != null ? rawMessage.length : 0);
            return null;
        }
        
        try {
            ByteBuffer buffer = ByteBuffer.wrap(rawMessage);
            buffer.order(ByteOrder.LITTLE_ENDIAN);
            
            // Skip header (8 bytes)
            buffer.position(8);
            
            // Parse payload
            float prevClose = buffer.getFloat();
            int prevOI = buffer.getInt();
            
            logger.debug("Prev Close: price={}, OI={}", prevClose, prevOI);
            
            // Return as a simple map for now (can create a PrevCloseData record later)
            return java.util.Map.of(
                "type", "PREV_CLOSE",
                "prevClose", prevClose,
                "prevOI", prevOI
            );
            
        } catch (Exception e) {
            logger.error("Failed to parse prev close packet", e);
            return null;
        }
    }
    
    /**
     * Parse OI (Open Interest) packet (code 5).
     * Structure: 8-byte header + 4-byte open interest
     */
    private Object parseOI(byte[] rawMessage) {
        if (rawMessage == null || rawMessage.length < 12) {
            logger.warn("Invalid OI packet: too short ({} bytes)", 
                rawMessage != null ? rawMessage.length : 0);
            return null;
        }
        
        try {
            ByteBuffer buffer = ByteBuffer.wrap(rawMessage);
            buffer.order(ByteOrder.LITTLE_ENDIAN);
            
            // Parse header (8 bytes)
            byte feedCode = buffer.get();
            short messageLength = buffer.getShort();
            byte exchangeSegment = buffer.get();
            int securityId = buffer.getInt();
            
            // Parse payload (4 bytes)
            int openInterest = buffer.getInt();
            
            logger.debug("OI data for instrument {}: OI={}", securityId, openInterest);
            
            // Return as a simple map for now (can create an OIData record later)
            return java.util.Map.of(
                "type", "OI",
                "securityId", securityId,
                "exchangeSegment", exchangeSegment,
                "openInterest", openInterest
            );
            
        } catch (Exception e) {
            logger.error("Failed to parse OI packet", e);
            return null;
        }
    }
}
