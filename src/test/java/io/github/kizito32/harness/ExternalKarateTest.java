package io.github.kizito32.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.intuit.karate.Results;
import com.intuit.karate.Runner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Runs the same Karate features against an already-deployed instance, for example the Docker
 * container in CI. Enabled only when -Dharness.external.url=http://host:port is supplied.
 */
@EnabledIfSystemProperty(named = "harness.external.url", matches = ".+")
class ExternalKarateTest {

    @Test
    void allFeaturesPassAgainstDeployedInstance() {
        System.setProperty("harness.baseUrl", System.getProperty("harness.external.url"));

        Results results = Runner.path("classpath:features").parallel(1);

        assertEquals(0, results.getFailCount(), results.getErrorMessages());
    }
}
