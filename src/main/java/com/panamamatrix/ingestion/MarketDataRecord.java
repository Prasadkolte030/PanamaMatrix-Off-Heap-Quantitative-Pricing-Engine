
package com.panamamatrix.ingestion;

public class MarketDataRecord {

    private final String symbol;
    private final double price;
    private final int quantity;
    private final long timestamp;

    public MarketDataRecord(String symbol, double price,
                            int quantity, long timestamp) {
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

    @Override
    public String toString() {
        return "MarketDataRecord{" +
                "symbol='" + symbol + '\'' +
                ", price=" + price +
                ", quantity=" + quantity +
                ", timestamp=" + timestamp +
                '}';
    }
}
