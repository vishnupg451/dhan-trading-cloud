package vpg.cloudtrading.dhan.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import com.fasterxml.jackson.databind.ObjectMapper;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.NotBlank;
import software.amazon.awssdk.services.ssm.SsmClient;
import vpg.cloudtrading.dhan.config.ParameterStoreProperties;

/**
 * Feature: multi-strategy-per-client, Property 2: Path Construction Follows New Convention
 *
 * For any non-null clientId and strategyId, the constructed path equals
 * {prefix}/{clientId}/strategies/{strategyId}.
 *
 * Validates: Requirements 2.1, 11.1
 */
class StrategyAssignmentPathTest {

    private static final String TEST_PREFIX = "/dhan-trading/test";

    @Property(tries = 100)
    void pathFollowsNewConvention(@ForAll @NotBlank String clientId,
                                   @ForAll @NotBlank String strategyId) {
        ParameterStoreProperties props = new ParameterStoreProperties();
        props.setPrefix(TEST_PREFIX);

        SsmStrategyAssignmentStore store = new SsmStrategyAssignmentStore(
                mock(SsmClient.class), new ObjectMapper(), props);

        String expected = TEST_PREFIX + "/" + clientId + "/strategies/" + strategyId;
        assertEquals(expected, store.buildPath(clientId, strategyId));
    }
}
