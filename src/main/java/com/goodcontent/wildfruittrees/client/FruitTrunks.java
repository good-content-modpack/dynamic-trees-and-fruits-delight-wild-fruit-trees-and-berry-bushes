package com.goodcontent.wildfruittrees.client;

import com.ferreusveritas.dynamictrees.block.branch.BranchBlock;
import com.ferreusveritas.dynamictrees.block.entity.SpeciesBlockEntity;
import com.ferreusveritas.dynamictrees.block.rooty.RootyBlock;
import com.goodcontent.wildfruittrees.WildFruitPolicy;
import com.goodcontent.wildfruittrees.WildFruitTrees;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

/** Resolve shared wood from the synced variant root, never by leaf proximity or family alone. */
@Mod.EventBusSubscriber(modid = WildFruitTrees.MOD_ID, value = Dist.CLIENT)
public final class FruitTrunks {
    private static final int RADIUS = 5, WIDTH = 2 * RADIUS + 1;
    private record Trunk(BranchBlock branch, ResourceLocation bark) {}
    private static volatile Map<BlockPos, Trunk> visible = Map.of();
    private static final Map<BlockPos, Trunk> next = new HashMap<>();
    private static ClientLevel world;
    private static int cursor, x, z;

    private FruitTrunks() {}

    static ResourceLocation bark(BlockPos pos, BlockState state) {
        Trunk trunk = visible.get(pos);
        return trunk != null && state.is(trunk.branch()) ? trunk.bark() : null;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (world != mc.level) {
            world = mc.level;
            next.clear();
            visible = Map.of();
            cursor = 0;
        }
        if (world == null || mc.player == null) return;
        var playerChunk = mc.player.chunkPosition();
        if (cursor != 0 && !insideScan(x, z, playerChunk.x, playerChunk.z)) {
            next.clear();
            cursor = 0;
        }
        if (cursor == 0) {
            x = playerChunk.x - RADIUS;
            z = playerChunk.z - RADIUS;
        }
        // Inspect loaded block entities only. Repeat to pick up late root packets and regrowth.
        for (int i = 0; i < 4 && cursor < WIDTH * WIDTH; i++, cursor++) {
            LevelChunk chunk = world.getChunkSource().getChunkNow(x + cursor % WIDTH, z + cursor / WIDTH);
            if (chunk != null) collect(chunk);
        }
        if (cursor < WIDTH * WIDTH) return;
        cursor = 0;
        if (!visible.equals(next)) {
            var dirty = new HashSet<SectionPos>();
            visible.forEach((pos, owner) -> { if (!owner.equals(next.get(pos))) dirty.add(SectionPos.of(pos)); });
            next.forEach((pos, owner) -> { if (!owner.equals(visible.get(pos))) dirty.add(SectionPos.of(pos)); });
            visible = Map.copyOf(next);
            for (var section : dirty) mc.levelRenderer.setSectionDirty(section.x(), section.y(), section.z());
        }
        next.clear();
    }

    static boolean insideScan(int left, int top, int playerX, int playerZ) {
        return playerX >= left && playerX < left + WIDTH && playerZ >= top && playerZ < top + WIDTH;
    }

    private static void collect(LevelChunk chunk) {
        for (var entity : chunk.getBlockEntities().values()) {
            if (!(entity instanceof SpeciesBlockEntity root) || root.isRemoved()) continue;
            var species = root.getSpecies();
            if (species == null || species.getRegistryName() == null) continue;
            String key = WildFruitPolicy.landmarkBark(species.getRegistryName().toString());
            if (key == null) continue;
            BlockPos soil = root.getBlockPos();
            var state = chunk.getBlockState(soil);
            if (!(state.getBlock() instanceof RootyBlock) || !state.getValue(RootyBlock.IS_VARIANT)) continue;
            BranchBlock branch = species.getFamily().getBranch().orElse(null);
            if (branch == null) continue;
            Trunk trunk = new Trunk(branch, new ResourceLocation(WildFruitTrees.MOD_ID, "block/bark/" + key));
            // Only the contiguous central trunk. Never cross into a touching neighbour's branches.
            for (int dy = 1; dy <= 48; dy++) {
                BlockPos pos = soil.above(dy);
                if (!chunk.getBlockState(pos).is(branch)) break;
                next.put(pos, trunk);
            }
        }
    }
}
