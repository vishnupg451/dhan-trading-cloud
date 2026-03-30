package vpg.cloudtrading.dhan.strategy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.NotBlank;
import net.jqwik.api.constraints.Size;
import software.amazon.awssdk.services.ssm.SsmClient;
import software.amazon.awssdk.services.ssm.model.DeleteParameterRequest;
import software.amazon.awssdk.services.ssm.model.DeleteParameterResponse;
import software.amazon.awssdk.services.ssm.model.GetParameterRequest;
import software.amazon.awssdk.services.ssm.model.GetParameterResponse;
import software.amazon.awssdk.services.ssm.model.GetParametersByPathRequest;
import software.amazon.awssdk.services.ssm.model.GetParametersByPathResponse;
import software.amazon.awssdk.services.ssm.model.Parameter;
import software.amazon.awssdk.services.ssm.model.ParameterNotFoundException;
import software.amazon.awssdk.services.ssm.model.PutParameterRequest;
import software.amazon.awssdk.services.ssm.model.PutParameterResponse;
import vpg.cloudtrading.dhan.config.ParameterStoreProperties;

/**
 * Feature: persist-strategy-assignments
 * Property 2: Save-then-Load Round-Trip
 * Property 3: Unassign Removes Persisted Assignment
 *
 * Uses an in-memory map behind a mocked SsmClient to verify store behavior
 * without hitting real AWS infrastructure.
 *
 * Validates: Requirements 2.1, 2.3, 3.1
 */
class SsmStrategyAssignmentStoreTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private SsmStrategyAssignmentStore createStoreWithInMemoryBackend(Map<String, String> storage) {
        SsmClient ssmClient = mock(SsmClient.class);
        ParameterStoreProperties props = new ParameterStoreProperties();
        props.setPrefix("/dhan-trading/test");

        // Mock PutParameter: capture value into in-memory map
        when(ssmClient.putParameter(any(PutParameterRequest.class))).thenAnswer(invocation -> {
            PutParameterRequest req = invocation.getArgument(0);
            storage.put(req.name(), req.value());
            return PutParameterResponse.builder().build();
        });

        // Mock GetParameter: return from in-memory map or throw ParameterNotFoundException
        when(ssmClient.getParameter(any(GetParameterRequest.class))).thenAnswer(invocation -> {
            GetParameterRequest req = invocation.getArgument(0);
            String value = storage.get(req.name());
            if (value == null) {
                throw ParameterNotFoundException.builder().message("not found").build();
            }
            return GetParameterResponse.builder()
                    .parameter(Parameter.builder().value(value).build())
                    .build();
        });

        // Mock DeleteParameter: remove from in-memory map
        when(ssmClient.deleteParameter(any(DeleteParameterRequest.class))).thenAnswer(invocation -> {
            DeleteParameterRequest req = invocation.getArgument(0);
            if (storage.remove(req.name()) == null) {
                throw ParameterNotFoundException.builder().message("not found").build();
            }
            return DeleteParameterResponse.builder().build();
        });

        // Mock GetParametersByPath: return all entries matching the path prefix
        when(ssmClient.getParametersByPath(any(GetParametersByPathRequest.class))).thenAnswer(invocation -> {
            GetParametersByPathRequest req = invocation.getArgument(0);
            String pathPrefix = req.path();
            List<Parameter> matchingParams = storage.entrySet().stream()
                    .filter(e -> e.getKey().startsWith(pathPrefix))
                    .map(e -> Parameter.builder().name(e.getKey()).value(e.getValue()).build())
                    .toList();
            return GetParametersByPathResponse.builder().parameters(matchingParams).build();
        });

