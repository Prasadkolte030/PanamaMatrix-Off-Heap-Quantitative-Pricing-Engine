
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

        Path libraryPath = Path.of(
            "src/main/resources/native/native_math.dll"
        ).toAbsolutePath();

        Linker linker = Linker.nativeLinker();

        try (Arena arena = Arena.ofConfined()) {

            SymbolLookup lookup =
                SymbolLookup.libraryLookup(libraryPath, arena);

            MethodHandle addHandle = linker.downcallHandle(
                lookup.findOrThrow("add_numbers"),
                FunctionDescriptor.of(
                    ValueLayout.JAVA_INT,
                    ValueLayout.JAVA_INT,
                    ValueLayout.JAVA_INT
                )
            );

            MethodHandle multiplyHandle = linker.downcallHandle(
                lookup.findOrThrow("multiply_numbers"),
                FunctionDescriptor.of(
                    ValueLayout.JAVA_INT,
                    ValueLayout.JAVA_INT,
                    ValueLayout.JAVA_INT
                )
            );

            int addition = (int) addHandle.invokeExact(10, 20);
            int multiplication =
                (int) multiplyHandle.invokeExact(10, 20);

            System.out.println("PANAMAMATRIX NATIVE DEMO");
            System.out.println("-----------------------");
            System.out.println("Addition Result: " + addition);
            System.out.println("Multiplication Result: " + multiplication);
        }
    }
}
