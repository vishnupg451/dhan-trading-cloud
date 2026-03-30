package vpg.cloudtrading.dhan.validation;

/**
 * Exception thrown when message validation fails.
 */
public class MessageValidationException extends RuntimeException {
    
    public MessageValidationException(String message) {
        super(message);
    }
    
    public MessageValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}
