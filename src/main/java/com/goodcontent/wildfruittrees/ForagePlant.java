package com.goodcontent.wildfruittrees;

import com.mojang.logging.LogUtils;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.registries.ForgeRegistries;

/** Fixed anchors with native block states, not single-block berry geometry. No scans or saved timers. */
public enum ForagePlant {
    LEMON(2, 1.5, "fruitsdelight:lemon_tree"),
    PINEAPPLE(2, 1, "fruitsdelight:pineapple"),
    MELON(1, 1, "minecraft:melon_stem"),
    HAMI(1, 1, "fruitsdelight:hamimelon_stem"),
    ATTACHED(0, 1, "minecraft:attached_melon_stem", "fruitsdelight:attached_hamimelon_stem"),
    BLUE(0, 1, "aether:berry_bush"),
    BLUE_STEM(1, 2, "aether:berry_bush_stem"),
    GLOW(1, 1, "minecraft:cave_vines", "minecraft:cave_vines_plant"),
    TORCH(1, 1, "twilightforest:torchberry_plant"),
    MULBERRY(3, 1, "upgrade_aquatic:mulberry_vine"),
    LICHEN(1, 2.5, "the_deep_void:desolate_lichen"),
    GRIMBERRY(0, 1, "the_deep_void:blossoming_desolate_lichen"),
    FIRETHORN(2, 2.5, "goety:firethorn"),
    // Hexerei rolls the berry by-product only half the time. Budget ~15 magical
    // berries per reference field, not 40 berries on top of the flower harvest.
    BELLADONNA(3, 3.5, "hexerei:belladonna_plant"),
    COFFEE(2, 1, "farmersrespite:coffee_stem", "farmersrespite:coffee_stem_middle", "farmersrespite:coffee_stem_double"),
    CHORUS(1, 1, "minecraft:chorus_flower"),
    // Native support and branching, no independent harvest clock.
    SUPPORT(0, 1, "minecraft:chorus_plant", "farmersrespite:coffee_bush", "farmersrespite:coffee_bush_top",
        "farmersrespite:wild_coffee_bush", "fruitsdelight:wild_pineapple");

    private final Set<String> ids;
    private final double chance;
    private static volatile Map<Block, ForagePlant> plants = Map.of();
    ForagePlant(int stages, double yield, String... ids) {
        this.ids = Set.of(ids);
        this.chance = ProductionRates.fieldChance(stages, yield);
    }

