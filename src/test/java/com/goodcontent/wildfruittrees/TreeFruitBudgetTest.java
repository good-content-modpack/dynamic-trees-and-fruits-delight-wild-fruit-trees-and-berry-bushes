package com.goodcontent.wildfruittrees;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class TreeFruitBudgetTest {
    @Test void repeatedUnfundedProbesDoNotRewriteTheSameRootBudget() {
        var data = new CompoundTag();
        assertTrue(TreeFruitBudget.updateAvailableCredit(data, 30));
        var first = data.copy();
        for (int probe = 0; probe < 12; probe++) assertFalse(TreeFruitBudget.updateAvailableCredit(data, 30));
        assertEquals(first, data);
        assertTrue(TreeFruitBudget.updateAvailableCredit(data, 31));
        assertEquals(1, data.getLong("credit"));
        assertEquals(31, data.getLong("lastTick"));
    }

    @Test void reattachmentClearsOnlyTheFirstExistingTimestampAndRetainsEarnedCredit() {
        var data = new CompoundTag();
        data.putLong("credit", 300);
        data.putLong("lastTick", 80);
        var deserialized = data.copy();
        assertTrue(TreeFruitBudget.resetTick(deserialized));
        assertFalse(TreeFruitBudget.resetTick(deserialized));
        assertEquals(300, deserialized.getLong("credit"));
        assertTrue(TreeFruitBudget.updateAvailableCredit(deserialized, 2000));
        assertEquals(300, deserialized.getLong("credit"));
    }
}
