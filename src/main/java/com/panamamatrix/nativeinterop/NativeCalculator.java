
package com.panamamatrix.nativeinterop;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;

public class NativeCalculator {

    private static final Path LIBRARY_PATH = Path.of(
        "src/main/resources/native/panamamatrix.dll"
    ).toAbsolutePath();

    public static void main(String[] args) throws Throwable {

        Linker linker = Linker.nativeLinker();

        try (Arena arena = Arena.ofConfined()) {

            SymbolLookup lookup =
                SymbolLookup.libraryLookup(LIBRARY_PATH, arena);

            // Addition
            MethodHandle addHandle = linker.downcallHandle(
                lookup.findOrThrow("add_numbers"),
                FunctionDescriptor.of(
                    ValueLayout.JAVA_INT,
                    ValueLayout.JAVA_INT,
                    ValueLayout.JAVA_INT
                )
            );

            // Multiplication
            MethodHandle multiplyHandle = linker.downcallHandle(
                lookup.findOrThrow("multiply_numbers"),
                FunctionDescriptor.of(
                    ValueLayout.JAVA_INT,
                    ValueLayout.JAVA_INT,
                    ValueLayout.JAVA_INT
                )
            );

            // Call option payoff
            MethodHandle callHandle = linker.downcallHandle(
                lookup.findOrThrow("call_option_payoff"),
                FunctionDescriptor.of(
                    ValueLayout.JAVA_DOUBLE,
                    ValueLayout.JAVA_DOUBLE,
                    ValueLayout.JAVA_DOUBLE
                )
            );

            // Put option payoff
            MethodHandle putHandle = linker.downcallHandle(
                lookup.findOrThrow("put_option_payoff"),
                FunctionDescriptor.of(
                    ValueLayout.JAVA_DOUBLE,
                    ValueLayout.JAVA_DOUBLE,
                    ValueLayout.JAVA_DOUBLE
                )
            );

            int addition = (int) addHandle.invokeExact(10, 20);
            int multiplication =
                (int) multiplyHandle.invokeExact(10, 20);

            double spot = 80.0;
            double strike = 100.0;

            double callPayoff =
                (double) callHandle.invokeExact(spot, strike);

            double putPayoff =
                (double) putHandle.invokeExact(spot, strike);

            System.out.println("PANAMAMATRIX NATIVE CALCULATOR");
            System.out.println("--------------------------------");
            System.out.println("Addition: " + addition);
            System.out.println("Multiplication: " + multiplication);
            System.out.println("Call Option Payoff: " + callPayoff);
            System.out.println("Put Option Payoff: " + putPayoff);
        }
    }
}
