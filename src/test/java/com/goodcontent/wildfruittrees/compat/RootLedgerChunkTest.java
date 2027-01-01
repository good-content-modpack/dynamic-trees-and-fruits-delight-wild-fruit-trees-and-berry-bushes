package com.goodcontent.wildfruittrees.compat;

import static org.junit.jupiter.api.Assertions.*;

import com.goodcontent.wildfruittrees.WildFruitPolicy;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

final class RootLedgerChunkTest {
    @Test void createConvertAndDeleteShareARebuiltChunkIndexWithoutCrossingTheBoundary() {
        var ledger = new RootLedger();
        var left = new BlockPos(-1, 45, -16);
        var right = new BlockPos(0, 45, -16);
        var first = new RootLedger.Record(WildFruitPolicy.SAGUARO, WildFruitPolicy.SAGUARO, 42);
        var second = new RootLedger.Record(WildFruitPolicy.SAGUARO, WildFruitPolicy.MEGA_CACTUS, 24);
        ledger.putRecord(left, first);
        ledger.putRecord(right, second);
        first.lastTick = second.lastTick = 50;
        ledger.suspendChunk(-1, -1);
        assertEquals(Long.MIN_VALUE, first.lastTick);
        assertEquals(50, second.lastTick);
        assertEquals(List.of(), ledger.inheritedInChunk(-1, -1).orElseThrow());
        assertEquals(List.of(right), ledger.inheritedInChunk(0, -1).orElseThrow());

        ledger.putRecord(left, new RootLedger.Record(WildFruitPolicy.SAGUARO, WildFruitPolicy.MEGA_CACTUS, 0));
        assertSame(second, ledger.removeRecord(right));
        assertNull(ledger.recordAt(right));
        assertEquals(List.of(left), ledger.inheritedInChunk(-1, -1).orElseThrow());
        assertEquals(List.of(), ledger.inheritedInChunk(0, -1).orElseThrow());
        var nbt = ledger.save(new CompoundTag());
        assertEquals(RootLedger.SCHEMA, nbt.getInt("schema"));
        var rebuilt = RootLedger.load(nbt);
        assertEquals(nbt, rebuilt.save(new CompoundTag()));
        assertEquals(List.of(left), rebuilt.inheritedInChunk(-1, -1).orElseThrow());
        assertEquals(List.of(), rebuilt.inheritedInChunk(0, -1).orElseThrow());
    }

    @Test void persistedClockSurvivesDetachmentRestartAndDebitWithoutDuplicateProduction() {
        var ledger = new RootLedger();
        var pos = new BlockPos(7, 80, 9);
        var record = new RootLedger.Record(WildFruitPolicy.SAGUARO, WildFruitPolicy.SAGUARO, 0);
        ledger.putRecord(pos, record);
        assertFalse(ledger.reserve(record, 100));
        ledger.suspendChunk(0, 0);
        ledger = RootLedger.load(ledger.save(new CompoundTag()));
        record = ledger.recordAt(pos);
        assertTrue(ledger.reserve(record, 2600));
        ledger.debit(record);
        ledger = RootLedger.load(ledger.save(new CompoundTag()));
        record = ledger.recordAt(pos);
        assertFalse(ledger.reserve(record, 2600));
        assertEquals(0, record.credit);
        assertTrue(ledger.reserve(record, 500000));
        assertEquals(com.goodcontent.wildfruittrees.ProductionRates.MAX_CREDIT, record.credit);
    }

    @Test void onlyPersistentCreditChangesDirtyASaturatedLedger() {
        var ledger = new RootLedger();
        long cap = com.goodcontent.wildfruittrees.ProductionRates.MAX_CREDIT;
        var root = new RootLedger.Record(WildFruitPolicy.SAGUARO, WildFruitPolicy.SAGUARO, cap);
        assertTrue(ledger.reserve(root, 100));
        assertTrue(ledger.reserve(root, 120));
        assertEquals(120, root.lastTick);
        assertFalse(ledger.isDirty());
        assertEquals(cap, root.credit);
        ledger.debit(root);
        assertTrue(ledger.isDirty());
        ledger.setDirty(false);
        assertTrue(ledger.reserve(root, 121));
        assertTrue(ledger.isDirty());
        assertTrue(root.credit < cap);
        ledger.setDirty(false);
        ledger.refund(root);
        assertEquals(cap, root.credit);
        assertTrue(ledger.isDirty());
    }

    @Test void unreadableProvenanceIsUnknownRatherThanAnAuthoritativeEmptyChunk() {
        assertEquals(List.of(), new RootLedger().inheritedInChunk(3, 7).orElseThrow());
        var future = new CompoundTag(); future.putInt("schema", RootLedger.SCHEMA + 1);
        var unreadable = RootLedger.load(future);
        assertTrue(unreadable.inheritedInChunk(3, 7).isEmpty());
        unreadable.suspendChunk(3, 7);
        assertFalse(unreadable.isDirty());
        assertEquals(future, unreadable.save(new CompoundTag()));
    }
}
