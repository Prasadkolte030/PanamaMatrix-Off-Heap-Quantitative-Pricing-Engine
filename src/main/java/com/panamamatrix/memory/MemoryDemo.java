
package com.panamamatrix.memory;

public class MemoryDemo {

    public static void main(String[] args) {

        System.out.println("==================================");
        System.out.println("   PANAMAMATRIX MEMORY DEMO");
        System.out.println("==================================");

        // Allocate space for 5 float values
        try (OffHeapMemoryManager memory =
                     new OffHeapMemoryManager(5)) {

            // Store values in off-heap memory
            System.out.println("\nWriting Values:");

            memory.writeFloat(0, 100.5f);
            memory.writeFloat(1, 200.5f);
            memory.writeFloat(2, 300.5f);
            memory.writeFloat(3, 400.5f);
            memory.writeFloat(4, 500.5f);

            System.out.println("Values written successfully!");

            // Read and display stored values
            memory.displayMemory();

            // Read a particular value
            System.out.println("\nReading Individual Value:");
            System.out.println(
                "Value at Index 2: " + memory.readFloat(2)
            );

        } catch (Exception e) {

            System.err.println(
                "Error in Off-Heap Memory Management:"
            );

            e.printStackTrace();
        }

        System.out.println("\n==================================");
        System.out.println("       DEMO COMPLETED");
        System.out.println("==================================");
    }
}
