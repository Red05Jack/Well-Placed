package dev.wellplaced.client;

import dev.wellplaced.part.Part;
import dev.wellplaced.part.PartStorage;
import dev.wellplaced.part.RailHeights;
import dev.wellplaced.part.RowShape;
import dev.wellplaced.part.SmallBlocks;
import dev.wellplaced.part.WireSteps;
import java.util.EnumSet;
import java.util.function.Predicate;
import java.util.Set;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Draws a main block at its place and the original models of its parts. Runs on chunk building threads. */
final class PartHostModel extends WrapperBlockStateModel {
	private static final int NO_TINT = -1;
	private static final int VERTICES = 4;
	private static final Set<Direction> ALL_SIDES = EnumSet.allOf(Direction.class);
	private static final ThreadLocal<Boolean> IS_DRAWING_ORIGINAL = ThreadLocal.withInitial(() -> false);

	/** Wraps the model of a main block. */
	PartHostModel(BlockStateModel wrapped) {
		super(wrapped);
	}

	/**
	 * Draws the model without the parts that this class adds. Other mods may wrap this class, so the model cannot be recognized by its class.
	 * Parts would draw themselves again without end.
	 */
	static void EmitOriginal(BlockStateModel model, BlockState state, Canvas canvas, Predicate<@Nullable Direction> cullTest) {
		boolean wasDrawingOriginal = IS_DRAWING_ORIGINAL.get();
		IS_DRAWING_ORIGINAL.set(true);
		try {
			model.emitQuads(canvas.emitter(), canvas.view(), canvas.pos(), state, canvas.random(), cullTest);
		} finally {
			IS_DRAWING_ORIGINAL.set(wasDrawingOriginal);
		}
	}

	/** Returns the level if the model is drawn as a part of the world, or null for pistons, falling blocks, and cracks. */
	private static @Nullable ClientLevel WorldOf(BlockAndTintGetter view) {
		boolean isSingleBlock = view == BlockAndTintGetter.EMPTY || view instanceof MovingBlockRenderState;
		return isSingleBlock ? null : Minecraft.getInstance().level;
	}

	/** Returns the place of a main block that is not at its normal position, or null. */
	private static @Nullable Part MovedMain(ClientLevel level, BlockPos pos, BlockState state) {
		Part main = PartStorage.Cell(level, pos).Main();
		return main != null && main.state().is(state.getBlock()) ? main : null;
	}

	/** Returns the height of a large block that is moved up or down, or 0. */
	private static int HeightOf(ClientLevel level, BlockPos pos) {
		Part main = PartStorage.Cell(level, pos).Main();
		return main == null || SmallBlocks.CanShare(main.state()) ? 0 : main.shift().getY();
	}

	/** Whether the main block is a fence that is not in the middle. */
	private static boolean IsMovedRow(ClientLevel level, BlockPos pos) {
		Part main = PartStorage.Cell(level, pos).Main();
		return main != null && main.IsRow() && RowShape.IsMoved(main.shift());
	}

	/** Returns the sides on which the neighbor has another height, so neither block hides the other one. */
	private static Set<Direction> OpenSides(ClientLevel level, BlockPos pos, int height) {
		Set<Direction> sides = EnumSet.noneOf(Direction.class);
		for (Direction direction : Direction.values()) {
			if (HeightOf(level, pos.relative(direction)) != height || direction.getAxis().isVertical() && IsMovedRow(level, pos.relative(direction))) {
				sides.add(direction);
			}
		}

		return sides;
	}

