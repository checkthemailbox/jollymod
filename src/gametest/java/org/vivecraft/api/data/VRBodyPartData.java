package org.vivecraft.api.data;

import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionfc;

public interface VRBodyPartData {
	Vec3 getPos();

	Quaternionfc getRotation();
}
