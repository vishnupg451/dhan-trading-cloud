package vpg.cloudtrading.dhan.strategy.ta4j;

import java.util.List;

public record ValidationResult(
    boolean valid,
    List<ValidationError> errors
) {}
