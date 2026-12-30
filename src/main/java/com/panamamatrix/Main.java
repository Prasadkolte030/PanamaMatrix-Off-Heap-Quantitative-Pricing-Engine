
package com.panamamatrix;

import com.panamamatrix.integration.EngineIntegration;

/**
 * Main entry point for the PanamaMatrix Off-Heap
 * Quantitative Pricing Engine.
 *
 * @author Prasad Kolte
 */
public class Main {

    public static void main(String[] args) {

        System.out.println("==============================================");
        System.out.println("       PANAMAMATRIX PRICING ENGINE");
        System.out.println("==============================================");
        System.out.println("Project: Off-Heap Quantitative Pricing Engine");
        System.out.println("Technology: Java 22 Project Panama");
        System.out.println("----------------------------------------------");

        try {
            // Create the engine integration object
            EngineIntegration engine = new EngineIntegration();

            // Start the pricing engine
            engine.execute();

            System.out.println("----------------------------------------------");
            System.out.println("PanamaMatrix execution completed.");

        } catch (Exception e) {

            System.err.println("PanamaMatrix execution failed.");
            System.err.println("Error: " + e.getMessage());

            e.printStackTrace();

        } finally {

            System.out.println("==============================================");
            System.out.println("          ENGINE SHUTDOWN");
            System.out.println("==============================================");
        }
    }
}
