package com.goodcontent.wildfruittrees.compat;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RootClientIndexTest {
    @Test void removeOneRootWithoutDiscardingBystandersOrOtherDimensions() {
        var index = new RootClientIndex();
        var overworld = new ResourceLocation("minecraft:overworld");
        var other = new ResourceLocation("minecraft:the_nether");
        var first = new BlockPos(-1, 64, 0);
        var sameChunk = new BlockPos(-2, 64, 0);
        var nextChunk = new BlockPos(0, 64, 0);
        index.page(overworld, -1, 0, true, List.of(first));
        index.page(overworld, -1, 0, false, List.of(sameChunk));
        index.change(overworld, nextChunk, true);
        index.change(other, first, true);
        index.change(overworld, first, false);
        assertFalse(index.contains(overworld, first));
        assertTrue(index.contains(overworld, sameChunk));
        assertTrue(index.contains(overworld, nextChunk));
        assertTrue(index.contains(other, first));
        index.unload(overworld, -1, 0);
        assertFalse(index.contains(overworld, sameChunk));
        index.page(overworld, 0, 0, true, List.of());
        assertFalse(index.contains(overworld, nextChunk));
        assertTrue(index.contains(other, first));
    }
}
