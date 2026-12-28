package com.goodcontent.wildfruittrees.gametest;

import java.util.ArrayList;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NativeCalibrationMarkersTest {
    @Test void aSecondAttemptInTheSameJvmStartsAnIndependentBoundedInventory() {
        var emitted = new ArrayList<String>();
        String marker = "OPTIONAL_NATIVE_REDWOOD_BINDING synthetic";
        var first = new NativeCalibrationMarkers(emitted::add);
        for (int index = 0; index < 79; index++) first.emit(marker);
        assertThrows(IllegalStateException.class, () -> first.emit(marker));
        assertEquals(79, emitted.size());
        var second = new NativeCalibrationMarkers(emitted::add);
        assertThrows(IllegalArgumentException.class, () -> second.emit(marker + "\nextra"));
        second.emit(marker);
        assertEquals(80, emitted.size());
    }
}
