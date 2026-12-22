package dev.jolly.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemStack;

/** Extra per-player render data: pocket item models, whether the phone is out, and the elytra in the extra slot. */
public final class JollyAvatarData {
	public static final RenderStateDataKey<JollyAvatarData> KEY = RenderStateDataKey.create(() -> "jollymod:avatar");

	public final ItemStackRenderState left = new ItemStackRenderState();
	public final ItemStackRenderState right = new ItemStackRenderState();
	public boolean phoneOut;
	public float time;
	/** Where the left and the right hand are on the steering wheel (see DriverArms), or null when not driving. */
	public org.joml.Vector3f leftHand, rightHand;
	/** How they hold their gun, or null. */
	public GunPose gun;
	public ItemStack elytra = ItemStack.EMPTY;

	/** What a player has on the back: the elytra from the extra slot, or else what is in the chest slot. */
	public static ItemStack elytra(HumanoidRenderState state, ItemStack chest) {
		JollyAvatarData data = state.getData(KEY);
		return data == null || data.elytra.isEmpty() ? chest : data.elytra;
	}
}
