package dev.wellplaced.client;

import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.world.phys.Vec3;

/** Attaches the parts of a block that a piston moves to its drawing data. */
public record MovedParts(List<Entry> entries) {
	public static final RenderStateDataKey<MovedParts> KEY = RenderStateDataKey.create(() -> "wellplaced:moved_parts");
	public static final MovedParts NONE = new MovedParts(List.of());

	/** One part and its distance from the main block. */
	public record Entry(MovingBlockRenderState block, Vec3 offset) {
	}
}
