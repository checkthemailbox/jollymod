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
	/** The kick of the snowball cannon in their hands, or null. */
	public dev.jolly.feature.Clip.Key kick;
	/** How they hold themselves in VR, or null. */
	public VrPose vr;
	public ItemStack elytra = ItemStack.EMPTY;
	/** How far they are with taking out their phone, in seconds of the animation phone_body; below 0 without one. */
	public float phone = -1;
	private static final java.util.Map<net.minecraft.world.entity.player.Player, float[]> PHONES = new java.util.WeakHashMap<>();

	/** Remembers when somebody took it out or put it away; that is the same backwards, twice as fast. */
	static float phone(net.minecraft.world.entity.player.Player player, boolean out, float time) {
		float[] last = PHONES.computeIfAbsent(player, p -> new float[] {out ? 1 : 0, -1000});
		if (last[0] != (out ? 1 : 0)) {
			last[0] = out ? 1 : 0;
			last[1] = time;
		}
		float t = (time - last[1]) / 20, all = dev.jolly.feature.Clip.of("phone_body").seconds;
		return out ? Math.min(t, all) : t * 2 < all ? all - t * 2 : -1;
	}

	/** Reads it for this frame. */
	public void phone(net.minecraft.world.entity.player.Player player, float time) {
		phone = phone(player, Boolean.TRUE.equals(player.getAttached(dev.jolly.feature.Pockets.PHONE_OUT)), time);
		phoneOut = phone > dev.jolly.feature.Clip.of("phone_body").mark("grab");
	}

	/** What a player has on the back: the elytra from the extra slot, or else what is in the chest slot. */
	public static ItemStack elytra(HumanoidRenderState state, ItemStack chest) {
		JollyAvatarData data = state.getData(KEY);
		return data == null || data.elytra.isEmpty() ? chest : data.elytra;
	}
}
