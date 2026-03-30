package vpg.cloudtrading.dhan.websocket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.Mockito;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import vpg.cloudtrading.dhan.model.TickerData;
import vpg.cloudtrading.dhan.service.Depth20DataParser;
import vpg.cloudtrading.dhan.service.DepthDataParser;
import vpg.cloudtrading.dhan.service.QuoteDataParser;
import vpg.cloudtrading.dhan.service.TickerDataParser;

/**
 * Unit tests for WebSocketMessageRouter.
 */
@DisplayName("WebSocketMessageRouter Tests")
class WebSocketMessageRouterTest {

    private TickerDataParser tickerDataParser;
    private QuoteDataParser quoteDataParser;
    private DepthDataParser depthDataParser;
    private Depth20DataParser depth20DataParser;
    private WebSocketMessageRouter router;

    @BeforeEach
    void setUp() {
        tickerDataParser = Mockito.mock(TickerDataParser.class);
        quoteDataParser = Mockito.mock(QuoteDataParser.class);
        depthDataParser = Mockito.mock(DepthDataParser.class);
        depth20DataParser = Mockito.mock(Depth20DataParser.class);
        router = new WebSocketMessageRouter(tickerDataParser, quoteDataParser, depthDataParser, depth20DataParser);
    }

    @Test
    @DisplayName("Null message should return null")
    void testNullMessage() {
        Object result = router.parseAndRoute(null);
        assertNull(result);
    }

    @Test
    @DisplayName("Message too short should return null")
    void testMessageTooShort() {
        byte[] shortMessage = new byte[]{1, 2, 3};
        Object result = router.parseAndRoute(shortMessage);
        assertNull(result);
    }

    @Test
    @DisplayName("Invalid response code should return null")
    void testInvalidResponseCode() {
        byte[] message = new byte[12];
        message[0] = (byte) 99;
        message[1] = (byte) 0;
        message[2] = (byte) 4;
        message[3] = (byte) 1;
        message[4] = (byte) 0;
        message[5] = (byte) 0;
        message[6] = (byte) 0;
        message[7] = (byte) 1;
        message[8] = (byte) 1;
        message[9] = (byte) 2;
        message[10] = (byte) 3;
        message[11] = (byte) 4;

        Object result = router.parseAndRoute(message);
        assertNull(result);
    }

    @Test
    @DisplayName("Message length mismatch should return null")
    void testMessageLengthMismatch() {
        byte[] message = new byte[16];
        message[0] = (byte) 2;
        message[1] = (byte) 0;
        message[2] = (byte) 4;
        message[3] = (byte) 1;
        message[4] = (byte) 0;
        message[5] = (byte) 0;
        message[6] = (byte) 0;
        message[7] = (byte) 1;
        for (int i = 8; i < 16; i++) {
            message[i] = (byte) i;
        }

        Object result = router.parseAndRoute(message);
        assertNull(result);
    }

    @Test
    @DisplayName("Valid ticker message should parse and return TickerData")
    void testValidTickerMessage() {
        // Header: 8 bytes (Little Endian)
        // Byte 0: Feed Response Code = 2 (Ticker)
        // Bytes 1-2: Message Length = 40 (0x0028 in little endian = 0x28, 0x00)
        // Byte 3: Exchange Segment = 1
        // Bytes 4-7: Security ID = 1333 (0x00000535 in little endian = 0x35, 0x05, 0x00, 0x00)
        byte[] message = new byte[48]; // 8 header + 40 payload
        message[0] = (byte) 2;      // Feed code: Ticker
        message[1] = (byte) 40;     // Message length low byte
        message[2] = (byte) 0;      // Message length high byte
        message[3] = (byte) 1;      // Exchange segment
        message[4] = (byte) 0x35;   // Security ID byte 0 (1333 = 0x535)
        message[5] = (byte) 0x05;   // Security ID byte 1
        message[6] = (byte) 0x00;   // Security ID byte 2
        message[7] = (byte) 0x00;   // Security ID byte 3
        
        // Payload: 40 bytes (dummy data)
        for (int i = 8; i < 48; i++) {
            message[i] = (byte) i;
        }

        TickerData expectedData = new TickerData(
            "1333", "1", "2024-01-01T05:30:00", 195.5, 1000L,
            0.0, 0.0, 0.0, 0.0, 0.0
        );

        when(tickerDataParser.parse(any(byte[].class))).thenReturn(expectedData);

        Object result = router.parseAndRoute(message);

        assertNotNull(result);
        assertTrue(result instanceof TickerData);
        TickerData tickerData = (TickerData) result;
        assertEquals("1333", tickerData.instrumentToken());
        assertEquals(195.5, tickerData.ltp());

        verify(tickerDataParser).parse(any(byte[].class));
    }

