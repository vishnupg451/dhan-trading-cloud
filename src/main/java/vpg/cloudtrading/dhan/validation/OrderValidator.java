package vpg.cloudtrading.dhan.validation;

import java.math.BigDecimal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import vpg.cloudtrading.dhan.model.OrderRequest;
import vpg.cloudtrading.dhan.model.OrderType;

/**
 * Validator for order requests before submission to Dhan API.
 * Validates quantity, price, order type constraints, exchange segment, and product type.
 */
@Component
public class OrderValidator {

    private static final Logger log = LoggerFactory.getLogger(OrderValidator.class);

    private final OrderValidationConfig config;

    public OrderValidator(OrderValidationConfig config) {
        this.config = config;
    }

    /**
     * Validates an order request against Dhan API constraints.
     *
     * @param request the order request to validate
     * @throws OrderValidationException if validation fails
     */
    public void validate(OrderRequest request) {
        log.debug("Validating order request for instrument: {}", request.getSecurityId());

        validateRequired(request);
        validateQuantity(request);
        validatePrice(request);
        validateOrderTypeConstraints(request);
        validateExchangeSegment(request);
        validateProductType(request);

        log.debug("Order validation passed for instrument: {}", request.getSecurityId());
    }

    private void validateRequired(OrderRequest request) {
        if (request.getSecurityId() == null || request.getSecurityId().trim().isEmpty()) {
            throw new OrderValidationException("Instrument token is required");
        }
        if (request.getExchangeSegment() == null || request.getExchangeSegment().trim().isEmpty()) {
            throw new OrderValidationException("Exchange segment is required");
        }
        if (request.getTransactionType() == null) {
            throw new OrderValidationException("Transaction type is required");
        }
        if (request.getOrderType() == null) {
            throw new OrderValidationException("Order type is required");
        }
        if (request.getProductType() == null) {
            throw new OrderValidationException("Product type is required");
        }
    }

    private void validateQuantity(OrderRequest request) {
        int quantity = request.getQuantity();

        // Quantity must be positive
        if (quantity <= 0) {
            throw new OrderValidationException("Quantity must be positive, got: " + quantity);
        }

        // Quantity must meet minimum
        if (quantity < config.getMinQuantity()) {
            throw new OrderValidationException(
                String.format("Quantity must be at least %d, got: %d", config.getMinQuantity(), quantity)
            );
        }

        // Quantity must not exceed maximum
        if (quantity > config.getMaxQuantity()) {
            throw new OrderValidationException(
                String.format("Quantity must not exceed %d, got: %d", config.getMaxQuantity(), quantity)
            );
        }

        // Quantity must be a multiple of lot size
        if (quantity % config.getLotSize() != 0) {
            throw new OrderValidationException(
                String.format("Quantity must be a multiple of lot size %d, got: %d", config.getLotSize(), quantity)
            );
        }
    }

    private void validatePrice(OrderRequest request) {
        OrderType orderType = request.getOrderType();
        BigDecimal price = request.getPrice();
        BigDecimal triggerPrice = request.getTriggerPrice();

        // LIMIT and STOP_LOSS orders require price
        if ((orderType == OrderType.LIMIT || orderType == OrderType.STOP_LOSS) && price == null) {
            throw new OrderValidationException(orderType + " orders require a price");
        }

        // STOP_LOSS and STOP_LOSS_MARKET orders require trigger price
        if ((orderType == OrderType.STOP_LOSS || orderType == OrderType.STOP_LOSS_MARKET) && triggerPrice == null) {
            throw new OrderValidationException(orderType + " orders require a trigger price");
        }

        // Validate price is positive
        if (price != null) {
            if (price.compareTo(BigDecimal.ZERO) <= 0) {
                throw new OrderValidationException("Price must be positive, got: " + price);
            }

            // Validate price meets minimum
            if (price.compareTo(config.getMinPrice()) < 0) {
                throw new OrderValidationException(
                    String.format("Price must be at least %s, got: %s", config.getMinPrice(), price)
                );
            }

            // Validate price does not exceed maximum
            if (price.compareTo(config.getMaxPrice()) > 0) {
                throw new OrderValidationException(
                    String.format("Price must not exceed %s, got: %s", config.getMaxPrice(), price)
                );
            }

            // Validate price is a multiple of tick size
            BigDecimal tickSize = config.getTickSize();
            BigDecimal remainder = price.remainder(tickSize);
            if (remainder.compareTo(BigDecimal.ZERO) != 0) {
                throw new OrderValidationException(
                    String.format("Price must be a multiple of tick size %s, got: %s", tickSize, price)
                );
            }
        }

        // Validate trigger price is positive
        if (triggerPrice != null && triggerPrice.compareTo(BigDecimal.ZERO) <= 0) {
            throw new OrderValidationException("Trigger price must be positive, got: " + triggerPrice);
        }
    }

    private void validateOrderTypeConstraints(OrderRequest request) {
        OrderType orderType = request.getOrderType();

        // Validate order type is supported
        if (!config.getSupportedOrderTypes().contains(orderType)) {
            throw new OrderValidationException(
                String.format("Order type %s is not supported. Supported types: %s",
                    orderType, config.getSupportedOrderTypes())
            );
        }
    }

    private void validateExchangeSegment(OrderRequest request) {
        String exchangeSegment = request.getExchangeSegment();

        // Validate exchange segment is supported
        if (!config.getSupportedExchangeSegments().contains(exchangeSegment)) {
            throw new OrderValidationException(
                String.format("Exchange segment %s is not supported. Supported segments: %s",
                    exchangeSegment, config.getSupportedExchangeSegments())
            );
        }
    }

    private void validateProductType(OrderRequest request) {
        String productType = request.getProductType().name();

        // Validate product type is supported
        if (!config.getSupportedProductTypes().contains(productType)) {
            throw new OrderValidationException(
                String.format("Product type %s is not supported. Supported types: %s",
                    productType, config.getSupportedProductTypes())
            );
        }
    }
}
