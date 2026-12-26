package com.thelasttrain.mechanical.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/** The machine of the train without the game: one test for each case of {@link SimTest}. */
class TrainSimTest {
    @TestFactory
    Stream<DynamicTest> machine() {
        return SimTest.CASES.keySet().stream().map(title -> DynamicTest.dynamicTest(title, () -> assertEquals(List.of(), SimTest.run(title))));
    }
}