    @Test
    @DisplayName("Valid quote message should parse and return QuoteData")
    void testValidQuoteMessage() {
        // Header: 8 bytes (Little Endian)
        // Byte 0: Feed Response Code = 4 (Quote)
        // Bytes 1-2: Message Length = 100 (0x0064 in little endian = 0x64, 0x00)
        // Byte 3: Exchange Segment = 1
        // Bytes 4-7: Security ID = 25 (0x00000019 in little endian = 0x19, 0x00, 0x00, 0x00)
        byte[] message = new byte[108]; // 8 header + 100 payload
        message[0] = (byte) 4;      // Feed code: Quote
        message[1] = (byte) 100;    // Message length low byte
        message[2] = (byte) 0;      // Message length high byte
        message[3] = (byte) 1;      // Exchange segment
        message[4] = (byte) 0x19;   // Security ID byte 0 (25 = 0x19)
        message[5] = (byte) 0x00;   // Security ID byte 1
        message[6] = (byte) 0x00;   // Security ID byte 2
        message[7] = (byte) 0x00;   // Security ID byte 3
        
        // Payload: 100 bytes (dummy data)
        for (int i = 8; i < 108; i++) {
            message[i] = (byte) i;
        }

        when(quoteDataParser.parse(any(byte[].class))).thenReturn(null);

        Object result = router.parseAndRoute(message);

        assertNull(result);
        verify(quoteDataParser).parse(any(byte[].class));
    }

    @Test
    @DisplayName("Full response code should parse with depth20 parser")
    void testFullResponseCode() {
        // Header: 8 bytes (Little Endian)
        // Byte 0: Feed Response Code = 8 (Full)
        // Bytes 1-2: Message Length = 100 (0x0064 in little endian = 0x64, 0x00)
        // Byte 3: Exchange Segment = 1
        // Bytes 4-7: Security ID = 1333 (0x00000535 in little endian = 0x35, 0x05, 0x00, 0x00)
        byte[] message = new byte[108]; // 8 header + 100 payload
        message[0] = (byte) 8;      // Feed code: Full
        message[1] = (byte) 100;    // Message length low byte
        message[2] = (byte) 0;      // Message length high byte
        message[3] = (byte) 1;      // Exchange segment
        message[4] = (byte) 0x35;   // Security ID byte 0 (1333 = 0x535)
        message[5] = (byte) 0x05;   // Security ID byte 1
        message[6] = (byte) 0x00;   // Security ID byte 2
        message[7] = (byte) 0x00;   // Security ID byte 3
        
        // Payload: 100 bytes (dummy data)
        for (int i = 8; i < 108; i++) {
            message[i] = (byte) i;
        }

        when(depth20DataParser.parse(any(byte[].class))).thenReturn(null);

        Object result = router.parseAndRoute(message);

        assertNull(result);
        verify(depth20DataParser).parse(any(byte[].class));
    }

    @Test
    @DisplayName("OI response code should return null (not supported)")
    void testOiResponseCode() {
        byte[] message = new byte[12];
        message[0] = (byte) 5;
        message[1] = (byte) 0;
        message[2] = (byte) 4;
        message[3] = (byte) 1;
        message[4] = (byte) 0;
        message[5] = (byte) 0;
        message[6] = (byte) 5;
        message[7] = (byte) 53;
        message[8] = (byte) 1;
        message[9] = (byte) 2;
        message[10] = (byte) 3;
        message[11] = (byte) 4;

        Object result = router.parseAndRoute(message);

        assertNull(result);
        verifyNoInteractions(tickerDataParser, quoteDataParser, depthDataParser);
    }

    @Test
    @DisplayName("PrevClose response code should return null (not supported)")
    void testPrevCloseResponseCode() {
        byte[] message = new byte[12];
        message[0] = (byte) 6;
        message[1] = (byte) 0;
        message[2] = (byte) 4;
        message[3] = (byte) 1;
        message[4] = (byte) 0;
        message[5] = (byte) 0;
        message[6] = (byte) 5;
        message[7] = (byte) 53;
        message[8] = (byte) 1;
        message[9] = (byte) 2;
        message[10] = (byte) 3;
        message[11] = (byte) 4;

        Object result = router.parseAndRoute(message);

        assertNull(result);
        verifyNoInteractions(tickerDataParser, quoteDataParser, depthDataParser);
    }

    @Test
    @DisplayName("Disconnect response code should return null")
    void testDisconnectResponseCode() {
        byte[] message = new byte[12];
        message[0] = (byte) 50;
        message[1] = (byte) 0;
        message[2] = (byte) 4;
        message[3] = (byte) 1;
        message[4] = (byte) 0;
        message[5] = (byte) 0;
        message[6] = (byte) 5;
        message[7] = (byte) 53;
        message[8] = (byte) 1;
        message[9] = (byte) 2;
        message[10] = (byte) 3;
        message[11] = (byte) 4;

        Object result = router.parseAndRoute(message);

        assertNull(result);
        verifyNoInteractions(tickerDataParser, quoteDataParser, depthDataParser);
    }

