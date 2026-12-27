package com.panamamatrix.integration;
import com.panamamatrix.finance.OptionParameters;
import com.panamamatrix.finance.PricingCalculator;
import com.panamamatrix.finance.MonteCarlo;
import com.panamamatrix.finance.BlackScholes;

public class PricingIntegration {

    public static void runPricingDemo() {

        System.out.println("\n==================================");
        System.out.println("     FINANCIAL PRICING MODULE");
        System.out.println("==================================");

        // Create option parameters
        OptionParameters option =
                new OptionParameters(100, 100, 0.05, 0.20, 1.0);

        // Number of simulations
        int simulations = 100000;

        // Monte Carlo calculation
        PricingCalculator calculator = new MonteCarlo();

        double monteCarloPrice =
                calculator.calculateCallPrice(option, simulations);

        // Black-Scholes calculation
        double blackScholesPrice =
                BlackScholes.calculateCallPrice(option);

        // Calculate difference
        double difference =
                Math.abs(monteCarloPrice - blackScholesPrice);

        // Display results
        System.out.println("Stock Price       : 100.00");
        System.out.println("Strike Price      : 100.00");
        System.out.println("Risk-Free Rate    : 5%");
        System.out.println("Volatility        : 20%");
        System.out.println("Time to Maturity  : 1 Year");

        System.out.println("----------------------------------");

        System.out.printf("Monte Carlo Price : %.4f%n",
                monteCarloPrice);

        System.out.printf("Black-Scholes Price: %.4f%n",
                blackScholesPrice);

        System.out.printf("Price Difference  : %.4f%n",
                difference);

        System.out.println("----------------------------------");

        if (difference < 0.20) {
            System.out.println("Pricing Validation: PASSED");
        } else {
            System.out.println("Pricing Validation: REVIEW REQUIRED");
        }

        System.out.println("==================================");
    }
}

