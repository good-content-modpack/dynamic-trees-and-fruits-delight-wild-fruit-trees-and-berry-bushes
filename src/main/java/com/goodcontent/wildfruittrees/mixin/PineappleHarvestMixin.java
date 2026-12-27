package com.goodcontent.wildfruittrees.mixin;

import com.goodcontent.wildfruittrees.ForagePlant;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** L2's automated harvest otherwise replaces the ripe pineapple with air. */
@Pseudo
@Mixin(targets = "dev.xkmc.fruitsdelight.content.block.PineappleBlock", remap = false)
public abstract class PineappleHarvestMixin {
    @ModifyArg(method = "getHarvestResult", at = @At(value = "INVOKE",
        target = "Ldev/xkmc/l2harvester/api/HarvestResult;<init>(Lnet/minecraft/world/level/block/state/BlockState;Ljava/util/List;)V"), index = 0)
    private BlockState wildFruit$keepRosette(BlockState air) {
        var state = ((Block)(Object)this).defaultBlockState();
        return ForagePlant.of(state) == ForagePlant.PINEAPPLE ? ForagePlant.pineappleReset(state) : air;
    }
}