    /** Bind only installed providers, once registries are complete. Hot state queries do no ID allocation. */
    public static void bind() {
        var index = new IdentityHashMap<Block, ForagePlant>();
        for (var plant : values()) for (var id : plant.ids) {
            var block = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(id));
            if (block == null || block == Blocks.AIR) continue;
            if (plant.supportsProvider(block)) index.put(block, plant);
            else LogUtils.getLogger().warn("Leaving incompatible forage provider {} to native behavior ({})", id, plant);
        }
        // Both sides of a harvest/regrowth swap must be admitted or neither should override native behavior.
        keepCompletePair(index, BLUE, BLUE_STEM);
        keepCompletePair(index, LICHEN, GRIMBERRY);
        plants = Collections.unmodifiableMap(index);
    }
    private static void keepCompletePair(Map<Block, ForagePlant> index, ForagePlant ripe, ForagePlant empty) {
        if (index.containsValue(ripe) == index.containsValue(empty)) return;
        LogUtils.getLogger().warn("Leaving incomplete forage pair {} / {} to native behavior", ripe, empty);
        index.values().removeIf(plant -> plant == ripe || plant == empty);
    }
    public boolean supportsProvider(Block block) {
        var state = block.defaultBlockState();
        var definition = block.getStateDefinition();
        return switch (this) {
            case LEMON -> block instanceof BonemealableBlock && state.hasProperty(DoublePlantBlock.HALF) && ages(block, "age", 4);
            case PINEAPPLE, MULBERRY -> ages(block, "age", 4);
            case FIRETHORN, BELLADONNA -> ages(block, "age", 3);
            case COFFEE -> ages(block, "age", 2)
                && (definition.getProperty("age1") == null || ages(block, "age1", 2));
            case GLOW -> state.hasProperty(BlockStateProperties.BERRIES);
            case TORCH -> definition.getProperty("has_torchberries") instanceof BooleanProperty;
            case CHORUS -> ages(block, "age", 5);
            case MELON, HAMI -> block instanceof StemBlock stem && stem.getFruit() != null
                && stem.getFruit().getAttachedStem() != null;
            default -> true;
        };
    }
    private static boolean ages(Block block, String name, int maximum) {
        if (!(block.getStateDefinition().getProperty(name) instanceof IntegerProperty age)) return false;
        for (int i = 0; i <= maximum; i++) if (!age.getPossibleValues().contains(i)) return false;
        return true;
    }
    public static ForagePlant of(BlockState state) { return plants.get(state.getBlock()); }
    public static boolean isAnchor(String id) {
        for (var plant : values()) if (plant.ids.contains(id)) return true;
        return false;
    }
    public boolean field() { return this == LEMON || this == PINEAPPLE || this == BLUE || this == MELON || this == HAMI || this == FIRETHORN; }
    public boolean stem() { return this == MELON || this == HAMI || this == ATTACHED; }

    private static int age(BlockState state, String name) {
        return state.getBlock().getStateDefinition().getProperty(name) instanceof IntegerProperty p ? state.getValue(p) : -1;
    }
    private static boolean flag(BlockState state, String name) {
        return state.getBlock().getStateDefinition().getProperty(name) instanceof BooleanProperty p && state.getValue(p);
    }
    private static BlockState age(BlockState state, String name, int value) {
        return state.setValue((IntegerProperty)state.getBlock().getStateDefinition().getProperty(name), value);
    }
    private BlockState swap(BlockState from) {
        var target = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(ids.iterator().next()));
        return target == null || target == Blocks.AIR ? from : target.withPropertiesOf(from);
    }

    /** Some native empty states (notably picked hanging vines) only accept bonemeal. */
    public boolean regrowing(BlockState state) {
        return switch (this) {
            case LEMON -> state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.LOWER && age(state, "age") < 4;
            case PINEAPPLE, MULBERRY -> age(state, "age") < 4;
            case FIRETHORN, BELLADONNA -> age(state, "age") < 3;
            case COFFEE -> age(state, "age") < 2 || age(state, "age1") == 0 || age(state, "age1") == 1;
            case GLOW -> !state.getValue(BlockStateProperties.BERRIES);
            case TORCH -> !flag(state, "has_torchberries");
            case CHORUS -> age(state, "age") == 4;
            case LICHEN, BLUE_STEM, MELON, HAMI -> true;
            default -> false;
        };
    }

    /** Return false where native age advancement or branching must run. */
    public boolean tick(ServerLevel level, BlockPos pos, BlockState state, RandomSource random) {
        if (chance == 0 || this == CHORUS && age(state, "age") < 4) return false;
        if ((this == MELON || this == HAMI) && state.getValue(StemBlock.AGE) < 7) return false;
        if (!regrowing(state) || !level.isAreaLoaded(pos, 1) || !level.getBlockState(pos).equals(state)) return true;
        double rate = this == MULBERRY && flag(state, "double") ? chance / 2 : chance;
        if (!ForgeHooks.onCropsGrowPre(level, pos, state, random.nextDouble() < rate)) return true;
        if (!level.isAreaLoaded(pos, 1) || level.getBlockState(pos) != state || !state.canSurvive(level, pos)) return true;
        if (this == MELON || this == HAMI) {
            MelonPatch.replenish(level, pos, state, random);
        } else if (this == LEMON) {
            // One roll per PAIR. Let FD update its companion and keep native half/age semantics.
            var above = level.getBlockState(pos.above());
            if (above.is(state.getBlock()) && above.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER)
                ((BonemealableBlock)state.getBlock()).performBonemeal(level, random, pos, state);
        } else {
            int first = age(state, "age");
            BlockState next = switch (this) {
                case BLUE_STEM -> BLUE.swap(state);
                case LICHEN -> GRIMBERRY.swap(state);
                case GLOW -> state.setValue(BlockStateProperties.BERRIES, true);
                case TORCH -> state.setValue((BooleanProperty)state.getBlock().getStateDefinition().getProperty("has_torchberries"), true);
                case COFFEE -> first < 2 ? age(state, "age", first + 1) : age(state, "age1", age(state, "age1") + 1);
                default -> age(state, "age", first + 1);
            };
            if (next.canSurvive(level, pos)) level.setBlockAndUpdate(pos, next);
        }
        if (!level.getBlockState(pos).equals(state)) ForgeHooks.onCropsGrowPost(level, pos, state);
        return true;
    }

    /** Only replace destructive/config-dependent picking. Other species retain their native use and drops. */
    public InteractionResult pick(Level level, BlockPos pos, BlockState state) {
        BlockState next;
        String product;
        int max = 1;
        switch (this) {
            case PINEAPPLE -> {
                if (age(state, "age") != 4) return InteractionResult.PASS;
                next = pineappleReset(state); product = "fruitsdelight:pineapple";
            }
            case GRIMBERRY -> {
                next = LICHEN.swap(state); product = "the_deep_void:grimberry"; max = 4;
            }
            case BLUE -> {
                next = BLUE_STEM.swap(state); product = "aether:blue_berry"; max = 3;
            }
            case CHORUS -> {
                if (age(state, "age") != 5) return InteractionResult.PASS;
                next = age(state, "age", 4); product = "minecraft:chorus_fruit";
            }
            default -> { return InteractionResult.PASS; }
        }
        var item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(product));
        if (item == null || item == Items.AIR || next == state || level.getBlockState(pos) != state) return InteractionResult.FAIL;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!level.setBlockAndUpdate(pos, next)) return InteractionResult.FAIL;
        Block.popResource(level, pos, new ItemStack(item, 1 + level.random.nextInt(max)));
        level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 1, 1);
        return InteractionResult.CONSUME;
    }
    public static BlockState pineappleReset(BlockState state) { return age(state, "age", 2); }
}
