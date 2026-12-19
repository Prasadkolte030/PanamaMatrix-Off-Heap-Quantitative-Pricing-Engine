package com.panamamatrix.ingestion;

public class MarketDataEvent {

    private String symbol;
    private double price;
    private int quantity;
    private long timestamp;

    public void set(
            String symbol,
            double price,
            int quantity,
            long timestamp) {

        this.symbol = symbol;
        this.price = price;
        this.quantity = quantity;
        this.timestamp = timestamp;
    }

    public String getSymbol() {
        return symbol;
    }

    public double getPrice() {
        return price;
    }

    public int getQuantity() {
        return quantity;
    }

    public long getTimestamp() {
        return timestamp;
    }
}