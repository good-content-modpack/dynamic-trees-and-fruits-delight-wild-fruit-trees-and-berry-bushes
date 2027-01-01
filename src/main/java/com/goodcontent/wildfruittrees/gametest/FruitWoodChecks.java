// SPDX-License-Identifier: AGPL-3.0-or-later
package com.goodcontent.wildfruittrees.gametest;

import com.ferreusveritas.dynamictrees.systems.nodemapper.NetVolumeNode.Volume;
import com.ferreusveritas.dynamictrees.tree.species.Species;
import com.goodcontent.wildfruittrees.WildFruitTrees;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.registries.ForgeRegistries;

final class FruitWoodChecks {
    static void verify(GameTestHelper h, Species species, String name, BlockPos trunk) {
        var level = h.getLevel();
        var family = species.getFamily();
        var normal = family.getBranch().orElseThrow();
        var stripped = family.getStrippedBranch().orElseThrow();
        normal.stripBranch(level.getBlockState(trunk), level, trunk);
        h.assertTrue(level.getBlockState(trunk).is(stripped), "Wrong stripped branch: " + name);
        var planks = timber(h, name + "_planks");
        h.assertTrue(planks.defaultBlockState().is(BlockTags.PLANKS) && new ItemStack(planks).is(ItemTags.PLANKS), name + " plank tags");
        var menu = h.makeMockPlayer().inventoryMenu;
        for (String prefix : new String[]{"", "stripped_"}) {
            var log = timber(h, prefix + name + "_log");
            var wood = timber(h, prefix + name + "_wood");
            var branch = prefix.isEmpty() ? normal : stripped;
            h.assertTrue(branch.getPrimitiveLog().orElseThrow() == log, "Wrong primitive log: " + branch);
            var volume = new Volume();
            volume.addVolume(4 * Volume.VOXELSPERLOG, family.getBranchBlockIndex(branch));
            var drops = species.getBranchesDrops(level, volume);
            h.assertTrue(drops.stream().anyMatch(s -> s.is(log.asItem()))
                    && drops.stream().allMatch(s -> s.is(log.asItem()) || s.is(Items.STICK)), "Wrong timber: " + drops);
            for (var input : new Block[]{log, wood}) {
                h.assertTrue(input.defaultBlockState().is(BlockTags.LOGS) && new ItemStack(input).is(ItemTags.LOGS), input + " log tags");
                craft(h, menu, input, 1, planks, 4);
            }
            craft(h, menu, log, 4, wood, 3);
        }
        var hit = new BlockHitResult(Vec3.atCenterOf(trunk), Direction.UP, trunk, false);
        var use = new UseOnContext(level, null, InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE), hit);
        for (String suffix : new String[]{"_log", "_wood"}) {
            for (var axis : Direction.Axis.values()) {
                var state = timber(h, name + suffix).defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
                var result = state.getToolModifiedState(use, ToolActions.AXE_STRIP, true);
                h.assertTrue(result != null && result.is(timber(h, "stripped_" + name + suffix))
                        && result.getValue(RotatedPillarBlock.AXIS) == axis, "Wrong strip result: " + state);
            }
        }
    }

    private static Block timber(GameTestHelper h, String path) {
        var id = ResourceLocation.fromNamespaceAndPath(WildFruitTrees.MOD_ID, path);
        var block = ForgeRegistries.BLOCKS.getValue(id);
        h.assertTrue(block != null && block.asItem() != Items.AIR && id.equals(ForgeRegistries.ITEMS.getKey(block.asItem())),
                "Missing block or item " + id);
        return block;
    }

    private static void craft(GameTestHelper h, net.minecraft.world.inventory.InventoryMenu menu, Block input, int slots, Block output, int count) {
        var contents = net.minecraft.core.NonNullList.withSize(4, ItemStack.EMPTY);
        for (int i = 0; i < slots; i++) contents.set(i, new ItemStack(input));
        var grid = new TransientCraftingContainer(menu, 2, 2, contents);
        var level = h.getLevel();
        var result = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level)
                .map(r -> r.assemble(grid, level.registryAccess())).orElse(ItemStack.EMPTY);
        h.assertTrue(result.is(output.asItem()) && result.getCount() == count, "Unexpected recipe for " + input + ": " + result);
    }
}
