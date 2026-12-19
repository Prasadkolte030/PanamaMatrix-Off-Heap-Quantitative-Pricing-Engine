# Mock Stock Market Data Generation

## 1. Introduction

Market data contains information about financial instruments such as stock symbols, prices, trading quantities and timestamps.

In PanamaMatrix, a mock market data generator is developed to simulate stock market updates for testing the ingestion pipeline.

## 2. Supported Stock Symbols

The generator currently supports five stock symbols:

- AAPL
- GOOG
- MSFT
- TSLA
- AMZN

Each symbol has an initial base price.

## 3. Market Data Record

The `MarketDataRecord` class represents a single market data update.

It contains four fields:

| Field | Description |
|---|---|
| symbol | Stock symbol |
| price | Current stock price |
| quantity | Trading quantity |
| timestamp | Time when the record is generated |

## 4. Data Generation Process

The `MarketDataGenerator` class generates simulated stock market records.

The process is:

1. Randomly select one stock symbol.
2. Generate a random price change between -1% and +1%.
3. Update the selected stock's price.
4. Generate a random quantity between 1 and 1000.
5. Record the current system timestamp.
6. Create and return a `MarketDataRecord` object.

## 5. Price Simulation

The generator uses the following formula:

New Price = Current Price × (1 + Price Change)

The price change is calculated randomly within the range of -1% to +1%.

This creates simulated price movements for the selected stocks.

## 6. Integration with LMAX Disruptor

The generated market data is passed to the LMAX Disruptor pipeline.

- `MarketDataGenerator` produces the data.
- `MarketDataRecord` stores the generated information.
- `DisruptorDemo` transfers the information into a Ring Buffer event.
- `MarketDataHandler` consumes and displays the event.

## 7. Running the Generator

Build the project:

```powershell id="7n7o9m"
mvn clean compile
```

Run the generator:

```powershell id="pj4d8q"
java -cp target/classes com.panamamatrix.ingestion.MarketDataGenerator
```

## 8. Sample Output

```text id="h9kw3m"
PANAMAMATRIX MARKET DATA
-----------------------
MarketDataRecord{symbol='AAPL', price=251.24, quantity=463, timestamp=...}
MarketDataRecord{symbol='TSLA', price=347.37, quantity=171, timestamp=...}
```

The values are randomly generated, so the output will change each time.

## 9. Limitations

- The data is simulated and does not come from a real stock exchange.
- Only five stock symbols are currently supported.
- Price movements are randomly generated.
- The generator is intended for development and demonstration purposes.

## 10. Conclusion

The mock market data generator provides sample stock updates for the PanamaMatrix ingestion pipeline. It helps demonstrate event generation and processing without requiring a live market data feed.