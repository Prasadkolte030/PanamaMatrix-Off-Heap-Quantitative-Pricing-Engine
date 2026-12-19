# LMAX Disruptor and Ring Buffer Architecture

## 1. Introduction

LMAX Disruptor is a high-performance inter-thread messaging library for Java. It is designed to transfer events between producer and consumer threads with low latency.

In PanamaMatrix, the Disruptor is used to pass generated market data events to a consumer.

## 2. Ring Buffer

A Ring Buffer is a fixed-size circular data structure.

- It stores events in preallocated slots.
- Each event is identified by a sequence number.
- After reaching the end, the buffer reuses available slots.
- It helps reduce object allocation and garbage collection overhead.

The project uses a Ring Buffer with a capacity of 1024 events.

## 3. Main Components

### MarketDataEvent

Stores market information such as:

- Stock symbol
- Price
- Quantity
- Timestamp

### MarketDataEventFactory

Creates the event objects used to initialize the Ring Buffer slots.

### MarketDataHandler

Consumes events from the Ring Buffer and prints the received market data.

### Disruptor

Manages the Ring Buffer and connects the producer with the event handler.

## 4. Working Process

1. The Disruptor initializes a Ring Buffer with 1024 slots.
2. The event factory creates the event objects.
3. The producer generates mock market data.
4. The producer requests the next available sequence number.
5. The event is populated with market data.
6. The producer publishes the event.
7. The consumer receives and processes the event.
8. The sequence number identifies the event's position in the buffer.

## 5. Producer and Consumer

### Producer

The producer generates market data using `MarketDataGenerator` and publishes it to the Ring Buffer.

### Consumer

The `MarketDataHandler` receives published events asynchronously and processes their information.

The current implementation uses a single producer.

## 6. Wait Strategy

The project uses `BlockingWaitStrategy`.

This strategy allows the consumer to wait efficiently when no events are available, rather than continuously checking the Ring Buffer.

## 7. Execution

Build the project:

```powershell
mvn clean compile
```

Build the dependency classpath:

```powershell
mvn dependency:build-classpath "-Dmdep.outputFile=classpath.txt"
```

Run the Disruptor demonstration:

```powershell
$classpath = "target\classes;" + (Get-Content classpath.txt -Raw).Trim()
java -cp $classpath com.panamamatrix.ingestion.DisruptorDemo
```

## 8. Conclusion

The LMAX Disruptor provides an efficient mechanism for transferring market data events between producer and consumer threads.

The current implementation uses preallocated Java event objects in the Ring Buffer. These objects are not off-heap memory; native off-heap integration is a separate part of the project's development.