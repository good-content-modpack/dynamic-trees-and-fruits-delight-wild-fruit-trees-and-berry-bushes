// SPDX-License-Identifier: AGPL-3.0-or-later
package com.goodcontent.wildfruittrees;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/** Harvested timber is ordinary building material, not a branch or planting stock. */
final class FruitWood {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, WildFruitTrees.MOD_ID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, WildFruitTrees.MOD_ID);

    static void register(IEventBus bus) {
        WildFruitPolicy.ENERGY.keySet().stream().sorted().forEach(name -> {
            pillars(name + "_log");
            pillars(name + "_wood");
            block(name + "_planks", Planks::new);
        });
        BLOCKS.register(bus);
        ITEMS.register(bus);
    }

    private static void pillars(String id) {
        var stripped = block("stripped_" + id, () -> new Timber(null));
        block(id, () -> new Timber(stripped));
    }

    private static Supplier<Block> block(String id, Supplier<Block> factory) {
        var block = BLOCKS.register(id, factory);
        ITEMS.register(id, () -> new BlockItem(block.get(), new Item.Properties()));
        return block;
    }

    private static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).sound(SoundType.WOOD).ignitedByLava();
    }

    private static final class Timber extends RotatedPillarBlock {
        private final Supplier<Block> stripped;

        Timber(Supplier<Block> stripped) {
            super(FruitWood.properties().strength(2));
            this.stripped = stripped;
        }

        @Override public BlockState getToolModifiedState(BlockState state, UseOnContext context, ToolAction action, boolean simulate) {
            if (stripped != null && action == ToolActions.AXE_STRIP && context.getItemInHand().canPerformAction(action)) {
                return stripped.get().defaultBlockState().setValue(AXIS, state.getValue(AXIS));
            }
            return super.getToolModifiedState(state, context, action, simulate);
        }

        @Override public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction face) { return 5; }
        @Override public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction face) { return 5; }
    }

    private static final class Planks extends Block {
        Planks() { super(FruitWood.properties().strength(2, 3)); }
        @Override public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction face) { return 20; }
        @Override public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction face) { return 5; }
    }
}
