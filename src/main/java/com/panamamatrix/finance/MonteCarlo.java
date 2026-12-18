package com.panamamatrix.finance;
import java.util.Random;

public class MonteCarlo {

    public static double calculateCallPrice(
            OptionParameters option,
            int simulations) {

        if (simulations <= 0) {
            throw new IllegalArgumentException(
                    "Simulations must be greater than zero.");
        }

        double stockPrice = option.getStockPrice();
        double strikePrice = option.getStrikePrice();
        double rate = option.getRiskFreeRate();
        double volatility = option.getVolatility();
        double time = option.getTimeToMaturity();

        Random random = new Random(42);

        double totalPayoff = 0.0;

        double drift =
                (rate - 0.5 * volatility * volatility) * time;

        double diffusion =
                volatility * Math.sqrt(time);

        for (int i = 0; i < simulations; i++) {

            double z = random.nextGaussian();

            double finalStockPrice = stockPrice *
                    Math.exp(drift + diffusion * z);

            double payoff = Math.max(
                    finalStockPrice - strikePrice, 0.0);

            totalPayoff += payoff;
        }

        double averagePayoff = totalPayoff / simulations;

        return Math.exp(-rate * time) * averagePayoff;
    }

    public static void main(String[] args) {
        OptionParameters option = new OptionParameters(
              

