package com.panamamatrix.memory;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MemoryTest {

    // Test 1: Verify memory allocation
    @Test
    void testMemoryAllocation() {
        try (OffHeapMemoryManager memory =
                     new OffHeapMemoryManager(5)) {

            assertEquals(5, memory.getSize());
        }
    }

    // Test 2: Verify writing and reading float values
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

    // Test 3: Verify multiple memory locations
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

    // Test 4: Verify zero-sized memory is rejected
    @Test
    void testInvalidMemorySize() {
        assertThrows(
            IllegalArgumentException.class,
            () -> new OffHeapMemoryManager(0)
        );
    }

    // Test 5: Verify negative memory size is rejected
    @Test
    void testNegativeMemorySize() {
        assertThrows(
            IllegalArgumentException.class,
            () -> new OffHeapMemoryManager(-5)
        );
    }

    // Test 6: Verify invalid write index
    @Test
    void testInvalidWriteIndex() {
        try (OffHeapMemoryManager memory =
                     new OffHeapMemoryManager(3)) {

            assertThrows(
                IndexOutOfBoundsException.class,
                () -> memory.writeFloat(5, 100.0f)
            );
        }
    }

    // Test 7: Verify invalid read index
    @Test
    void testInvalidReadIndex() {
        try (OffHeapMemoryManager memory =
                     new OffHeapMemoryManager(3)) {

            assertThrows(
                IndexOutOfBoundsException.class,
                () -> memory.readFloat(5)
            );
        }
    }

    // Test 8: Verify negative index
    @Test
    void testNegativeIndex() {
        try (OffHeapMemoryManager memory =
                     new OffHeapMemoryManager(3)) {

            assertThrows(
                IndexOutOfBoundsException.class,
                () -> memory.readFloat(-1)
            );
        }
    }
}
