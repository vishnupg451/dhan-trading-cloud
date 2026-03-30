package vpg.cloudtrading.dhan.strategy.ta4j;

/**
 * Thrown when a composition expression (entryComposition/exitComposition) cannot be parsed.
 */
public class CompositionParseException extends RuntimeException {

    public CompositionParseException(String message) {
        super(message);
    }
}
