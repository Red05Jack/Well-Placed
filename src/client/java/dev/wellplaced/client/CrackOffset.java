package dev.wellplaced.client;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.world.phys.Vec3;

/** Attaches the distance from the normal position to the drawing data of the mining cracks. */
public final class CrackOffset {
	public static final RenderStateDataKey<Vec3> KEY = RenderStateDataKey.create(() -> "wellplaced:crack_offset");

	private CrackOffset() {
	}
}
