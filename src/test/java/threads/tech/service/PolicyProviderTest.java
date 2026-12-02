package threads.tech.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class PolicyProviderTest {

    @Test
    void readsPolicyResourceAtConstruction() {
        assertNotNull(new PolicyProvider().getPolicy());
    }
}