        return new SsmStrategyAssignmentStore(ssmClient, objectMapper, props);
    }

    // Feature: persist-strategy-assignments, Property 2: Save-then-Load Round-Trip
    @Property(tries = 100)
    void saveThenLoadReturnsEquivalentAssignment(
            @ForAll @NotBlank String clientId,
            @ForAll @NotBlank String strategyId,
            @ForAll @Size(max = 10) List<@NotBlank String> universe,
            @ForAll("jsonSafeParameters") Map<String, Object> parameters
    ) {
        Map<String, String> storage = new HashMap<>();
        SsmStrategyAssignmentStore store = createStoreWithInMemoryBackend(storage);

        StrategyAssignment original = new StrategyAssignment(clientId, strategyId, universe, parameters);
        store.save(original);

        Optional<StrategyAssignment> loaded = store.load(clientId, strategyId);

        assertTrue(loaded.isPresent(), "load() should return a value after save()");
        assertEquals(original.clientId(), loaded.get().clientId());
        assertEquals(original.strategyId(), loaded.get().strategyId());
        assertEquals(original.universe(), loaded.get().universe());
        assertEquals(original.parameters().size(), loaded.get().parameters().size());

        for (Map.Entry<String, Object> entry : original.parameters().entrySet()) {
            Object loadedValue = loaded.get().parameters().get(entry.getKey());
            assertEquals(
                    String.valueOf(entry.getValue()),
                    String.valueOf(loadedValue),
                    "Mismatch for parameter key: " + entry.getKey()
            );
        }
    }

    // Feature: persist-strategy-assignments, Property 3: Unassign Removes Persisted Assignment
    @Property(tries = 100)
    void deleteThenLoadReturnsEmpty(
            @ForAll @NotBlank String clientId,
            @ForAll @NotBlank String strategyId,
            @ForAll @Size(max = 10) List<@NotBlank String> universe,
            @ForAll("jsonSafeParameters") Map<String, Object> parameters
    ) {
        Map<String, String> storage = new HashMap<>();
        SsmStrategyAssignmentStore store = createStoreWithInMemoryBackend(storage);

        StrategyAssignment assignment = new StrategyAssignment(clientId, strategyId, universe, parameters);
        store.save(assignment);
        store.delete(clientId, strategyId);

        Optional<StrategyAssignment> loaded = store.load(clientId, strategyId);
        assertTrue(loaded.isEmpty(), "load() should return empty after delete()");
    }

    // Feature: multi-strategy-per-client, Property 3: Save-then-LoadAll Round-Trip
    // **Validates: Requirements 3.1, 9.1, 9.3**
    @Property(tries = 100)
    void saveMultipleThenLoadAllReturnsAll(
            @ForAll @NotBlank String clientId,
            @ForAll @Size(min = 1, max = 5) List<@NotBlank String> strategyIds,
            @ForAll("jsonSafeParameters") Map<String, Object> parameters
    ) {
        // Deduplicate strategyIds to ensure distinct keys
        List<String> distinctStrategyIds = strategyIds.stream().distinct().toList();

        Map<String, String> storage = new HashMap<>();
        SsmStrategyAssignmentStore store = createStoreWithInMemoryBackend(storage);

        // Save one assignment per distinct strategyId, all for the same clientId
        for (String strategyId : distinctStrategyIds) {
            StrategyAssignment assignment = new StrategyAssignment(clientId, strategyId, List.of(), parameters);
            store.save(assignment);
        }

        // loadAll should return exactly the number of distinct strategyIds saved
        List<StrategyAssignment> loaded = store.loadAll(clientId);
        assertEquals(distinctStrategyIds.size(), loaded.size(),
                "loadAll() should return all saved assignments");

        // Every saved strategyId should appear in the loaded results
        Set<String> loadedStrategyIds = loaded.stream()
                .map(StrategyAssignment::strategyId)
                .collect(Collectors.toSet());
        for (String strategyId : distinctStrategyIds) {
            assertTrue(loadedStrategyIds.contains(strategyId),
                    "loadAll() should contain strategyId: " + strategyId);
        }

        // All loaded assignments should have the correct clientId
        for (StrategyAssignment a : loaded) {
            assertEquals(clientId, a.clientId(), "All loaded assignments should have the same clientId");
        }
    }

    // Feature: multi-strategy-per-client, Property 4: Delete Removes Only the Targeted Assignment
    // **Validates: Requirements 4.1, 4.2, 9.2**
    @Property(tries = 100)
    void deleteRemovesOnlyTargetedAssignment(
            @ForAll @NotBlank String clientId,
            @ForAll @Size(min = 2, max = 5) List<@NotBlank String> strategyIds,
            @ForAll("jsonSafeParameters") Map<String, Object> parameters
    ) {
        // Deduplicate strategyIds; skip if fewer than 2 remain
        List<String> distinctStrategyIds = strategyIds.stream().distinct().toList();
        if (distinctStrategyIds.size() < 2) {
            return;
        }

        Map<String, String> storage = new HashMap<>();
        SsmStrategyAssignmentStore store = createStoreWithInMemoryBackend(storage);

        // Save one assignment per distinct strategyId, all for the same clientId
        for (String strategyId : distinctStrategyIds) {
            StrategyAssignment assignment = new StrategyAssignment(clientId, strategyId, List.of(), parameters);
            store.save(assignment);
        }

        // Delete the first strategyId
        String deletedStrategyId = distinctStrategyIds.get(0);
        store.delete(clientId, deletedStrategyId);

        // load(deleted) should return empty
        Optional<StrategyAssignment> deletedResult = store.load(clientId, deletedStrategyId);
        assertTrue(deletedResult.isEmpty(),
                "load() should return empty for deleted strategyId: " + deletedStrategyId);

        // loadAll should return exactly N-1 assignments
        List<StrategyAssignment> remaining = store.loadAll(clientId);
        assertEquals(distinctStrategyIds.size() - 1, remaining.size(),
                "loadAll() should return N-1 assignments after deleting one");

        // All remaining strategyIds (not the deleted one) should be present
        Set<String> remainingStrategyIds = remaining.stream()
                .map(StrategyAssignment::strategyId)
                .collect(Collectors.toSet());
        for (int i = 1; i < distinctStrategyIds.size(); i++) {
            String expectedId = distinctStrategyIds.get(i);
            assertTrue(remainingStrategyIds.contains(expectedId),
                    "loadAll() should still contain strategyId: " + expectedId);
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
