package dev.jolly.client.mixin;

import dev.jolly.client.render.VrPose;
import net.minecraft.client.model.geom.builders.CubeDefinition;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;
import java.util.Set;

/** Boxes with only some sides that grow as well, for the halves of an arm. */
@Mixin(CubeListBuilder.class)
public class CubeListBuilderMixin implements VrPose.Boxes {
	@Shadow
	@Final
	private List<CubeDefinition> cubes;
	@Shadow
	private int xTexOffs;
	@Shadow
	private int yTexOffs;
	@Shadow
	private boolean mirror;

	@Override
	public CubeListBuilder jolly$box(float x, float y, float z, float w, float h, float d, CubeDeformation grow, Set<Direction> sides) {
		cubes.add(new CubeDefinition(null, xTexOffs, yTexOffs, x, y, z, w, h, d, grow, mirror, 1, 1, sides));
		return (CubeListBuilder) (Object) this;
	}
}
