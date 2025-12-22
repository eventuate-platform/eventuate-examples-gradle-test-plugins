package com.example;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CalculatorComponentTest {
    @Test
    void testAddComponent() {
        Calculator calc = new Calculator();
        assertEquals(15, calc.add(10, 5));
        System.out.println("Component test executed");
    }
}
