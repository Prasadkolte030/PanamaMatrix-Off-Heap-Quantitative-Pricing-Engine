package com.panamamatrix.ingestion;

import com.lmax.disruptor.RingBuffer;
import com.lmax.disruptor.dsl.Disruptor;
import com.lmax.disruptor.dsl.ProducerType;
import com.lmax.disruptor.BlockingWaitStrategy;

import java.util.concurrent.Executors;

public class DisruptorDemo {

    public static void main(String[] args) {

        int bufferSize = 1024;

        Disruptor<MarketDataEvent> disruptor =
            new Disruptor<>(
                new MarketDataEventFactory(),
                bufferSize,
                Executors.defaultThreadFactory(),
                ProducerType.SINGLE,
                new BlockingWaitStrategy()
            );

        disruptor.handleEventsWith(new MarketDataHandler());

        RingBuffer<MarketDataEvent> ringBuffer = disruptor.start();

        System.out.println("PANAMAMATRIX DISRUPTOR DEMO");
        System.out.println("--------------------------");

        try {
            for (int i = 0; i < 10; i++) {

                MarketDataRecord record =
                    MarketDataGenerator.generateMarketData();

                long sequence = ringBuffer.next();

                try {
                    MarketDataEvent event = ringBuffer.get(sequence);

                    event.set(
                        record.getSymbol(),
                        record.getPrice(),
                        record.getQuantity(),
                        record.getTimestamp()
                    );

                } finally {
                    ringBuffer.publish(sequence);
                }

                Thread.sleep(100);
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();

        } finally {
            disruptor.shutdown();
        }
    }
}