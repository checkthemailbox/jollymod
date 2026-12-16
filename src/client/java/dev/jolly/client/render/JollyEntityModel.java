package dev.jolly.client.render;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;

/** Vanilla Model wrapper around a baked JollyModel layer. glowPass instances draw only the glowing boxes. */
public class JollyEntityModel extends Model<JollyEntityModel.Anim> {
	/** What to animate: which baked animation and at what time (ticks). */
	public record Anim(String name, float time) {
		public static final Anim NONE = new Anim("", 0);
	}

	private final JollyModel source;
	private final boolean glowPass;

	public JollyEntityModel(ModelPart root, JollyModel source, boolean glowPass) {
		super(root, RenderTypes::entityCutout);
		this.source = source;
		this.glowPass = glowPass;
	}

	@Override
	public void setupAnim(Anim anim) {
		super.setupAnim(anim);
		if (!anim.name().isEmpty()) source.animate(root(), anim.name(), anim.time());
		source.setGlowPass(root(), glowPass);
	}
}
