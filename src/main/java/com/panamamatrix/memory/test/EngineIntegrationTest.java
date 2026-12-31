
package com.panamamatrix.integration;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * Unit tests for EngineIntegration.
 *
 * @author Prasad Kolte
 */
class EngineIntegrationTest {

    @Test
    void testEngineIntegrationExecution() {

        EngineIntegration engine = new EngineIntegration();

        assertDoesNotThrow(
                engine::execute,
                "Engine integration should execute without errors"
        );
    }

    @Test
    void testEngineIntegrationObjectCreation() {

        assertDoesNotThrow(
                EngineIntegration::new,
                "EngineIntegration object should be created successfully"
        );
    }
}