	/** Draws a block that may be moved. Neighbors with another height do not hide its faces. */
	private static void EmitAt(BlockStateModel model, Placement placement, boolean isPart, Canvas canvas) {
		BlockState state = placement.state();
		Vec3 offset = placement.offset();
		boolean isGlowing = state.getLightEmission() > 0;
		// Some renderers assume that there is no light in the space of a full block, even if it only fills one half.
		boolean isInFullBlock = isPart && canvas.main().isSolidRender();
		int light = isInFullBlock ? LightCoordsUtil.getLightCoords(canvas.view(), canvas.pos()) : 0;
		canvas.emitter().pushTransform(quad -> {
			if (placement.row() != null && !RowDrawing.Move(quad, placement.row(), placement.hiddenSides())) {
				return false;
			}

			if (placement.isTurned()) {
				Turn(quad, SmallBlocks.Support(state).getAxis());
			}

			quad.translate((float) offset.x, (float) offset.y, (float) offset.z);
			if (placement.openSides().contains(quad.cullFace())) {
				quad.cullFace(null);
			}

			if (isGlowing && !offset.equals(Vec3.ZERO)) {
				quad.ambientOcclusion(TriState.FALSE);
			}

			if (isInFullBlock) {
				quad.minLightmap(light);
			}

			if (isPart) {
				BakeTint(quad, state, canvas.view(), canvas.pos());
			}

			return true;
		});
		try {
			canvas.random().setSeed(state.getSeed(canvas.pos()));
			EmitOriginal(model, state, canvas, direction -> !placement.openSides().contains(direction) && canvas.cullTest().test(direction));
		} finally {
			canvas.emitter().popTransform();
		}
	}

	/** Turns the quad by 90 degrees around the middle of the block, in the same way as the hitbox. */
	private static void Turn(MutableQuadView quad, Direction.Axis axis) {
		boolean isAlongX = axis == Direction.Axis.X;
		for (int vertex = 0; vertex < VERTICES; vertex++) {
			float x = quad.x(vertex);
			float y = quad.y(vertex);
			float z = quad.z(vertex);
			quad.pos(vertex, isAlongX ? x : 1.0F - y, isAlongX ? z : x, isAlongX ? 1.0F - y : z);
			if (quad.hasNormal(vertex)) {
				float normalX = quad.normalX(vertex);
				float normalY = quad.normalY(vertex);
				float normalZ = quad.normalZ(vertex);
				quad.normal(vertex, isAlongX ? normalX : -normalY, isAlongX ? normalZ : normalX, isAlongX ? -normalY : normalZ);
			}
		}

		quad.cullFace(null);
		quad.nominalFace(null);
	}

	/** Colors the quad like its own block, because the renderer would use the colors of the main block. */
	private static void BakeTint(MutableQuadView quad, BlockState state, BlockAndTintGetter level, BlockPos pos) {
		if (quad.tintIndex() == NO_TINT) {
			return;
		}

		BlockTintSource source = Minecraft.getInstance().getBlockColors().getTintSource(state, quad.tintIndex());
		quad.tintIndex(NO_TINT);
		if (source != null) {
			quad.multiplyColor(ARGB.opaque(source.colorInWorld(state, level, pos)));
		}
	}

	@Override
	public void emitQuads(
		QuadEmitter emitter, BlockAndTintGetter view, BlockPos pos, BlockState state, RandomSource random, Predicate<@Nullable Direction> cullTest
	) {
		ClientLevel level = WorldOf(view);
		if (level == null || IsPlain(level, pos, state) || IS_DRAWING_ORIGINAL.get()) {
			super.emitQuads(emitter, view, pos, state, random, cullTest);
			return;
		}

		Canvas canvas = new Canvas(emitter, view, pos, state, random, cullTest);
		if (state.getBlock() instanceof RedstoneWireBlock) {
			WireDrawing.Emit(level, state, canvas);
			return;
		}

		Vec3 randomOffset = state.getOffset(pos);
		Part main = MovedMain(level, pos, state);
		Set<Direction> openSides = SmallBlocks.CanShare(state) && main != null ? ALL_SIDES : OpenSides(level, pos, HeightOf(level, pos));
		boolean isMovedRow = main != null && main.IsRow() && RowShape.IsMoved(main.shift());
		boolean isRamp = state.getBlock() instanceof BaseRailBlock && RailHeights.IsRamp(level, pos, state);
		if (isRamp) {
			emitter.pushTransform(quad -> Bend(quad, level, pos, state));
			EmitAt(this.wrapped, new Placement(state, Vec3.ZERO, openSides), false, canvas);
			emitter.popTransform();
		} else if (isMovedRow) {
			EmitRow(level, main.WithState(state), false, canvas);
		} else {
			Vec3 offset = main == null ? Vec3.ZERO : main.Offset().subtract(randomOffset);
			EmitAt(this.wrapped, new Placement(state, offset, openSides, main != null && main.IsTurned()), false, canvas);
		}

		for (Part part : PartStorage.Cell(level, pos).Parts()) {
			if (part.IsRow()) {
				EmitRow(level, part, true, canvas);
				continue;
			}

			BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(part.state());
			EmitAt(model, new Placement(part.state(), part.Offset().subtract(randomOffset), ALL_SIDES, part.IsTurned()), true, canvas);
		}
	}

