
package com.panamamatrix.nativeinterop;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NativeCalculatorTest {

    @Test
    void testAddition() throws Throwable {
        try (NativeCalculator calculator = new NativeCalculator()) {
            assertEquals(30, calculator.add(10, 20));
        }
    }

    @Test
    void testMultiplication() throws Throwable {
        try (NativeCalculator calculator = new NativeCalculator()) {
            assertEquals(200, calculator.multiply(10, 20));
        }
    }

    @Test
    void testCallOptionPayoff() throws Throwable {
        try (NativeCalculator calculator = new NativeCalculator()) {
            assertEquals(20.0, calculator.callPayoff(120.0, 100.0));
        }
    }

    @Test
    void testPutOptionPayoff() throws Throwable {
        try (NativeCalculator calculator = new NativeCalculator()) {
            assertEquals(20.0, calculator.putPayoff(80.0, 100.0));
        }
    }

    @Test
    void testBothPayoffsAtTheMoney() throws Throwable {
        try (NativeCalculator calculator = new NativeCalculator()) {
            assertEquals(0.0, calculator.callPayoff(100.0, 100.0));
            assertEquals(0.0, calculator.putPayoff(100.0, 100.0));
        }
    }

    @Test
    void testZeroSpotPayoffs() throws Throwable {
        try (NativeCalculator calculator = new NativeCalculator()) {
            assertEquals(0.0, calculator.callPayoff(0.0, 100.0));
            assertEquals(100.0, calculator.putPayoff(0.0, 100.0));
        }
    }
}
