package vpg.cloudtrading.dhan.validation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import vpg.cloudtrading.dhan.model.DepthData;
import vpg.cloudtrading.dhan.model.DepthLevel;
import vpg.cloudtrading.dhan.model.QuoteData;
import vpg.cloudtrading.dhan.model.TickerData;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for DefaultMessageValidator.
 */
@DisplayName("DefaultMessageValidator Tests")
class DefaultMessageValidatorTest {
    
    private DefaultMessageValidator validator;
    
    @BeforeEach
    void setUp() {
        MessageValidationConfig config = new MessageValidationConfig();
        validator = new DefaultMessageValidator(config);
    }
    
    // Ticker Data Validation Tests
    
    @Test
    @DisplayName("Valid ticker data should pass validation")
    void testValidTickerData() {
        TickerData data = new TickerData(
            "1333", "1", "2025-02-15T10:30:00", 2250.50, 100000L,
            2240.00, 2260.00, 2235.00, 2245.00, 0.50
        );
        
        assertDoesNotThrow(() -> validator.validateTickerData(data));
    }
    
    @Test
    @DisplayName("Null ticker data should fail validation")
    void testNullTickerData() {
        assertThrows(MessageValidationException.class, 
            () -> validator.validateTickerData(null));
    }
    
    @Test
    @DisplayName("Null instrument token should fail validation")
    void testNullInstrumentToken() {
        TickerData data = new TickerData(
            null, "1", "2025-02-15T10:30:00", 2250.50, 100000L,
            2240.00, 2260.00, 2235.00, 2245.00, 0.50
        );
        
        assertThrows(MessageValidationException.class, 
            () -> validator.validateTickerData(data));
    }
    
    @Test
    @DisplayName("Empty instrument token should fail validation")
    void testEmptyInstrumentToken() {
        TickerData data = new TickerData(
            "", "1", "2025-02-15T10:30:00", 2250.50, 100000L,
            2240.00, 2260.00, 2235.00, 2245.00, 0.50
        );
        
        assertThrows(MessageValidationException.class, 
            () -> validator.validateTickerData(data));
    }
    
    @Test
    @DisplayName("Invalid instrument token should fail validation")
    void testInvalidInstrumentToken() {
        TickerData data = new TickerData(
            "invalid", "1", "2025-02-15T10:30:00", 2250.50, 100000L,
            2240.00, 2260.00, 2235.00, 2245.00, 0.50
        );
        
        assertThrows(MessageValidationException.class, 
            () -> validator.validateTickerData(data));
    }
    
    @Test
    @DisplayName("Negative instrument token should fail validation")
    void testNegativeInstrumentToken() {
        TickerData data = new TickerData(
            "-1333", "1", "2025-02-15T10:30:00", 2250.50, 100000L,
            2240.00, 2260.00, 2235.00, 2245.00, 0.50
        );
        
        assertThrows(MessageValidationException.class, 
            () -> validator.validateTickerData(data));
    }
    
    @Test
    @DisplayName("Null exchange segment should fail validation")
    void testNullExchangeSegment() {
        TickerData data = new TickerData(
            "1333", null, "2025-02-15T10:30:00", 2250.50, 100000L,
            2240.00, 2260.00, 2235.00, 2245.00, 0.50
        );
        
        assertThrows(MessageValidationException.class, 
            () -> validator.validateTickerData(data));
    }
    
    @Test
    @DisplayName("Null LTP should fail validation")
    void testNullLtp() {
        TickerData data = new TickerData(
            "1333", "1", "2025-02-15T10:30:00", null, 100000L,
            2240.00, 2260.00, 2235.00, 2245.00, 0.50
        );
        
        assertThrows(MessageValidationException.class, 
            () -> validator.validateTickerData(data));
    }
    
    @Test
    @DisplayName("Negative LTP should fail validation")
    void testNegativeLtp() {
        TickerData data = new TickerData(
            "1333", "1", "2025-02-15T10:30:00", -2250.50, 100000L,
            2240.00, 2260.00, 2235.00, 2245.00, 0.50
        );
        
        assertThrows(MessageValidationException.class, 
            () -> validator.validateTickerData(data));
    }
    
    @Test
    @DisplayName("Null volume should fail validation")
    void testNullVolume() {
        TickerData data = new TickerData(
            "1333", "1", "2025-02-15T10:30:00", 2250.50, null,
            2240.00, 2260.00, 2235.00, 2245.00, 0.50
        );
        
        assertThrows(MessageValidationException.class, 
            () -> validator.validateTickerData(data));
    }
    
