package com.example;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CalculatorIntegrationTest {
    @Test
    void testAddIntegration() {
        Calculator calc = new Calculator();
        assertEquals(10, calc.add(7, 3));
        System.out.println("Integration test executed");
    }
}
