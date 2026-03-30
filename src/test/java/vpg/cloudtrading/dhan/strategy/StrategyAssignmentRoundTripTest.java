package vpg.cloudtrading.dhan.strategy;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.ObjectMapper;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.NotBlank;
import net.jqwik.api.constraints.Size;

/**
 * Feature: multi-strategy-per-client, Property 1: StrategyAssignment JSON Round-Trip
 *
 * For any valid StrategyAssignment, serializing to JSON and deserializing back
 * produces an equivalent object.
 *
 * Validates: Requirements 2.3
 */
class StrategyAssignmentRoundTripTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Property(tries = 100)
    void strategyAssignmentSurvivesJsonRoundTrip(
            @ForAll @NotBlank String clientId,
            @ForAll @NotBlank String strategyId,
            @ForAll @Size(max = 10) List<@NotBlank String> universe,
            @ForAll("jsonSafeParameters") Map<String, Object> parameters
    ) throws Exception {
        StrategyAssignment original = new StrategyAssignment(clientId, strategyId, universe, parameters);

        String json = objectMapper.writeValueAsString(original);
        StrategyAssignment deserialized = objectMapper.readValue(json, StrategyAssignment.class);

        assertEquals(original.clientId(), deserialized.clientId());
        assertEquals(original.strategyId(), deserialized.strategyId());
        assertEquals(original.universe(), deserialized.universe());
        assertEquals(original.parameters().size(), deserialized.parameters().size());

        // Compare parameter values after round-trip (Jackson may change numeric types)
        for (Map.Entry<String, Object> entry : original.parameters().entrySet()) {
            Object deserializedValue = deserialized.parameters().get(entry.getKey());
            assertEquals(
                    String.valueOf(entry.getValue()),
                    String.valueOf(deserializedValue),
                    "Mismatch for parameter key: " + entry.getKey()
            );
        }
    }

    @Provide
    Arbitrary<Map<String, Object>> jsonSafeParameters() {
        Arbitrary<String> keys = Arbitraries.strings().alpha().ofMinLength(1).ofMaxLength(20);
        Arbitrary<Object> values = Arbitraries.oneOf(
                Arbitraries.strings().ofMaxLength(50).map(s -> (Object) s),
                Arbitraries.integers().between(-10000, 10000).map(i -> (Object) i),
                Arbitraries.doubles().between(-10000.0, 10000.0)
                        .filter(d -> !d.isNaN() && !d.isInfinite())
                        .map(d -> (Object) d),
                Arbitraries.of(true, false).map(b -> (Object) b)
        );
        return Arbitraries.maps(keys, values).ofMaxSize(10);
    }
}
