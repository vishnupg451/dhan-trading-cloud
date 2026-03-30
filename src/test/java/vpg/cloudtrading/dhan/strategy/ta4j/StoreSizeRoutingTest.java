package vpg.cloudtrading.dhan.strategy.ta4j;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Assume;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.ssm.SsmClient;
import software.amazon.awssdk.services.ssm.model.GetParameterRequest;
import software.amazon.awssdk.services.ssm.model.GetParameterResponse;
import software.amazon.awssdk.services.ssm.model.Parameter;
import software.amazon.awssdk.services.ssm.model.ParameterNotFoundException;
import software.amazon.awssdk.services.ssm.model.PutParameterRequest;
import software.amazon.awssdk.services.ssm.model.PutParameterResponse;

/**
 * Property 18: Strategy Definition Store Size-Based Routing
 *
 * For any StrategyDefinition, if its serialized JSON size is under 4KB it SHALL be
 * persisted to AWS Parameter Store; if 4KB or larger it SHALL be persisted to S3.
 * In both cases, loading by strategyId SHALL return the equivalent definition.
 *
 * Validates: Requirements 8.7
 */
class StoreSizeRoutingTest {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule());
    private static final int SIZE_LIMIT = 4096;

    @Property(tries = 100)
    void smallDefinitionsRouteToParameterStore(
            @ForAll("smallStrategyDefinitions") StrategyDefinition definition) throws Exception {

        String json = MAPPER.writeValueAsString(definition);
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);

        // Precondition: definition must serialize to < 4KB
        Assume.that(bytes.length < SIZE_LIMIT);

        SsmClient ssmClient = mock(SsmClient.class);
        S3Client s3Client = mock(S3Client.class);
        StrategyDefinitionStoreProperties props = createProperties();
        StrategyDefinitionStore store = new StrategyDefinitionStore(ssmClient, s3Client, MAPPER, props);

        // Save
        when(ssmClient.putParameter(any(PutParameterRequest.class)))
                .thenReturn(PutParameterResponse.builder().build());
        store.save(definition);

        // Verify Parameter Store was used, S3 putObject was NOT used
        ArgumentCaptor<PutParameterRequest> ssmCaptor = ArgumentCaptor.forClass(PutParameterRequest.class);
        verify(ssmClient).putParameter(ssmCaptor.capture());
        verify(s3Client, never()).putObject(any(PutObjectRequest.class), any(RequestBody.class));

        PutParameterRequest captured = ssmCaptor.getValue();
        assert captured.name().equals(props.parameterStorePath(definition.strategyId())) :
                "SSM path mismatch: " + captured.name();

        // Verify round-trip: mock load from Parameter Store
        when(ssmClient.getParameter(any(GetParameterRequest.class)))
                .thenReturn(GetParameterResponse.builder()
                        .parameter(Parameter.builder().value(json).build())
                        .build());

        var loaded = store.load(definition.strategyId());
        assert loaded.isPresent() : "Load returned empty for small definition";
        assert loaded.get().equals(definition) :
                "Round-trip failed.\nOriginal:     " + definition +
                "\nLoaded: " + loaded.get();
    }

    @Property(tries = 100)
    void largeDefinitionsRouteToS3(
            @ForAll("largeStrategyDefinitions") StrategyDefinition definition) throws Exception {

        String json = MAPPER.writeValueAsString(definition);
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);

        // Precondition: definition must serialize to >= 4KB
        Assume.that(bytes.length >= SIZE_LIMIT);

        SsmClient ssmClient = mock(SsmClient.class);
        S3Client s3Client = mock(S3Client.class);
        StrategyDefinitionStoreProperties props = createProperties();
        StrategyDefinitionStore store = new StrategyDefinitionStore(ssmClient, s3Client, MAPPER, props);

        // Save
        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
                .thenReturn(PutObjectResponse.builder().build());
        store.save(definition);

        // Verify S3 was used, Parameter Store putParameter was NOT used
        ArgumentCaptor<PutObjectRequest> s3Captor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client).putObject(s3Captor.capture(), any(RequestBody.class));
        verify(ssmClient, never()).putParameter(any(PutParameterRequest.class));

        PutObjectRequest captured = s3Captor.getValue();
        assert captured.bucket().equals(props.getS3Bucket()) :
                "S3 bucket mismatch: " + captured.bucket();
        assert captured.key().equals(props.s3Key(definition.strategyId())) :
                "S3 key mismatch: " + captured.key();

        // Verify round-trip: mock load — SSM miss, then S3 hit
        when(ssmClient.getParameter(any(GetParameterRequest.class)))
                .thenThrow(ParameterNotFoundException.builder().message("not found").build());

        @SuppressWarnings("unchecked")
        ResponseBytes<GetObjectResponse> responseBytes = mock(ResponseBytes.class);
        when(responseBytes.asUtf8String()).thenReturn(json);
        when(s3Client.getObjectAsBytes(any(GetObjectRequest.class))).thenReturn(responseBytes);

        var loaded = store.load(definition.strategyId());
        assert loaded.isPresent() : "Load returned empty for large definition";
        assert loaded.get().equals(definition) :
                "Round-trip failed.\nOriginal:     " + definition +
                "\nLoaded: " + loaded.get();
    }

    // --- Helpers ---

    private StrategyDefinitionStoreProperties createProperties() {
        StrategyDefinitionStoreProperties props = new StrategyDefinitionStoreProperties(mock(SsmClient.class));
        props.setParameterStorePathPrefix("/trading/strategy-definitions");
        props.setS3Bucket("test-bucket");
        props.setS3KeyPrefix("strategy-definitions");
        props.setParameterStoreSizeLimit(SIZE_LIMIT);
        return props;
    }

    // --- Arbitrary providers ---

    /**
     * Generates small definitions that serialize to &lt; 4KB.
     * Uses short field values and minimal lists.
     */
    @Provide
    Arbitrary<StrategyDefinition> smallStrategyDefinitions() {
        return Combinators.combine(
                strategyIds(),
                Arbitraries.strings().alpha().ofMinLength(3).ofMaxLength(15),
                Arbitraries.strings().ascii().ofMinLength(0).ofMaxLength(30),
                barPeriods(),
                smallIndicatorLists(),
                smallRuleLists(),
                compositionExpressions()
        ).as((id, name, desc, period, indicators, rules, comp) ->
                new StrategyDefinition(id, name, desc, period,
                        indicators, rules, comp, rules, comp,
                        defaultOrderConfig(), defaultRiskManagement(),
                        List.of("11536"), fixedDateTime(), fixedDateTime()));
    }

    /**
     * Generates large definitions that serialize to &gt;= 4KB.
     * Uses long descriptions and many indicators/rules to push size over threshold.
     */
    @Provide
    Arbitrary<StrategyDefinition> largeStrategyDefinitions() {
        // Long description to ensure we exceed 4KB
        Arbitrary<String> longDescriptions = Arbitraries.strings()
                .alpha().ofMinLength(3000).ofMaxLength(4000);

        return Combinators.combine(
                strategyIds(),
                Arbitraries.strings().alpha().ofMinLength(10).ofMaxLength(30),
                longDescriptions,
                barPeriods(),
                largeIndicatorLists(),
                largeRuleLists(),
                compositionExpressions()
        ).as((id, name, desc, period, indicators, rules, comp) ->
                new StrategyDefinition(id, name, desc, period,
                        indicators, rules, comp, rules, comp,
                        defaultOrderConfig(), defaultRiskManagement(),
                        List.of("11536", "1333", "3045", "5678", "9012"),
                        fixedDateTime(), fixedDateTime()));
    }

    private Arbitrary<String> strategyIds() {
        return Arbitraries.strings().alpha().ofMinLength(3).ofMaxLength(15)
                .map(s -> s.toLowerCase() + "-v1");
    }

    private Arbitrary<String> barPeriods() {
        return Arbitraries.of("5s", "15s", "30s", "1m", "5m", "15m");
    }

    private Arbitrary<List<IndicatorDefinition>> smallIndicatorLists() {
        return indicatorDefinitions().list().ofMinSize(1).ofMaxSize(2);
    }

    private Arbitrary<List<IndicatorDefinition>> largeIndicatorLists() {
        return indicatorDefinitions().list().ofMinSize(5).ofMaxSize(10);
    }

    private Arbitrary<IndicatorDefinition> indicatorDefinitions() {
        return Combinators.combine(
                Arbitraries.strings().alpha().ofMinLength(2).ofMaxLength(8),
                Arbitraries.of("SMA", "EMA", "RSI", "VWAP", "OBV"),
                Arbitraries.just(Map.<String, Object>of("period", 14)),
                Arbitraries.of("CLOSE", "OPEN").injectNull(0.3)
        ).as(IndicatorDefinition::new);
    }

    private Arbitrary<List<RuleDefinition>> smallRuleLists() {
        return ruleDefinitions().list().ofMinSize(1).ofMaxSize(2);
    }

    private Arbitrary<List<RuleDefinition>> largeRuleLists() {
        return ruleDefinitions().list().ofMinSize(4).ofMaxSize(8);
    }

    private Arbitrary<RuleDefinition> ruleDefinitions() {
        return Combinators.combine(
                Arbitraries.strings().alpha().ofMinLength(2).ofMaxLength(10),
                Arbitraries.of("CROSSED_UP", "CROSSED_DOWN", "OVER", "UNDER"),
                Arbitraries.just(Map.<String, Object>of("left", "CLOSE", "right", "vwap"))
        ).as(RuleDefinition::new);
    }

    private Arbitrary<String> compositionExpressions() {
        return Arbitraries.of("rule1", "rule1 AND rule2");
    }

    private OrderConfig defaultOrderConfig() {
        return new OrderConfig(10, "MARKET", "INTRADAY", "NSE_EQ");
    }

    private RiskManagement defaultRiskManagement() {
        return new RiskManagement(2.0, 1.5, "15:15");
    }

    private LocalDateTime fixedDateTime() {
        return LocalDateTime.of(2026, 1, 15, 10, 30, 0);
    }
}
