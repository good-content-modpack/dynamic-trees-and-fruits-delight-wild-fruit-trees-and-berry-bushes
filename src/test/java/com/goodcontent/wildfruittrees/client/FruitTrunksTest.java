package com.goodcontent.wildfruittrees.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FruitTrunksTest {
    @Test void aTeleportOutsideTheActiveScanDoesNotPublishItsStaleCenter() {
        assertTrue(FruitTrunks.insideScan(-10, -10, -10, -10));
        assertTrue(FruitTrunks.insideScan(-10, -10, -9, -9));
        assertFalse(FruitTrunks.insideScan(-10, -10, -11, -10));
        assertFalse(FruitTrunks.insideScan(-10, -10, 1024, -1024));
    }
}
