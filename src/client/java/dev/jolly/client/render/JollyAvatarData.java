package dev.jolly.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.renderer.item.ItemStackRenderState;

/** Extra per-player render data: pocket item models and whether the phone is out. */
public final class JollyAvatarData {
	public static final RenderStateDataKey<JollyAvatarData> KEY = RenderStateDataKey.create(() -> "jollymod:avatar");

	public final ItemStackRenderState left = new ItemStackRenderState();
	public final ItemStackRenderState right = new ItemStackRenderState();
	public boolean phoneOut;
	public float time;
}
