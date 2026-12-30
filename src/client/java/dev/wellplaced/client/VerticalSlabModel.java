package dev.wellplaced.client;

import java.util.function.Predicate;
import java.util.List;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Cuts the model of the double slab in half. The textures stay upright this way, and resource packs that change the slab also change this
 * model.
 */
final class VerticalSlabModel implements BlockStateModel {
	private static final int VERTICES = 4;
	private static final float MIDDLE = 0.5F;
	private static final float TOLERANCE = 1.0E-2F;

	private final BlockState m_whole;
	private final Direction m_facing;

	/**
	 * @param whole the double slab
	 * @param facing the side of the block space that the slab touches
	 */
	VerticalSlabModel(BlockState whole, Direction facing) {
		this.m_whole = whole;
		this.m_facing = facing;
	}

	/** Returns the model of the double slab. It may come from another mod or a resource pack, so it is looked up every time. */
	private BlockStateModel Whole() {
		return Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(this.m_whole);
	}

	/** Keeps the half of the quad that belongs to the slab. Returns false if nothing remains. */
	private boolean Cut(MutableQuadView quad) {
		Direction.Axis axis = this.m_facing.getAxis();
		boolean isNegative = this.m_facing.getAxisDirection() == Direction.AxisDirection.NEGATIVE;
		float openSide = isNegative ? 1.0F : 0.0F;
		if (QuadClipper.IsFlat(quad, axis) && Math.abs(quad.posByIndex(0, axis.ordinal()) - openSide) < TOLERANCE) {
			for (int vertex = 0; vertex < VERTICES; vertex++) {
				Move(quad, vertex, axis, isNegative ? -MIDDLE : MIDDLE);
			}

			quad.cullFace(null);
			return true;
		}

		return QuadClipper.Keep(quad, axis, MIDDLE, isNegative);
	}

	/** Moves the vertex along the axis. */
	private static void Move(MutableQuadView quad, int vertex, Direction.Axis axis, float distance) {
		quad.pos(
			vertex,
			quad.x(vertex) + (axis == Direction.Axis.X ? distance : 0.0F),
			quad.y(vertex) + (axis == Direction.Axis.Y ? distance : 0.0F),
			quad.z(vertex) + (axis == Direction.Axis.Z ? distance : 0.0F)
		);
	}

	@Override
	public void emitQuads(
		QuadEmitter emitter, BlockAndTintGetter view, BlockPos pos, BlockState state, RandomSource random, Predicate<@Nullable Direction> cullTest
	) {
		Direction open = this.m_facing.getOpposite();
		emitter.pushTransform(this::Cut);
		try {
			Canvas canvas = new Canvas(emitter, view, pos, state, random, cullTest);
			PartHostModel.EmitOriginal(this.Whole(), this.m_whole, canvas, direction -> direction != open && cullTest.test(direction));
		} finally {
			emitter.popTransform();
		}
	}

	@Override
	public void collectParts(RandomSource random, List<BlockStateModelPart> output) {
		// The renderer of Fabric only calls emitQuads.
	}

	@Override
	public Material.Baked particleMaterial() {
		return this.Whole().particleMaterial();
	}

	@Override
	public int materialFlags() {
		return this.Whole().materialFlags();
	}
}
