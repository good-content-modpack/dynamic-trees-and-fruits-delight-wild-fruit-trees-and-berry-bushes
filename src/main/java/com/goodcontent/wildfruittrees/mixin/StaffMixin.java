package com.goodcontent.wildfruittrees.mixin;

import com.goodcontent.wildfruittrees.WildFruitPolicy;
import com.goodcontent.wildfruittrees.LoadedTreeLookup;
import com.ferreusveritas.dynamictrees.item.Staff;
import com.ferreusveritas.dynamictrees.tree.species.Species;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Staff.class)
public abstract class StaffMixin {
    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
    private void wildFruit$noCopyOrPaste(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        var pos = context.getClickedPos();
        var level = context.getLevel();
        if (!level.hasChunkAt(pos)) return;
        var state = level.getBlockState(pos);
        // Match the native staff's foliage/replacement targeting before checking its source.
        if (state.canBeReplaced() || state.is(com.ferreusveritas.dynamictrees.data.DTBlockTags.FOLIAGE)) pos = pos.below();
        if (LoadedTreeLookup.isProtected(level, pos)) cir.setReturnValue(InteractionResult.FAIL);
    }

    // The pinned Staff returns from successful copy before reading the stored species.
    @Inject(method = "useOn", at = @At(value = "INVOKE", target = "Lcom/ferreusveritas/dynamictrees/item/Staff;getSpecies(Lnet/minecraft/world/item/ItemStack;)Lcom/ferreusveritas/dynamictrees/tree/species/Species;", remap = false), cancellable = true)
    private void wildFruit$noFixedPaste(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        Species species = ((Staff)(Object)this).getSpecies(context.getItemInHand());
        var id = species.getRegistryName();
        if (id != null && WildFruitPolicy.fixedTree(id.toString())) cir.setReturnValue(InteractionResult.FAIL);
    }
}
