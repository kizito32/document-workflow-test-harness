package io.github.kizito32.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.intuit.karate.Results;
import com.intuit.karate.Runner;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/** Runs every Karate feature against the application started in-process on a random port. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "harness.step-delay-ms=50")
class EmbeddedKarateTest {

    @LocalServerPort
    int port;

    @Test
    void allFeaturesPass() {
        System.setProperty("harness.baseUrl", "http://localhost:" + port);

        // Serial on purpose: the features share one pipeline and toggle faults
        Results results = Runner.path("classpath:features").parallel(1);

        assertEquals(0, results.getFailCount(), results.getErrorMessages());
    }
}
