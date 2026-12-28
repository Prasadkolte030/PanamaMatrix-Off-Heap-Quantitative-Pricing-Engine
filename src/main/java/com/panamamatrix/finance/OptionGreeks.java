
package com.panamamatrix.finance;

public class OptionGreeks {

    private static final double EPSILON = 0.01;

    // Calculate Delta
    public static double calculateDelta(OptionParameters option) {

        if (option == null) {
            throw new IllegalArgumentException(
                    "Option parameters cannot be null.");
        }

        double stockPrice = option.getStockPrice();

        if (stockPrice <= EPSILON) {
            throw new IllegalArgumentException(
                    "Stock price must be greater than EPSILON.");
        }

        OptionParameters up = new OptionParameters(
                stockPrice + EPSILON,
                option.getStrikePrice(),
                option.getRiskFreeRate(),
                option.getVolatility(),
                option.getTimeToMaturity()
        );

        OptionParameters down = new OptionParameters(
                stockPrice - EPSILON,
                option.getStrikePrice(),
                option.getRiskFreeRate(),
                option.getVolatility(),
                option.getTimeToMaturity()
        );

        double priceUp =
                BlackScholes.calculateCallPrice(up);

        double priceDown =
                BlackScholes.calculateCallPrice(down);

        return (priceUp - priceDown) / (2 * EPSILON);
    }

    // Calculate Gamma
    public static double calculateGamma(OptionParameters option) {

        if (option == null) {
            throw new IllegalArgumentException(
                    "Option parameters cannot be null.");
        }

        double stockPrice = option.getStockPrice();

        if (stockPrice <= EPSILON) {
            throw new IllegalArgumentException(
                    "Stock price must be greater than EPSILON.");
        }

        OptionParameters up = new OptionParameters(
                stockPrice + EPSILON,
                option.getStrikePrice(),
                option.getRiskFreeRate(),
                option.getVolatility(),
                option.getTimeToMaturity()
        );

        OptionParameters down = new OptionParameters(
                stockPrice - EPSILON,
                option.getStrikePrice(),
                option.getRiskFreeRate(),
                option.getVolatility(),
                option.getTimeToMaturity()
        );

        double priceUp =
                BlackScholes.calculateCallPrice(up);

        double priceDown =
                BlackScholes.calculateCallPrice(down);

        double currentPrice =
                BlackScholes.calculateCallPrice(option);

        return (priceUp - 2 * currentPrice + priceDown)
                / (EPSILON * EPSILON);
    }
}
