package com.goodcontent.wildfruittrees.compat;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;

/** Client-thread cache indexed by exactly the region owned by a watch/reset packet. */
final class RootClientIndex {
    private final Map<ResourceLocation, Map<Long, Set<Long>>> dimensions = new HashMap<>();

    void page(ResourceLocation dimension, int x, int z, boolean reset, List<BlockPos> roots) {
        if (reset) unload(dimension, x, z);
        if (roots.isEmpty()) return;
        var bucket = dimensions.computeIfAbsent(dimension, ignored -> new HashMap<>())
                .computeIfAbsent(ChunkPos.asLong(x, z), ignored -> new HashSet<>());
        roots.forEach(root -> bucket.add(root.asLong()));
    }

    void change(ResourceLocation dimension, BlockPos root, boolean inherited) {
        int x = root.getX() >> 4, z = root.getZ() >> 4;
        if (inherited) {
            page(dimension, x, z, false, List.of(root));
        } else {
            Set<Long> roots = bucket(dimension, x, z);
            if (roots == null) return;
            if (roots.remove(root.asLong()) && roots.isEmpty()) unload(dimension, x, z);
        }
    }

    boolean contains(ResourceLocation dimension, BlockPos root) {
        Set<Long> roots = bucket(dimension, root.getX() >> 4, root.getZ() >> 4);
        return roots != null && roots.contains(root.asLong());
    }

    private Set<Long> bucket(ResourceLocation dimension, int x, int z) {
        var chunks = dimensions.get(dimension);
        return chunks == null ? null : chunks.get(ChunkPos.asLong(x, z));
    }

    void unload(ResourceLocation dimension, int x, int z) {
        var chunks = dimensions.get(dimension);
        if (chunks == null) return;
        chunks.remove(ChunkPos.asLong(x, z));
        if (chunks.isEmpty()) dimensions.remove(dimension);
    }

    void clear() { dimensions.clear(); }
}
