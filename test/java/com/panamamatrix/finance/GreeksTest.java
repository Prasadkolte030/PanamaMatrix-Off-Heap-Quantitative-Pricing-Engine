
package com.panamamatrix.finance;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for Option Greeks calculations.
 * Tests Delta and Gamma using the Black-Scholes model.
 */
class GreeksTest {
    private final OptionGreeks optionGreeks = new OptionGreeks();

    // Standard option parameters
    private OptionParameters createValidOption() {
        return new OptionParameters(
                100.0,  // Stock price
                100.0,  // Strike price
                0.05,   // Risk-free rate
                0.20,   // Volatility
                1.0     // Time to maturity
        );
    }

    @Test
    void testDeltaIsPositive() {
        OptionParameters option = createValidOption();

        double delta = optionGreeks.calculateDelta(option);

        assertTrue(delta > 0.0,
                "Call option Delta should be positive");
    }

    @Test
    void testDeltaIsLessThanOne() {
        OptionParameters option = createValidOption();
        double delta = optionGreeks.calculateDelta(option);

        assertTrue(delta < 1.0,
                "Call option Delta should be less than 1");
    }

    @Test
    void testDeltaIsWithinExpectedRange() {
        OptionParameters option = createValidOption();

        double delta = optionGreeks.calculateDelta(option);

        assertEquals(0.6368, delta, 0.01,
                "Delta should be approximately 0.637");
    }

    @Test
    void testGammaIsPositive() {
        OptionParameters option = createValidOption();

        double gamma = optionGreeks.calculateGamma(option);

        assertTrue(gamma > 0.0,
                "Call option Gamma should be positive");
    }

    @Test
    void testGammaIsWithinExpectedRange() {
        OptionParameters option = createValidOption();

        double gamma = optionGreeks.calculateGamma(option);

        assertEquals(0.0188, gamma, 0.002,
                "Gamma should be approximately 0.0188");
    }

    @Test
    void testDeltaWithNullOption() {
        assertThrows(IllegalArgumentException.class,
                () -> optionGreeks.calculateDelta(null));
    }

    @Test
    void testGammaWithNullOption() {
        assertThrows(IllegalArgumentException.class,
                () -> optionGreeks.calculateGamma(null));
    }

    @Test
    void testDeltaWithInvalidStockPrice() {
        // The OptionParameters constructor must allow this value
        // for the OptionGreeks validation to be tested.
        OptionParameters option = new OptionParameters(
                0.001,
                100.0,
                0.05,
                0.20,
                1.0
        );

        assertThrows(IllegalArgumentException.class,
                () -> optionGreeks.calculateDelta(option));
    }

    @Test
    void testGammaWithInvalidStockPrice() {
        OptionParameters option = new OptionParameters(
                0.001,
                100.0,
                0.05,
                0.20,
                1.0
        );

        assertThrows(IllegalArgumentException.class,
                () -> optionGreeks.calculateGamma(option));
    }
}

