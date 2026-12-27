package com.panamamatrix.memory;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;

public class OffHeapMemoryManager implements AutoCloseable 
{

    private final Arena arena;
    private final MemorySegment memory;
    private final long size;

    // Constructor: Allocate off-heap memory
    public OffHeapMemoryManager(long numberOfFloats) 
    {

        if (numberOfFloats <= 0) 
        {
            throw new IllegalArgumentException(
                "Memory size must be greate than zero"
            );
        }

        this.size = numberOfFloats;

        // Create a confined Arena
        this.arena = Arena.ofConfined();

        // Allocate memory outside the Java heap
        this.memory = arena.allocate(
            ValueLayout.JAVA_FLOAT,
            numberOfFloats
        );

        System.out.println("Off-Heap Memory Allocated Successfully!");
        System.out.println("Allocated Float Elements: " + numberOfFloats);
        System.out.println("Allocated Memory: "
                + (numberOfFloats * Float.BYTES) + " bytes");
    }

    // Write a float value into off-heap memory
    public void writeFloat(long index, float value) 
    {

        checkIndex(index);

        memory.setAtIndex(
            ValueLayout.JAVA_FLOAT,
            index,
            value
        );
    }

    // Read a float value from off-heap memory
    public float readFloat(long index)
    {

        checkIndex(index);

        return memory.getAtIndex(
            ValueLayout.JAVA_FLOAT,
            index
        );
    }

    // Display all stored values
    public void displayMemory() 
    {

        System.out.println("\nStored Off-Heap Values:");

        for (long i = 0; i < size; i++) 
        {
            System.out.println(
                "Index " + i + " : " + readFloat(i)
            );
        }
    }

    // Return the number of allocated elements
    public long getSize() 
    {
        return size;
    }

    // Validate memory index
    private void checkIndex(long index) 
    {

        if (index < 0 || index >= size) 
        {
            throw new IndexOutOfBoundsException(
                "Invalid memory index: " + index
            );
        }
    }

    // Release allocated off-heap memory
    @Override
    public void close() 
    {
        arena.close();
        System.out.println("\nOff-Heap Memory Released Sucessfully!");
    }
}