    @Test
    @DisplayName("Negative volume should fail validation")
    void testNegativeVolume() {
        TickerData data = new TickerData(
            "1333", "1", "2025-02-15T10:30:00", 2250.50, -100000L,
            2240.00, 2260.00, 2235.00, 2245.00, 0.50
        );
        
        assertThrows(MessageValidationException.class, 
            () -> validator.validateTickerData(data));
    }
    
    @Test
    @DisplayName("Negative price should fail validation")
    void testNegativePrice() {
        TickerData data = new TickerData(
            "1333", "1", "2025-02-15T10:30:00", 2250.50, 100000L,
            -2240.00, 2260.00, 2235.00, 2245.00, 0.50
        );
        
        assertThrows(MessageValidationException.class, 
            () -> validator.validateTickerData(data));
    }
    
    // Quote Data Validation Tests
    
    @Test
    @DisplayName("Valid quote data should pass validation")
    void testValidQuoteData() {
        QuoteData data = new QuoteData(
            "1333", "1", "2025-02-15T10:30:00", 2250.50, "2025-02-15T10:30:00",
            100L, 100000L, 1000L, 1000L, 2245.00, 5.50, 0.24,
            2240.00, 2260.00, 2235.00, 2245.00, 2300.00, 2200.00,
            2249.50, 2251.50, 100L, 100L
        );
        
        assertDoesNotThrow(() -> validator.validateQuoteData(data));
    }
    
    @Test
    @DisplayName("Null quote data should fail validation")
    void testNullQuoteData() {
        assertThrows(MessageValidationException.class, 
            () -> validator.validateQuoteData(null));
    }
    
    @Test
    @DisplayName("Null buy price should pass validation (optional)")
    void testNullBuyPrice() {
        QuoteData data = new QuoteData(
            "1333", "1", "2025-02-15T10:30:00", 2250.50, "2025-02-15T10:30:00",
            100L, 100000L, 1000L, 1000L, 2245.00, 5.50, 0.24,
            2240.00, 2260.00, 2235.00, 2245.00, 2300.00, 2200.00,
            null, 2251.50, 100L, 100L
        );
        
        assertDoesNotThrow(() -> validator.validateQuoteData(data));
    }
    
    // Depth Data Validation Tests
    
    @Test
    @DisplayName("Valid 5-level depth data should pass validation")
    void testValidDepthData() {
        List<DepthLevel> bids = List.of(
            new DepthLevel(BigDecimal.valueOf(2249.50), 100, 5),
            new DepthLevel(BigDecimal.valueOf(2249.00), 150, 3),
            new DepthLevel(BigDecimal.valueOf(2248.50), 200, 7),
            new DepthLevel(BigDecimal.valueOf(2248.00), 120, 4),
            new DepthLevel(BigDecimal.valueOf(2247.50), 180, 6)
        );
        
        List<DepthLevel> asks = List.of(
            new DepthLevel(BigDecimal.valueOf(2250.50), 100, 5),
            new DepthLevel(BigDecimal.valueOf(2251.00), 150, 3),
            new DepthLevel(BigDecimal.valueOf(2251.50), 200, 7),
            new DepthLevel(BigDecimal.valueOf(2252.00), 120, 4),
            new DepthLevel(BigDecimal.valueOf(2252.50), 180, 6)
        );
        
        DepthData data = new DepthData(
            "1333", "1", "2025-02-15T10:30:00", 2250.50, bids, asks
        );
        
        assertDoesNotThrow(() -> validator.validateDepthData(data));
    }
    
    @Test
    @DisplayName("Null depth data should fail validation")
    void testNullDepthData() {
        assertThrows(MessageValidationException.class, 
            () -> validator.validateDepthData(null));
    }
    
    @Test
    @DisplayName("Null bids should fail validation")
    void testNullBids() {
        DepthData data = new DepthData(
            "1333", "1", "2025-02-15T10:30:00", 2250.50, null, List.of()
        );
        
        assertThrows(MessageValidationException.class, 
            () -> validator.validateDepthData(data));
    }
    
    @Test
    @DisplayName("Null asks should fail validation")
    void testNullAsks() {
        DepthData data = new DepthData(
            "1333", "1", "2025-02-15T10:30:00", 2250.50, List.of(), null
        );
        
        assertThrows(MessageValidationException.class, 
            () -> validator.validateDepthData(data));
    }
    
