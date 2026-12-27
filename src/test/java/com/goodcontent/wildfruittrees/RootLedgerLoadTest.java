package com.goodcontent.wildfruittrees;

import static org.junit.jupiter.api.Assertions.*;

import com.goodcontent.wildfruittrees.compat.RootLedger;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.Test;

class RootLedgerLoadTest {
    @Test void acceptsCanonicalEmptyAndRealZeroPosition() {
        var empty = ledger();
        assertTrue(RootLedger.load(empty).supported());
        assertEquals(empty, RootLedger.load(empty).save(new CompoundTag()));
        var atZero = ledger(root(0));
        assertTrue(RootLedger.load(atZero).supported());
        assertEquals(atZero, RootLedger.load(atZero).save(new CompoundTag()));
    }

    @Test void quarantinesSchemaTypeContainerAndAmbiguousPositionsWithoutDirtying() {
        var narrowed = ledger(root(0)); narrowed.putLong("schema", 4294967297L);
        var missing = ledger(root(0)); missing.remove("roots");
        var wrongType = ledger(); wrongType.putInt("roots", 1);
        var wrongElement = ledger(); var text = new ListTag(); text.add(StringTag.valueOf("owned data")); wrongElement.put("roots", text);
        var positionAbsent = root(0); positionAbsent.remove("pos");
        var positionInt = root(0); positionInt.putInt("pos", 0);
        var invalidCredit = root(0); invalidCredit.putString("credit", "42");
        for (var raw : List.of(narrowed, missing, wrongType, wrongElement, ledger(positionAbsent),
                ledger(positionInt), ledger(root(0), root(0)), ledger(invalidCredit))) {
            var result = RootLedger.load(raw);
            assertFalse(result.supported());
            assertThrows(IllegalStateException.class, result::requireSupported);
            // Must decline before touching a world or staging any mutation.
            assertFalse(result.reserve(null, BlockPos.ZERO));
            result.remove(null, BlockPos.ZERO);
            result.converted(null, BlockPos.ZERO);
            assertFalse(result.isDirty());
            assertEquals(raw, result.save(new CompoundTag()));
        }
    }

    private static CompoundTag ledger(CompoundTag... rows) {
        var tag = new CompoundTag(); tag.putInt("schema", RootLedger.SCHEMA);
        var list = new ListTag(); for (var row : rows) list.add(row);
        tag.put("roots", list); return tag;
    }
    private static CompoundTag root(long pos) {
        var tag = new CompoundTag(); tag.putLong("pos", pos);
        tag.putString("source", WildFruitPolicy.SAGUARO); tag.putString("species", WildFruitPolicy.MEGA_CACTUS);
        tag.putLong("credit", 42); return tag;
    }
}
