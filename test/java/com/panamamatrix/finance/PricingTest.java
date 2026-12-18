package com.panamamatrix.finance;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PricingTest {

    // Test 1: Verify Monte Carlo Call Option Price
    @Test
    void testMonteCarloCallPrice() {

        OptionParameters option =
                new OptionParameters(100, 100, 0.05, 0.20, 1.0);

        double price =
                MonteCarlo.calculateCallPrice(option, 100000);

        assertTrue(price > 0,
                "Monte Carlo price should be greater than zero");

        System.out.println("Monte Carlo Price: " + price);
    }

    // Test 2: Verify Black-Scholes Call Option Price
    @Test
    void testBlackScholesCallPrice() {

        OptionParameters option =
                new OptionParameters(100, 100, 0.05, 0.20, 1.0);

        double price =
                BlackScholes.calculateCallPrice(option);

        assertTrue(price > 0,
                "Black-Scholes price should be greater than zero");

        System.out.println("Black-Scholes Price: " + price);
    }

    // Test 3: Compare Monte Carlo and Black-Scholes Prices
    @Test
    void testPricingComparison() {

        OptionParameters option =
                new OptionParameters(100, 100, 0.05, 0.20, 1.0);

        double monteCarloPrice =
                MonteCarlo.calculateCallPrice(option, 1_000_000);

        double blackScholesPrice =
                BlackScholes.calculateCallPrice(option);

        double difference =
                Math.abs(monteCarloPrice - blackScholesPrice);

        System.out.println("Monte Carlo Price: " + monteCarloPrice);
        System.out.println("Black-Scholes Price: " + blackScholesPrice);
        System.out.println("Price Difference: " + difference);

        assertTrue(difference < 0.20,
                "Monte Carlo and Black-Scholes prices differ too much");
    }

   
