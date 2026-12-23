package dev.jolly.client.render;

import dev.jolly.feature.Clip;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.function.Function;

/** A model from Blender whose bones are moved by an animation made there (see Clip): the state says where each bone is, in pixels, or null to leave it out. */
public class Puppet extends Model<Function<String, Clip.@Nullable Key>> {
	private final JollyModel source;

	public Puppet(ModelPart root, JollyModel source) {
		super(root, RenderTypes::entityCutout);
		this.source = source;
	}

	@Override
	public void setupAnim(Function<String, Clip.@Nullable Key> bones) {
		super.setupAnim(bones);
		for (JollyModel.Part p : source.parts) {
			if (p.size() != null || p.parent() == null) continue;
			ModelPart part = source.find(root(), p.name());
			Clip.Key k = bones.apply(p.name());
			part.visible = k != null;
			if (k == null) continue;
			Vector3f turn = k.turn().getEulerAnglesZYX(new Vector3f());
			part.setPos(k.at().x, k.at().y, k.at().z);
			part.setRotation(turn.x, turn.y, turn.z);
		}
	}
}
