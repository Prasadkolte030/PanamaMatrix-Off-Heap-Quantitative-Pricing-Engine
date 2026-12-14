package com.panamamatrix.memory;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MemoryTest {

    // Test 1: Check memory allocation
    @Test
    void testMemoryAllocation() {
        try (OffHeapMemoryManager memory =
                     new OffHeapMemoryManager(5)) {

            assertEquals(5, memory.getSize());
        }
    }

    // Test 2: Check writing and reading values
    @Test
    void testWriteAndReadFloat() {
        try (OffHeapMemoryManager memory =
                     new OffHeapMemoryManager(5)) {

            memory.writeFloat(0, 100.5f);
            memory.writeFloat(1, 200.5f);

            assertEquals(100.5f, memory.readFloat(0), 0.001f);
            assertEquals(200.5f, memory.readFloat(1), 0.001f);
        }
    }

    // Test 3: Check all memory values
    @Test
    void testMultipleValues() {
        try (OffHeapMemoryManager memory =
                     new OffHeapMemoryManager(3)) {

            memory.writeFloat(0, 10.5f);
            memory.writeFloat(1, 20.5f);
            memory.writeFloat(2, 30.5f);

            assertEquals(10.5f, memory.readFloat(0), 0.001f);
            assertEquals(20.5f, memory.readFloat(1), 0.001f);
            assertEquals(30.5f, memory.readFloat(2), 0.001f);
        }
    }

    //Test 4 :Check invalid memory size
     @Test
    void testInvalidMemorySize() {
        assertThrows(
            IllegalArgumentException.class,
            () -> new OffHeapMemoryManager(0)
        );
    }