    @Test
    @DisplayName("Empty bids should fail validation")
    void testEmptyBids() {
        DepthData data = new DepthData(
            "1333", "1", "2025-02-15T10:30:00", 2250.50, List.of(), List.of()
        );
        
        assertThrows(MessageValidationException.class, 
            () -> validator.validateDepthData(data));
    }
    
    @Test
    @DisplayName("Null depth level should fail validation")
    void testNullDepthLevel() {
        List<DepthLevel> bids = new ArrayList<>();
        bids.add(new DepthLevel(BigDecimal.valueOf(2249.50), 100, 5));
        bids.add(null);
        bids.add(new DepthLevel(BigDecimal.valueOf(2248.50), 200, 7));
        
        List<DepthLevel> asks = List.of(
            new DepthLevel(BigDecimal.valueOf(2250.50), 100, 5),
            new DepthLevel(BigDecimal.valueOf(2251.00), 150, 3),
            new DepthLevel(BigDecimal.valueOf(2251.50), 200, 7)
        );
        
        DepthData data = new DepthData(
            "1333", "1", "2025-02-15T10:30:00", 2250.50, bids, asks
        );
        
        assertThrows(MessageValidationException.class, 
            () -> validator.validateDepthData(data));
    }
    
    @Test
    @DisplayName("Negative price in depth level should fail validation")
    void testNegativeDepthLevelPrice() {
        List<DepthLevel> bids = List.of(
            new DepthLevel(BigDecimal.valueOf(-2249.50), 100, 5)
        );
        
        List<DepthLevel> asks = List.of(
            new DepthLevel(BigDecimal.valueOf(2250.50), 100, 5)
        );
        
        DepthData data = new DepthData(
            "1333", "1", "2025-02-15T10:30:00", 2250.50, bids, asks
        );
        
        assertThrows(MessageValidationException.class, 
            () -> validator.validateDepthData(data));
    }
    
    @Test
    @DisplayName("Zero price in depth level should fail validation")
    void testZeroDepthLevelPrice() {
        List<DepthLevel> bids = List.of(
            new DepthLevel(BigDecimal.ZERO, 100, 5)
        );
        
        List<DepthLevel> asks = List.of(
            new DepthLevel(BigDecimal.valueOf(2250.50), 100, 5)
        );
        
        DepthData data = new DepthData(
            "1333", "1", "2025-02-15T10:30:00", 2250.50, bids, asks
        );
        
        assertThrows(MessageValidationException.class, 
            () -> validator.validateDepthData(data));
    }
    
    @Test
    @DisplayName("Negative quantity in depth level should fail validation")
    void testNegativeDepthLevelQuantity() {
        List<DepthLevel> bids = List.of(
            new DepthLevel(BigDecimal.valueOf(2249.50), -100, 5)
        );
        
        List<DepthLevel> asks = List.of(
            new DepthLevel(BigDecimal.valueOf(2250.50), 100, 5)
        );
        
        DepthData data = new DepthData(
            "1333", "1", "2025-02-15T10:30:00", 2250.50, bids, asks
        );
        
        assertThrows(MessageValidationException.class, 
            () -> validator.validateDepthData(data));
    }
    
    @Test
    @DisplayName("Negative orders in depth level should fail validation")
    void testNegativeDepthLevelOrders() {
        List<DepthLevel> bids = List.of(
            new DepthLevel(BigDecimal.valueOf(2249.50), 100, -5)
        );
        
        List<DepthLevel> asks = List.of(
            new DepthLevel(BigDecimal.valueOf(2250.50), 100, 5)
        );
        
        DepthData data = new DepthData(
            "1333", "1", "2025-02-15T10:30:00", 2250.50, bids, asks
        );
        
        assertThrows(MessageValidationException.class, 
            () -> validator.validateDepthData(data));
    }
    
    @Test
    @DisplayName("Null timestamp should pass validation")
    void testNullTimestamp() {
        TickerData data = new TickerData(
            "1333", "1", null, 2250.50, 100000L,
            2240.00, 2260.00, 2235.00, 2245.00, 0.50
        );
        
        assertDoesNotThrow(() -> validator.validateTickerData(data));
    }
    
    @Test
    @DisplayName("Null change should pass validation")
    void testNullChange() {
        TickerData data = new TickerData(
            "1333", "1", "2025-02-15T10:30:00", 2250.50, 100000L,
            2240.00, 2260.00, 2235.00, 2245.00, null
        );
        
        assertDoesNotThrow(() -> validator.validateTickerData(data));
    }
}
