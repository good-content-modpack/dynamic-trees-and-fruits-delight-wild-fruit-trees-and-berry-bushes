package com.goodcontent.wildfruittrees.mixin;

import com.goodcontent.wildfruittrees.WildFruitPolicy;
import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraftforge.common.crafting.conditions.ICondition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.HashMap;
import java.util.Map;

@Mixin(RecipeManager.class)
public abstract class RecipeManagerMixin {
    /** Filter only explicit JSON item outputs; do not evaluate unrelated recipes with an empty registry. */
    @ModifyVariable(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("HEAD"), argsOnly = true)
    private Map<ResourceLocation, JsonElement> wildFruit$removeConversions(Map<ResourceLocation, JsonElement> original) {
        Map<ResourceLocation, JsonElement> filtered = new HashMap<>(original);
        filtered.entrySet().removeIf(entry -> wildFruit$blockedResult(entry.getValue()));
        return filtered;
    }

    // Forge conditional serializers invoke fromJson only on the winning branch. The
    // Forge-added overload is also the destination of the mapped two-argument bridge.
    @Inject(method = "fromJson(Lnet/minecraft/resources/ResourceLocation;Lcom/google/gson/JsonObject;Lnet/minecraftforge/common/crafting/conditions/ICondition$IContext;)Lnet/minecraft/world/item/crafting/Recipe;",
            at = @At("HEAD"), cancellable = true, remap = false, require = 1)
    private static void wildFruit$filterSelected(ResourceLocation id, com.google.gson.JsonObject json, ICondition.IContext context,
                                                  CallbackInfoReturnable<Recipe<?>> result) {
        if (wildFruit$blockedResult(json)) result.setReturnValue(null);
    }

    @org.spongepowered.asm.mixin.Unique
    private static boolean wildFruit$blockedResult(JsonElement json) {
        if (!json.isJsonObject()) return false;
        JsonElement result = json.getAsJsonObject().get("result");
        if (result == null) return false;
        if (result.isJsonObject()) result = result.getAsJsonObject().get("item");
        return result != null && result.isJsonPrimitive() && result.getAsJsonPrimitive().isString()
                && WildFruitPolicy.blockedPlantItem(result.getAsString());
    }
}
