
package com.panamamatrix.finance;

public class BlackScholes {

    public static double calculateCallPrice(
            OptionParameters option) {

        if (option == null) {
            throw new IllegalArgumentException(
                    "Option parameters cannot be null.");
        }

        double S = option.getStockPrice();
        double K = option.getStrikePrice();
        double r = option.getRiskFreeRate();
        double sigma = option.getVolatility();
        double T = option.getTimeToMaturity();

        if (T == 0) {
            return Math.max(S - K, 0.0);
        }

        if (sigma == 0) {
            double futureStockPrice = S * Math.exp(r * T);

            return Math.exp(-r * T)
                    * Math.max(futureStockPrice - K, 0.0);
        }

        double d1 = (
                Math.log(S / K)
                + (r + 0.5 * sigma * sigma) * T
                ) / (sigma * Math.sqrt(T));

        double d2 = d1 - sigma * Math.sqrt(T);

        double callPrice =
                S * normalCDF(d1)
                - K * Math.exp(-r * T) * normalCDF(d2);

        return callPrice;
    }

    private static double normalCDF(double x) {

        double t = 1.0 / (1.0 + 0.2316419 * Math.abs(x));

        double d = 0.3989423 *
                Math.exp(-x * x / 2.0);

        double probability = d * t *
                (0.3193815
                + t * (-0.3565638
                + t * (1.781478
                + t * (-1.821256
                + t * 1.330274))));

        if (x >= 0) {
            return 1.0 - probability;
        }

        return probability;
    }

    public static void main(String[] args) {

        OptionParameters option =
                new OptionParameters(100, 100, 0.05, 0.20, 1.0);

        double price = calculateCallPrice(option);

        System.out.printf(
                "Black-Scholes Call Option Price: %.4f%n", price);
    }
}

