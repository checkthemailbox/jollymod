package org.vivecraft.api.client;

import org.vivecraft.api.data.VRPose;

/** Stands in for Vivecraft in the tests; whoever plays is in VR once there is a pose. */
public interface VRClientAPI {
	VRPose[] POSE = {null};

	static VRClientAPI instance() {
		return new VRClientAPI() {};
	}

	default boolean isVRActive() {
		return POSE[0] != null;
	}

	default boolean isSeated() {
		return false;
	}

	default boolean isLeftHanded() {
		return false;
	}

	default float getWorldScale() {
		return 1;
	}

	default VRPose getPostTickWorldPose() {
		return POSE[0];
	}

	default VRPose getWorldRenderPose() {
		return POSE[0];
	}
}
