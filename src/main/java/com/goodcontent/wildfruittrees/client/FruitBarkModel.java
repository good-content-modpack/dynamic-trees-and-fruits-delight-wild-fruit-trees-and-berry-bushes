package com.goodcontent.wildfruittrees.client;

import com.goodcontent.wildfruittrees.WildFruitTrees;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Keep DT's native radius, connections and cut ends; replace only bark UVs. */
@Mod.EventBusSubscriber(modid = WildFruitTrees.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class FruitBarkModel extends BakedModelWrapper<BakedModel> {
    private static final Set<String> BRANCHES = Set.of("oak_branch", "birch_branch", "spruce_branch", "jungle_branch");
    private static final ModelProperty<ResourceLocation> BARK = new ModelProperty<>();

    private FruitBarkModel(BakedModel model) { super(model); }

    @SubscribeEvent
    public static void bake(ModelEvent.ModifyBakingResult event) {
        event.getModels().replaceAll((id, model) -> id instanceof ModelResourceLocation location
            && !location.getVariant().equals("inventory") && id.getNamespace().equals("dynamictrees")
            && BRANCHES.contains(id.getPath()) ? new FruitBarkModel(model) : model);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        ModelData base = originalModel.getModelData(level, pos, state, data);
        ResourceLocation bark = FruitTrunks.bark(pos, state);
        return bark == null ? base : base.derive().with(BARK, bark).build();
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random,
                                    ModelData data, RenderType type) {
        List<BakedQuad> nativeQuads = originalModel.getQuads(state, side, random, data, type);
        ResourceLocation bark = data.get(BARK);
        if (bark == null || nativeQuads.isEmpty()) return nativeQuads;
        TextureAtlasSprite old = originalModel.getParticleIcon();
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(bark);
        if (!sprite.contents().name().equals(bark)) return nativeQuads;
        List<BakedQuad> result = new ArrayList<>(nativeQuads.size());
        for (BakedQuad quad : nativeQuads) {
            if (quad.getSprite() != old) {
                result.add(quad);
                continue;
            }
            // Vanilla BLOCK vertex format: XYZ, colour, UV, light, normal. Never edit shared quads.
            int[] vertices = quad.getVertices().clone();
            for (int i = 0; i < vertices.length; i += vertices.length / 4) {
                vertices[i + 4] = Float.floatToRawIntBits(sprite.getU(old.getUOffset(Float.intBitsToFloat(vertices[i + 4]))));
                vertices[i + 5] = Float.floatToRawIntBits(sprite.getV(old.getVOffset(Float.intBitsToFloat(vertices[i + 5]))));
            }
            result.add(new BakedQuad(vertices, quad.getTintIndex(), quad.getDirection(), sprite,
                quad.isShade(), quad.hasAmbientOcclusion()));
        }
        return result;
    }
}