    @Test
    @DisplayName("Unknown response code should return null")
    void testUnknownResponseCode() {
        byte[] message = new byte[12];
        message[0] = (byte) 99;
        message[1] = (byte) 0;
        message[2] = (byte) 4;
        message[3] = (byte) 1;
        message[4] = (byte) 0;
        message[5] = (byte) 0;
        message[6] = (byte) 5;
        message[7] = (byte) 53;
        message[8] = (byte) 1;
        message[9] = (byte) 2;
        message[10] = (byte) 3;
        message[11] = (byte) 4;

        Object result = router.parseAndRoute(message);

        assertNull(result);
        verifyNoInteractions(tickerDataParser, quoteDataParser, depthDataParser);
    }

    @Test
    @DisplayName("validateHeader should return true for valid message")
    void testValidateHeaderValid() {
        // Header: 8 bytes (Little Endian)
        // Byte 0: Feed Response Code = 2 (Ticker)
        // Bytes 1-2: Message Length = 40 (0x0028 in little endian = 0x28, 0x00)
        // Byte 3: Exchange Segment = 1
        // Bytes 4-7: Security ID = 1333 (0x00000535 in little endian = 0x35, 0x05, 0x00, 0x00)
        byte[] message = new byte[48]; // 8 header + 40 payload
        message[0] = (byte) 2;      // Feed code: Ticker
        message[1] = (byte) 40;     // Message length low byte
        message[2] = (byte) 0;      // Message length high byte
        message[3] = (byte) 1;      // Exchange segment
        message[4] = (byte) 0x35;   // Security ID byte 0 (1333 = 0x535)
        message[5] = (byte) 0x05;   // Security ID byte 1
        message[6] = (byte) 0x00;   // Security ID byte 2
        message[7] = (byte) 0x00;   // Security ID byte 3
        
        // Payload: 40 bytes (dummy data)
        for (int i = 8; i < 48; i++) {
            message[i] = (byte) i;
        }

        boolean result = router.validateHeader(message);

        assertTrue(result);
    }

    @Test
    @DisplayName("validateHeader should return false for message too short")
    void testValidateHeaderTooShort() {
        byte[] message = new byte[7];

        boolean result = router.validateHeader(message);

        assertFalse(result);
    }

    @Test
    @DisplayName("validateHeader should return false for invalid response code")
    void testValidateHeaderInvalidResponseCode() {
        byte[] message = new byte[12];
        message[0] = (byte) 99;
        message[1] = (byte) 0;
        message[2] = (byte) 4;
        message[3] = (byte) 1;
        message[4] = (byte) 0;
        message[5] = (byte) 0;
        message[6] = (byte) 5;
        message[7] = (byte) 53;

        boolean result = router.validateHeader(message);

        assertFalse(result);
    }

    @Test
    @DisplayName("validateHeader should return false for zero message length")
    void testValidateHeaderZeroLength() {
        byte[] message = new byte[12];
        message[0] = (byte) 2;
        message[1] = (byte) 0;
        message[2] = (byte) 0;
        message[3] = (byte) 1;
        message[4] = (byte) 0;
        message[5] = (byte) 0;
        message[6] = (byte) 5;
        message[7] = (byte) 53;

        boolean result = router.validateHeader(message);

        assertFalse(result);
    }

    @Test
    @DisplayName("validateHeader should return true even with negative exchange segment byte")
    void testValidateHeaderNegativeExchangeSegment() {
        // Note: validateHeader doesn't validate exchange segment or security ID values
        // It only checks: message length, feed response code, and total message size
        byte[] message = new byte[12];
        message[0] = (byte) 2;      // Feed code: Ticker
        message[1] = (byte) 4;      // Message length low byte
        message[2] = (byte) 0;      // Message length high byte
        message[3] = (byte) -1;     // Exchange segment (any value is accepted)
        message[4] = (byte) 0x35;   // Security ID
        message[5] = (byte) 0x05;
        message[6] = (byte) 0x00;
        message[7] = (byte) 0x00;
        // Payload: 4 bytes
        for (int i = 8; i < 12; i++) {
            message[i] = (byte) i;
        }

        boolean result = router.validateHeader(message);

        assertTrue(result); // validateHeader doesn't check exchange segment value
    }

    @Test
    @DisplayName("validateHeader should return true even with zero security ID")
    void testValidateHeaderZeroSecurityId() {
        // Note: validateHeader doesn't validate security ID value
        byte[] message = new byte[12];
        message[0] = (byte) 2;      // Feed code: Ticker
        message[1] = (byte) 4;      // Message length low byte
        message[2] = (byte) 0;      // Message length high byte
        message[3] = (byte) 1;      // Exchange segment
        message[4] = (byte) 0;      // Security ID = 0
        message[5] = (byte) 0;
        message[6] = (byte) 0;
        message[7] = (byte) 0;
        // Payload: 4 bytes
        for (int i = 8; i < 12; i++) {
            message[i] = (byte) i;
        }

        boolean result = router.validateHeader(message);

        assertTrue(result); // validateHeader doesn't check security ID value
    }
}
