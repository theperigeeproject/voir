package dev.remotedesktop.viewer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class WeightedAverageTest {

    @Test
    void emptyAverageIsZero() {
        WeightedAverage avg = new WeightedAverage(5);
        assertEquals(0.0, avg.value());
    }

    @Test
    void singleSampleIsThatSample() {
        WeightedAverage avg = new WeightedAverage(5);
        avg.add(42.0);
        assertEquals(42.0, avg.value());
    }

    @Test
    void weightsRecentSamplesMoreHeavily() {
        WeightedAverage avg = new WeightedAverage(5);
        avg.add(10.0);
        avg.add(10.0);
        avg.add(10.0);
        avg.add(10.0);
        avg.add(30.0);
        // weights 1,2,3,4,5 -> (10*1+10*2+10*3+10*4+30*5)/15 = 250/15
        assertEquals(250.0 / 15.0, avg.value(), 1e-9);
    }

    @Test
    void evictsOldestWhenFull() {
        WeightedAverage avg = new WeightedAverage(3);
        avg.add(100.0);
        avg.add(100.0);
        avg.add(100.0);
        avg.add(0.0); // evicts the first 100
        // weights 1,2,3 -> (100*1 + 100*2 + 0*3)/6 = 300/6 = 50
        assertEquals(50.0, avg.value(), 1e-9);
    }

    @Test
    void resetClearsSamples() {
        WeightedAverage avg = new WeightedAverage(3);
        avg.add(5.0);
        avg.add(6.0);
        avg.reset();
        assertEquals(0.0, avg.value());
        avg.add(7.0);
        assertEquals(7.0, avg.value());
    }
}
