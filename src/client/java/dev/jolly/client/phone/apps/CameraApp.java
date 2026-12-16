package dev.jolly.client.phone.apps;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.jolly.client.phone.CameraFeed;
import dev.jolly.client.phone.Canvas;
import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.PhoneState;
import dev.jolly.client.phone.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

import java.io.File;

/** A real camera: live viewfinder of what you are looking at, and the shutter saves that view (no HUD, hand or phone). */
public class CameraApp extends PhoneApp {
	private static final int VF_TOP = 60, VF_BOTTOM_GAP = 104;
	private long flashAt;
	private File lastPhoto;

	public CameraApp() {
		super("Camera", "camera", 0xFF3A3A3C);
	}

	@Override
	public boolean lightStatusBar() {
		return true;
	}

	private static float aspect() {
		return PhoneScreen.W / (float) (PhoneScreen.H - VF_TOP - VF_BOTTOM_GAP);
	}

	@Override
	public void draw(Canvas g, int w, int h, double mx, double my, float delta) {
		CameraFeed.keepAlive();
		g.fill(0, 0, w, h, 0xFF000000);
		int vfBottom = h - VF_BOTTOM_GAP;
		Ui.centered(g, "PHOTO", w / 2F, vfBottom + 8, Ui.YELLOW, 0.72F);
		Ui.centered(g, "VIDEO", w / 2F - 50, vfBottom + 8, 0xFFB0B0B5, 0.72F);
		Ui.centered(g, "PORTRAIT", w / 2F + 54, vfBottom + 8, 0xFFB0B0B5, 0.72F);
		boolean hover = Ui.in(mx, my, w / 2 - 24, h - 70, 48, 48);
		Ui.circle(g, w / 2F, h - 46, 25, 0xFFFFFFFF);
		Ui.circle(g, w / 2F, h - 46, 22.5F, 0xFF000000);
		Ui.circle(g, w / 2F, h - 46, 20.5F, hover ? 0xFFDDDDDD : 0xFFFFFFFF);
		// last photo thumbnail
		Ui.round(g, 26, h - 62, 32, 32, 7, 0xFF2C2C2E);
		if (lastPhoto == null) Ui.glyph(g, "photos", 26, h - 62, 32);
		else PhotosApp.drawThumb(g, lastPhoto, 26, h - 62, 32);
		long since = System.currentTimeMillis() - flashAt;
		if (since >= 0 && since < 300) g.fill(0, VF_TOP, w, vfBottom, Ui.alpha(0xFFFFFFFF, 1 - since / 300F));
	}

	@Override
	public void drawGpu(GuiGraphicsExtractor g, int w, int h) {
		TextureTarget feed = CameraFeed.target();
		if (feed == null || feed.getColorTextureView() == null) return;
		long since = System.currentTimeMillis() - flashAt;
		if (since >= 0 && since < 300) return; // white flash covers the viewfinder
		int vfBottom = h - VF_BOTTOM_GAP;
		// centre-crop the world view to the viewfinder's shape
		float feedAspect = feed.width / (float) feed.height, a = aspect();
		float u = feedAspect > a ? (1 - a / feedAspect) / 2 : 0, v = feedAspect > a ? 0 : (1 - feedAspect / a) / 2;
		g.blit(feed.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), 0, VF_TOP, w, vfBottom, u, 1 - u, 1 - v, v); // render targets are stored bottom-up
		for (int i = 1; i < 3; i++) {
			g.fill(w * i / 3, VF_TOP, w * i / 3 + 1, vfBottom, 0x40FFFFFF);
			g.fill(0, VF_TOP + (vfBottom - VF_TOP) * i / 3, w, VF_TOP + (vfBottom - VF_TOP) * i / 3 + 1, 0x40FFFFFF);
		}
	}

	@Override
	public boolean click(double mx, double my, int button) {
		int w = PhoneScreen.W, h = PhoneScreen.H;
		if (Ui.in(mx, my, w / 2 - 24, h - 70, 48, 48)) {
			CameraFeed.takePhoto(aspect(), file -> {
				lastPhoto = file;
				PhoneState.notify("Photos", "Photo saved", file.getName());
			});
			flashAt = System.currentTimeMillis();
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 2.0F, 0.8F));
		} else if (Ui.in(mx, my, 26, h - 62, 32, 32)) {
			phone.launch(phone.find(PhotosApp.class));
		}
		return true;
	}
}
