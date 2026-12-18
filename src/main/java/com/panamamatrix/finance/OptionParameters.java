package com.panamamatrix.finance;

public class OptionParameters {

    private final double stockPrice;
    private final double strikePrice;
    private final double riskFreeRate;
    private final double volatility;
    private final double timeToMaturity;

    public OptionParameters(
            double stockPrice,
            double strikePrice,
            double riskFreeRate,
            double volatility,
            double timeToMaturity) {

        if (stockPrice <= 0 || strikePrice <= 0 ||
                volatility < 0 || timeToMaturity <= 0) {
            throw new IllegalArgumentException(
                    "Invalid option parameters.");
        }

        this.stockPrice = stockPrice;
        this.strikePrice = strikePrice;
        this.riskFreeRate = riskFreeRate;
        this.volatility = volatility;
        this.timeToMaturity = timeToMaturity;
    }

    public double getStockPrice() {
        return stockPrice;
    }

    public double getStrikePrice() {
        return strikePrice;
    }

    public double getRiskFreeRate() {
        return riskFreeRate;
    }

    public double getVolatility() {
        return volatility;
    }

    public double getTimeToMaturity() {
        return timeToMaturity;
    }
}