	/** Draws a fence that is not in the middle, and the pieces that lead to neighbors in the middle. */
	private static void EmitRow(ClientLevel level, Part row, boolean isPart, Canvas canvas) {
		BlockStateModelSet models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
		Vec3 height = new Vec3(0.0, row.Offset().y(), 0.0);
		Set<Direction> hiddenSides = RowDrawing.HiddenSides(level, canvas.pos(), row);
		EmitAt(models.get(row.state()), new Placement(row.state(), height, ALL_SIDES, row, hiddenSides, false), isPart, canvas);
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			if ((row.bends() & RowShape.Bit(direction)) != 0) {
				RowShape.Bend bend = RowShape.BendAt(row, direction);
				canvas.emitter().pushTransform(quad -> RowDrawing.Cut(quad, bend, height));
				try {
					EmitAt(models.get(bend.state()), new Placement(bend.state(), Vec3.ZERO, ALL_SIDES), isPart, canvas);
				} finally {
					canvas.emitter().popTransform();
				}
			}
		}
	}

	/** Whether neither the block nor its neighbors have any data that matters here. This is the case for almost all blocks. */
	private static boolean IsPlain(ClientLevel level, BlockPos pos, BlockState state) {
		if (state.getBlock() instanceof RedstoneWireBlock) {
			return WireSteps.IsPlain(level, pos, state);
		}

		if (!PartStorage.Cell(level, pos).IsEmpty()) {
			return false;
		}

		if (state.getBlock() instanceof BaseRailBlock) {
			return !RailHeights.IsRamp(level, pos, state);
		}

		for (Direction direction : Direction.values()) {
			if (HeightOf(level, pos.relative(direction)) != 0 || direction.getAxis().isVertical() && IsMovedRow(level, pos.relative(direction))) {
				return false;
			}
		}

		return true;
	}

	/** Bends a rail, so its ends meet the neighboring rails. */
	private static boolean Bend(MutableQuadView quad, ClientLevel level, BlockPos pos, BlockState state) {
		for (int vertex = 0; vertex < VERTICES; vertex++) {
			double height = RailHeights.Correction(level, pos, state, pos.getX() + quad.x(vertex), pos.getZ() + quad.z(vertex));
			quad.pos(vertex, quad.x(vertex), quad.y(vertex) + (float) height, quad.z(vertex));
		}

		return true;
	}

	@Override
	public @Nullable Object createGeometryKey(BlockAndTintGetter view, BlockPos pos, BlockState state, RandomSource random) {
		ClientLevel level = WorldOf(view);
		return level == null || IsPlain(level, pos, state) ? super.createGeometryKey(view, pos, state, random) : null;
	}

	/**
	 * The place of a block.
	 *
	 * @param openSides the sides on which its neighbors do not hide it
	 * @param row the fence whose arms have to be adjusted, or null
	 * @param hiddenSides the sides of the fence that are never visible
	 * @param isTurned whether the block is turned by 90 degrees around the direction to its support
	 */
	private record Placement(
		BlockState state, Vec3 offset, Set<Direction> openSides, @Nullable Part row, Set<Direction> hiddenSides, boolean isTurned
	) {
		/** Creates the place of a block that is no fence. */
		private Placement(BlockState state, Vec3 offset, Set<Direction> openSides) {
			this(state, offset, openSides, false);
		}

		/** Creates the place of a block that is no fence but may be turned. */
		private Placement(BlockState state, Vec3 offset, Set<Direction> openSides, boolean isTurned) {
			this(state, offset, openSides, null, Set.of(), isTurned);
		}
	}
}
