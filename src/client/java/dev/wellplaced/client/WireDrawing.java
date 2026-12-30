package dev.wellplaced.client;

import dev.wellplaced.part.WireSteps;
import java.util.Arrays;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadTransform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.minecraft.world.phys.Vec3;

/** Draws redstone dust that follows slabs and stairs, with the original model cut into pieces. */
final class WireDrawing {
	private static final float BLOCK = 16.0F;
	private static final float MIDDLE = 0.5F;

	private WireDrawing() {
	}

	/** Draws the dust on every step, on the edges between the steps, and at the borders. */
	static void Emit(ClientLevel level, BlockState state, Canvas canvas) {
		int[] floor = WireSteps.Floor(level, canvas.pos());
		BlockState flat = WireSteps.Flatten(state);
		if (Arrays.stream(floor).distinct().count() == 1) {
			Draw(canvas, flat, quad -> Raise(quad, floor[0]));
		} else {
			for (int quadrant = 0; quadrant < floor.length; quadrant++) {
				if (floor[quadrant] != WireSteps.NOTHING) {
					DrawQuadrant(canvas, flat, quadrant, floor[quadrant], WireSteps.OffsetTo(WireSteps.SideOf(level, canvas.pos())));
				}
			}

			DrawEdges(canvas, state, floor);
		}

		for (Direction direction : Direction.Plane.HORIZONTAL) {
			int[] quadrants = WireSteps.QuadrantsAt(direction);
			int[] climbs = WireSteps.ClimbsAt(level, canvas.pos(), state, direction);
			Vec3 offset = WireSteps.OffsetTo(WireSteps.SideOfClimb(level, canvas.pos(), state, direction));
			for (int half = 0; half < climbs.length; half++) {
				DrawStrip(canvas, Climbing(state, direction), direction, new Strip(half, floor[quadrants[half]], climbs[half], 0.0F, offset));
			}
		}
	}

	/** Draws one quarter of the dust at its height. The offset moves the whole dust to the side first. */
	private static void DrawQuadrant(Canvas canvas, BlockState flat, int quadrant, int height, Vec3 offset) {
		boolean isLowerX = (quadrant & 1) == 0;
		boolean isLowerZ = (quadrant & 2) == 0;
		Draw(canvas, flat, quad -> Shift(quad, offset)
			&& QuadClipper.Keep(quad, Direction.Axis.X, MIDDLE, isLowerX)
			&& QuadClipper.Keep(quad, Direction.Axis.Z, MIDDLE, isLowerZ)
			&& Raise(quad, height));
	}

	/** Draws the dust on the vertical faces between the steps of a stair. */
	private static void DrawEdges(Canvas canvas, BlockState state, int[] floor) {
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			int[] higher = WireSteps.QuadrantsAt(direction);
			int[] lower = WireSteps.QuadrantsAt(direction.getOpposite());
			for (int half = 0; half < higher.length; half++) {
				if (floor[lower[half]] != WireSteps.NOTHING) {
					DrawStrip(canvas, Climbing(state, direction), direction, new Strip(half, floor[lower[half]], floor[higher[half]], MIDDLE, Vec3.ZERO));
				}
			}
		}
	}

	/** Returns a state that only climbs in the direction. */
	private static BlockState Climbing(BlockState state, Direction direction) {
		BlockState climbing = state;
		for (Direction other : Direction.Plane.HORIZONTAL) {
			climbing = climbing.setValue(RedstoneWireBlock.PROPERTY_BY_DIRECTION.get(other), other == direction ? RedstoneSide.UP : RedstoneSide.NONE);
		}

		return climbing;
	}

	/** Draws a vertical strip. One texture is only one block high, so longer strips consist of several pieces. */
	private static void DrawStrip(Canvas canvas, BlockState climbing, Direction direction, Strip strip) {
		for (float bottom = strip.bottom(); bottom < strip.top(); bottom += BLOCK) {
			float start = bottom;
			float height = Math.min(BLOCK, strip.top() - bottom) / BLOCK;
			Direction.Axis across = direction.getAxis() == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
			Draw(canvas, climbing, quad -> !QuadClipper.IsFlat(quad, Direction.Axis.Y)
				&& Shift(quad, strip.offset())
				&& QuadClipper.Keep(quad, across, MIDDLE, strip.half() == 0)
				&& QuadClipper.Keep(quad, Direction.Axis.Y, height, true)
				&& Raise(quad.translate(-direction.getStepX() * strip.distance(), 0.0F, -direction.getStepZ() * strip.distance()), start));
		}
	}

	/** Moves a face to the side and cuts off what leaves the block space. */
	private static boolean Shift(MutableQuadView quad, Vec3 offset) {
		if (offset.equals(Vec3.ZERO)) {
			return true;
		}

		quad.translate((float) offset.x(), 0.0F, (float) offset.z());
		Direction.Axis axis = offset.x() == 0.0 ? Direction.Axis.Z : Direction.Axis.X;
		return QuadClipper.Keep(quad, axis, 0.0F, false) && QuadClipper.Keep(quad, axis, 1.0F, true);
	}

	/** Moves a face up. The height is a part of a block. */
	private static boolean Raise(MutableQuadView quad, float height) {
		quad.translate(0.0F, height / BLOCK, 0.0F);
		return true;
	}

	/** Draws the model of the state with a change to each quad. */
	private static void Draw(Canvas canvas, BlockState state, QuadTransform transform) {
		BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
		canvas.emitter().pushTransform(transform);
		try {
			canvas.random().setSeed(state.getSeed(canvas.pos()));
			PartHostModel.EmitOriginal(model, state, canvas, direction -> false);
		} finally {
			canvas.emitter().popTransform();
		}
	}

	/**
	 * One half of a vertical strip of dust.
	 *
	 * @param half 0 for the negative half, or 1 for the positive one
	 * @param bottom the lower end in sixteenths of a block
	 * @param top the upper end in sixteenths of a block
	 * @param distance the distance from the border in blocks
	 * @param offset the distance along the border
	 */
	private record Strip(int half, float bottom, float top, float distance, Vec3 offset) {
	}
}
