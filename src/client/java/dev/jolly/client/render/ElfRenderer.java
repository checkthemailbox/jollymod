package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jolly.JollyMod;
import dev.jolly.entity.Elf;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;

public class ElfRenderer extends MobRenderer<Elf, LivingEntityRenderState, JollyMobModel<LivingEntityRenderState>> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(JollyMod.id("elf"), "main");
	public static JollyModel MODEL;

	public ElfRenderer(EntityRendererProvider.Context ctx) {
		super(ctx, new JollyMobModel<>(ctx.bakeLayer(LAYER), MODEL, 1F), 0.35F);
	}

	@Override
	public LivingEntityRenderState createRenderState() {
		return new LivingEntityRenderState();
	}

	@Override
	protected void scale(LivingEntityRenderState state, PoseStack pose) {
		pose.scale(0.75F, 0.75F, 0.75F); // the Blender elf is 29 px tall; elves are small
	}

	@Override
	public Identifier getTextureLocation(LivingEntityRenderState state) {
		return MODEL.texture;
	}
}
