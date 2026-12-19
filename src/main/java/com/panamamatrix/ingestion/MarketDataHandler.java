package com.panamamatrix.ingestion;

import com.lmax.disruptor.EventHandler;

public class MarketDataHandler implements EventHandler<MarketDataEvent> {

    @Override
    public void onEvent(
            MarketDataEvent event,
            long sequence,
            boolean endOfBatch) {

        System.out.printf(
            "Received: %-5s | Price: %.2f | Quantity: %d | Sequence: %d%n",
            event.getSymbol(),
            event.getPrice(),
            event.getQuantity(),
            sequence
        );
    }
}
