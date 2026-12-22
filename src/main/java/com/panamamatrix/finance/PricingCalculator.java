package com.panamamatrix.finance;

public interface PricingCalculator {

    double calculateCallPrice(
            OptionParameters option,
            int simulations
    );

}
