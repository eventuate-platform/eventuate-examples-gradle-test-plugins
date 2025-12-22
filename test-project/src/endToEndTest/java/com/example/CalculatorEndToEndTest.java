package com.example;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CalculatorEndToEndTest {
    @Test
    void testAddEndToEnd() {
        Calculator calc = new Calculator();
        assertEquals(100, calc.add(50, 50));
        System.out.println("End-to-end test executed");
    }
}
