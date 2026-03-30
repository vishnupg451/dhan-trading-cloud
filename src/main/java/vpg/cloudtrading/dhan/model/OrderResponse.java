package vpg.cloudtrading.dhan.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Response model for order operations.
 * Maps to Dhan API response format.
 */
public class OrderResponse {
    @JsonProperty("orderId")
    private String orderId;
    
    @JsonProperty("orderStatus")
    private String orderStatus;
    
    @JsonProperty("message")
    private String message;
    
    @JsonProperty("errorType")
    private String errorType;
    
    @JsonProperty("errorCode")
    private String errorCode;
    
    @JsonProperty("errorMessage")
    private String errorMessage;

    // Getters and setters
    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }

    public String getOrderStatus() { return orderStatus; }
    public void setOrderStatus(String orderStatus) { this.orderStatus = orderStatus; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public String getErrorType() { return errorType; }
    public void setErrorType(String errorType) { this.errorType = errorType; }

    public String getErrorCode() { return errorCode; }
    public void setErrorCode(String errorCode) { this.errorCode = errorCode; }

    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
}
