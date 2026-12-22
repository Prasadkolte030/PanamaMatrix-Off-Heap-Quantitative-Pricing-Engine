package com.panamamatrix;

import com.panamamatrix.memory.MemoryDemo;
import com.panamamatrix.finance.MonteCarlo;

public class Main {

    public static void main(String[] args) {

        System.out.println("========================================");
        System.out.println("       PANAMAMATRIX PRICING ENGINE");
        System.out.println("========================================");

        System.out.println("\nStarting PanamaMatrix...\n");

        try {
            System.out.println("1. OFF-HEAP MEMORY MANAGEMENT");
            System.out.println("----------------------------------------");

            MemoryDemo.main(new String[]{});

            System.out.println("\n2. MONTE CARLO OPTION PRICING");
            System.out.println("----------------------------------------");

            MonteCarlo.main(new String[]{});

            System.out.println("\n========================================");
            System.out.println("     PANAMAMATRIX EXECUTION COMPLETED");
            System.out.println("========================================");

        } catch (Exception e) {
            System.err.println("Error while running PanamaMatrix:");
            e.printStackTrace();
        }
    }
}

