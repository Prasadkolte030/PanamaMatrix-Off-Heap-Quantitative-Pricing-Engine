
package com.panamamatrix.ingestion;

import java.util.Random;

public class MarketDataGenerator {

    private static final String[] SYMBOLS = {
        "AAPL", "GOOG", "MSFT", "TSLA", "AMZN"
    };

    private static final Random random = new Random();

    private static final double[] prices = {
        250.0, 180.0, 420.0, 350.0, 190.0
    };

    public static MarketDataRecord generateMarketData() {

        int index = random.nextInt(SYMBOLS.length);

        // Generate a random percentage change between -1% and +1%
        double change = (random.nextDouble() - 0.5) * 0.02;

        prices[index] = prices[index] * (1 + change);

        int quantity = random.nextInt(1000) + 1;

        long timestamp = System.currentTimeMillis();

        return new MarketDataRecord(
            SYMBOLS[index],
            prices[index],
            quantity,
            timestamp
        );
    }

    public static void main(String[] args) {

        System.out.println("PANAMAMATRIX MARKET DATA");
        System.out.println("-----------------------");

        for (int i = 0; i < 10; i++) {

            MarketDataRecord record = generateMarketData();

            System.out.println(record);
        }
    }
}
