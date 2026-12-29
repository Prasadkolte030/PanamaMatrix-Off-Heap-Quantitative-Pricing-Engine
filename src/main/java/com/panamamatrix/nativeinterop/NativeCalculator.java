
package com.panamamatrix.nativeinterop;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;

public class NativeCalculator implements AutoCloseable {

    private static final Path LIBRARY_PATH = Path.of(
        "src/main/resources/native/panamamatrix.dll"
    ).toAbsolutePath();

    private final Arena arena;
    private final MethodHandle addHandle;
    private final MethodHandle multiplyHandle;
    private final MethodHandle callHandle;
    private final MethodHandle putHandle;

    public NativeCalculator() {

        arena = Arena.ofConfined();

        Linker linker = Linker.nativeLinker();

        SymbolLookup lookup =
            SymbolLookup.libraryLookup(LIBRARY_PATH, arena);

        addHandle = linker.downcallHandle(
            lookup.findOrThrow("add_numbers"),
            FunctionDescriptor.of(
                ValueLayout.JAVA_INT,
                ValueLayout.JAVA_INT,
                ValueLayout.JAVA_INT
            )
        );

        multiplyHandle = linker.downcallHandle(
            lookup.findOrThrow("multiply_numbers"),
            FunctionDescriptor.of(
                ValueLayout.JAVA_INT,
                ValueLayout.JAVA_INT,
                ValueLayout.JAVA_INT
            )
        );

        callHandle = linker.downcallHandle(
            lookup.findOrThrow("call_option_payoff"),
            FunctionDescriptor.of(
                ValueLayout.JAVA_DOUBLE,
                ValueLayout.JAVA_DOUBLE,
                ValueLayout.JAVA_DOUBLE
            )
        );

        putHandle = linker.downcallHandle(
            lookup.findOrThrow("put_option_payoff"),
            FunctionDescriptor.of(
                ValueLayout.JAVA_DOUBLE,
                ValueLayout.JAVA_DOUBLE,
                ValueLayout.JAVA_DOUBLE
            )
        );
    }

    public int add(int a, int b) throws Throwable {
        return (int) addHandle.invokeExact(a, b);
    }

    public int multiply(int a, int b) throws Throwable {
        return (int) multiplyHandle.invokeExact(a, b);
    }

    public double callPayoff(double spot, double strike)
            throws Throwable {
        return (double) callHandle.invokeExact(spot, strike);
    }

    public double putPayoff(double spot, double strike)
            throws Throwable {
        return (double) putHandle.invokeExact(spot, strike);
    }

    @Override
    public void close() {
        arena.close();
    }

    public static void main(String[] args) throws Throwable {

        try (NativeCalculator calculator = new NativeCalculator()) {

            System.out.println("PANAMAMATRIX NATIVE CALCULATOR");
            System.out.println("--------------------------------");

            System.out.println("Addition: "
                + calculator.add(10, 20));

            System.out.println("Multiplication: "
                + calculator.multiply(10, 20));

            System.out.println("Call Payoff: "
                + calculator.callPayoff(120.0, 100.0));

            System.out.println("Put Payoff: "
                + calculator.putPayoff(80.0, 100.0));
        }
    }
}
