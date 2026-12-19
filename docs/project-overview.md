# PanamaMatrix – Off-Heap Quantitative Pricing Engine

## 1. Project Overview

PanamaMatrix is a Java-based quantitative pricing engine project. Its development explores native integration, efficient event processing and market data ingestion.

The initial implementation focuses on Java Foreign Function & Memory API (FFM), LMAX Disruptor and simulated stock market data.

## 2. Technology Stack

- **Java 24:** Main programming language.
- **Foreign Function & Memory API:** Java-to-native integration.
- **C:** Native function implementation.
- **GCC:** Compiles the C source into a Windows DLL.
- **LMAX Disruptor 4.0.0:** Event processing and Ring Buffer.
- **Maven:** Project build and dependency management.

## 3. Implemented Modules

### 3.1 Native Integration

The FFM API is used to call native C functions from Java without JNI wrappers.

The native C implementation provides:
- Addition of two integers.
- Multiplication of two integers.

Java uses `Linker`, `SymbolLookup`, `Arena` and `FunctionDescriptor` to access these functions.

### 3.2 Market Data Generation

A mock market data generator produces simulated updates for five stock symbols:

- AAPL
- GOOG
- MSFT
- TSLA
- AMZN

Each record contains a stock symbol, price, quantity and timestamp.

### 3.3 LMAX Disruptor Integration

The Disruptor is used to transfer generated market data between producer and consumer threads.

The implementation includes:
- `MarketDataEvent`
- `MarketDataEventFactory`
- `MarketDataHandler`
- `DisruptorDemo`

The Ring Buffer is configured with 1024 slots and uses a single producer with `BlockingWaitStrategy`.

## 4. Data Processing Flow

The current market data pipeline follows this process:

1. Generate simulated stock market data.
2. Store the data in a `MarketDataRecord`.
3. Copy the record values into a `MarketDataEvent`.
4. Publish the event to the Disruptor Ring Buffer.
5. Process the event using `MarketDataHandler`.

## 5. Project Structure

```text
PanamaMatrix/
├── docs/
│   ├── project-overview.md
│   ├── FFM-API.md
│   ├── LMAX-DISRUPTOR.md
│   └── MARKET-DATA.md
├── src/
│   └── main/
│       ├── java/
│       │   └── com/panamamatrix/
│       │       ├── ingestion/
│       │       │   ├── MarketDataRecord.java
│       │       │   ├── MarketDataGenerator.java
│       │       │   ├── MarketDataEvent.java
│       │       │   ├── MarketDataEventFactory.java
│       │       │   ├── MarketDataHandler.java
│       │       │   └── DisruptorDemo.java
│       │       └── nativeinterop/
│       │           └── NativeInteropDemo.java
│       └── resources/
│           └── native/
│               └── native_math.c
├── .gitignore
└── pom.xml
```

## 6. Build and Execution

Compile the project:

```powershell
mvn clean compile
```

Run the native integration demo:

```powershell
java --enable-native-access=ALL-UNNAMED -cp target/classes com.panamamatrix.nativeinterop.NativeInteropDemo
```

Run the market data generator:

```powershell
java -cp target/classes com.panamamatrix.ingestion.MarketDataGenerator
```

Run the Disruptor demo after building the dependency classpath:

```powershell
mvn dependency:build-classpath "-Dmdep.outputFile=classpath.txt"
$classpath = "target\classes;" + (Get-Content classpath.txt -Raw).Trim()
java -cp $classpath com.panamamatrix.ingestion.DisruptorDemo
```

## 7. Current Implementation Scope

The current implementation demonstrates native function calls and asynchronous market data event processing.

The Disruptor uses preallocated Java event objects. A complete off-heap market data pipeline using native memory has not yet been implemented.

The market data is simulated and is not obtained from a live stock exchange.

## 8. Conclusion

The initial implementation establishes the foundation for PanamaMatrix through native Java-C integration, mock market data generation and LMAX Disruptor-based event processing. These components can be extended in subsequent development stages.
