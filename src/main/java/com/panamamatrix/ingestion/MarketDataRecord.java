package com.panamamatrix.nativeinterop;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;

import java.lang.invoke.MethodHandle;
import java.nio.file.Path;

public class NativeInteropDemo {

    public static void main(String[] args) throws Throwable {

        // Read native library path from command-line argument
        if (args.length == 0) {
            System.out.println(
                "Please provide the native library path."
            );
            return;
        }

        Path libraryPath = Path.of(args[0])
                               .toAbsolutePath();

        // Create native linker
        Linker linker = Linker.nativeLinker();

        // Manage native library lifetime
        try (Arena arena = Arena.ofConfined()) {

            // Load native library
            SymbolLookup lookup =
                    SymbolLookup.libraryLookup(libraryPath, arena);

            // Find C function
            var symbol = lookup.find("add_numbers")
                    .orElseThrow(
                        () -> new IllegalStateException(
                            "Native function not found."
                        )
                    );

            // Define C function signature:
            // int add_numbers(int, int)
            MethodHandle addHandle = linker.downcallHandle(
                symbol,
                FunctionDescriptor.of(
                    ValueLayout.JAVA_INT,
                    ValueLayout.JAVA_INT,
                    ValueLayout.JAVA_INT
                )
            );

            // Call native C function
            int result = (int) addHandle.invokeExact(10, 20);

            System.out.println("PANAMAMATRIX NATIVE DEMO");
            System.out.println("-----------------------");
            System.out.println("First Number: 10");
            System.out.println("Second Number: 20");
            System.out.println("C Function Result: " + result);
        }
    }
}
