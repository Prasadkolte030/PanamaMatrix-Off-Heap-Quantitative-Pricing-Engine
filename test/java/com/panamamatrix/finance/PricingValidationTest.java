package com.panamamatrix.integration;

import com.panamamatrix.finance.*;

public class PricingIntegration {

    public static void runPricingDemo() {

        OptionParameters option =
                new OptionParameters(100, 100, 0.05, 0.20, 1.0);

        PricingCalculator calculator = new MonteCarlo();

        double monteCarloPrice =
                calculator.calculateCallPrice(option, 100000);

        double blackScholesPrice =
                BlackScholes.calculateCallPrice(option);

        System.out.println("PANAMAMATRIX PRICING INTEGRATION");
        System.out.println("--------------------------------");

        System.out.printf(
                "Monte Carlo Price: %.4f%n", monteCarloPrice);

        System.out.printf(
                "Black-Scholes Price: %.4f%n", blackScholesPrice);

        System.out.printf(
                "Price Difference: %.4f%n",
                Math.abs(monteCarloPrice - blackScholesPrice));
    }
}
