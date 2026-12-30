package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.wellplaced.part.MainBlockEvents;
import dev.wellplaced.part.Part;
import dev.wellplaced.part.PartFocus;
import dev.wellplaced.part.PartSlots;
import dev.wellplaced.part.PartStorage;
import dev.wellplaced.part.Rows;
import dev.wellplaced.part.Seat;
import dev.wellplaced.part.SmallBlocks;
import dev.wellplaced.part.Spaces;
import dev.wellplaced.part.Stacks;
import dev.wellplaced.part.WireSteps;
import java.util.function.BiConsumer;
import java.util.function.ToIntFunction;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Lets shapes, signals, events, and ticks of one block space include the main block and all parts. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateBaseMixin {
	@Shadow
	protected abstract BlockState asState();

	@ModifyReturnValue(
		method = "getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
		at = @At("RETURN")
	)
	private VoxelShape wellplaced$moveOutline(VoxelShape original, BlockGetter getter, BlockPos pos, CollisionContext context) {
		if (!(getter instanceof Level level)) {
			return original;
		}

		PartFocus focus = PartFocus.At(level, pos);
		if (focus != null && focus.Concerns(this.asState())) {
			Part part = focus.PartFor(this.asState());
			return part == null ? SmallBlocks.Outline(this.asState()) : part.Outline();
		}

		if (this.asState().is(Blocks.REDSTONE_WIRE) && !WireSteps.IsPlain(level, pos, this.asState())) {
			return WireSteps.Outline(level, pos, this.asState());
		}

		Part main = this.wellplaced$movedMain(level, pos);
		return main == null ? original : main.Outline();
	}

	@ModifyReturnValue(
		method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
		at = @At("RETURN")
	)
	private VoxelShape wellplaced$addPartCollision(VoxelShape original, BlockGetter getter, BlockPos pos, CollisionContext context) {
		if (!(getter instanceof Level level)) {
			return original;
		}

		// The original may already be moved, because many blocks derive it from their outline.
		PartFocus focus = PartFocus.At(level, pos);
		if (focus != null && focus.Concerns(this.asState())) {
			Part part = focus.PartFor(this.asState());
			return part == null ? SmallBlocks.Collision(this.asState()) : part.Collision();
		}

		// Moving blocks already have the shape of their data.
		if (PartStorage.Map(level, pos).IsEmpty() && Seat.Active(level) == null || this.asState().is(Blocks.MOVING_PISTON)) {
			return original;
		}

		Part main = this.wellplaced$movedMain(level, pos);
		VoxelShape own = main == null ? original : main.Collision();
		VoxelShape others = Shapes.or(PartStorage.Cell(level, pos).Collision(), Spaces.Protruding(level, pos, true));
		return others.isEmpty() ? own : Shapes.or(own, others);
	}

	/** Fences only connect to the fences that are in line with them. */
	@WrapMethod(method = "updateShape")
	private BlockState wellplaced$connectRows(
		LevelReader reader, ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random,
		Operation<BlockState> original
	) {
		boolean isRow = direction.getAxis().isHorizontal() && SmallBlocks.IsRow(this.asState().getBlock());
		if (!isRow || !(reader instanceof Level level) || PartStorage.Cell(level, pos).IsEmpty() && PartStorage.Cell(level, neighborPos).IsEmpty()) {
			return original.call(reader, ticks, pos, direction, neighborPos, neighbor, random);
		}

		PartFocus focus = PartFocus.At(level, pos);
		boolean isPart = focus != null && focus.Concerns(this.asState()) && focus.Slot() != PartSlots.NONE;
		Part row = isPart ? focus.PartFor(this.asState()) : Rows.MainAs(level, pos, this.asState());
		return Rows.Connect(level, pos, Rows.SettingOf(level, pos, row), direction, shown ->
			original.call(reader, ticks, pos, direction, neighborPos, shown, random), neighbor
		).state();
	}

	/** Checks the support of a moved block against the block that really carries it. */
	@WrapMethod(method = "canSurvive")
	private boolean wellplaced$surviveOnCarrier(LevelReader reader, BlockPos pos, Operation<Boolean> original) {
		if (!(reader instanceof Level level)) {
			return original.call(reader, pos);
		}

		PartFocus focus = PartFocus.At(level, pos);
		boolean isPart = focus != null && focus.Concerns(this.asState());
		Part part = isPart ? focus.PartFor(this.asState()) : PartStorage.PlacedMain(level, pos, this.asState());
		if (part == null) {
			return !isPart && original.call(reader, pos);
		}

		if (!part.state().is(this.asState().getBlock())) {
			return original.call(reader, pos);
		}

		BlockState carrier = Stacks.SupportView(level, pos, part);
		return carrier == null
			? original.call(reader, pos)
			: PartFocus.Pretend(level, pos.relative(part.support()), carrier, () -> original.call(reader, pos));
	}

	/** Half of the space of a moved block is open, so nobody suffocates there. */
	@ModifyReturnValue(method = {"isSuffocating", "isViewBlocking"}, at = @At("RETURN"))
	private boolean wellplaced$openHalf(boolean original, BlockGetter getter, BlockPos pos) {
		return original && !(getter instanceof Level level && this.wellplaced$movedMain(level, pos) != null);
	}

	@ModifyReturnValue(method = "getSignal", at = @At("RETURN"))
	private int wellplaced$addSignal(int original, BlockGetter getter, BlockPos pos, Direction direction) {
		return this.wellplaced$strongest(original, getter, pos, state -> state.getSignal(getter, pos, direction));
	}

	@ModifyReturnValue(method = "getDirectSignal", at = @At("RETURN"))
	private int wellplaced$addDirectSignal(int original, BlockGetter getter, BlockPos pos, Direction direction) {
		return this.wellplaced$strongest(original, getter, pos, state -> state.getDirectSignal(getter, pos, direction));
	}

	@ModifyReturnValue(method = "shouldRedstoneWireConnectTo", at = @At("RETURN"))
	private boolean wellplaced$connectToParts(boolean original, BlockGetter getter, BlockPos pos, @Nullable Direction direction) {
		return original
			|| this.wellplaced$strongest(0, getter, pos, state -> state.shouldRedstoneWireConnectTo(getter, pos, direction) ? 1 : 0) > 0;
	}

	/** A moved main block looks for its support while it reacts. */
	@WrapMethod(method = "handleNeighborChanged")
	private void wellplaced$showSupport(
		Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean isMovedByPiston, Operation<Void> original
	) {
		Part main = PartFocus.At(level, pos) == null ? this.wellplaced$movedMain(level, pos) : null;
		BlockState carrier = main == null ? null : Stacks.SupportView(level, pos, main);
		if (carrier == null) {
			original.call(level, pos, block, orientation, isMovedByPiston);
			return;
		}

		PartFocus.Pretend(level, pos.relative(main.support()), carrier, () -> original.call(level, pos, block, orientation, isMovedByPiston));
	}

	@Inject(method = "handleNeighborChanged", at = @At("TAIL"))
	private void wellplaced$tellParts(
		Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean isMovedByPiston, CallbackInfo ci
	) {
		if (level instanceof ServerLevel && PartFocus.At(level, pos) == null) {
			PartFocus.ForEach(level, pos, PartStorage.Cell(level, pos).Parts(), state ->
				state.handleNeighborChanged(level, pos, block, orientation, isMovedByPiston)
			);
		}
	}

	@Inject(method = "entityInside", at = @At("TAIL"))
	private void wellplaced$touchParts(
		Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean isPrecise, CallbackInfo ci
	) {
		if (PartFocus.At(level, pos) != null) {
			return;
		}

		AABB entityBounds = entity.getBoundingBox().move(-pos.getX(), -pos.getY(), -pos.getZ());
		List<Part> touched = PartStorage.Cell(level, pos).Parts().stream().filter(part -> part.Bounds().intersects(entityBounds)).toList();
		PartFocus.ForEach(level, pos, touched, state -> state.entityInside(level, pos, entity, effects, isPrecise));
	}

	@WrapMethod(method = "onProjectileHit")
	private void wellplaced$hitPart(Level level, BlockState state, BlockHitResult hit, Projectile projectile, Operation<Void> original) {
		BlockPos pos = hit.getBlockPos();
		int slot = PartFocus.At(level, pos) == null ? PartSlots.PartSlotAt(level, hit) : PartSlots.NONE;
		if (slot == PartSlots.NONE) {
			original.call(level, state, hit, projectile);
			return;
		}

		BlockState part = PartStorage.State(level, pos, slot);
		PartFocus.Run(level, pos, slot, () -> part.onProjectileHit(level, part, hit, projectile));
	}

	/** The parts come first, because they would take over the place of a destroyed main block. */
	@Inject(method = "onExplosionHit", at = @At("HEAD"))
	private void wellplaced$blastParts(
		ServerLevel level, BlockPos pos, Explosion explosion, BiConsumer<ItemStack, BlockPos> onHit, CallbackInfo ci
	) {
		if (PartFocus.At(level, pos) == null) {
			PartFocus.ForEach(level, pos, PartStorage.Cell(level, pos).Parts(), state -> state.onExplosionHit(level, pos, explosion, onHit));
		}
	}

	@WrapMethod(method = "randomTick")
	private void wellplaced$postponeRandomTick(ServerLevel level, BlockPos pos, RandomSource random, Operation<Void> original) {
		MainBlockEvents.Postpone(level, () -> original.call(level, pos, random));
	}

	@WrapMethod(method = "tick")
	private void wellplaced$postponeTick(ServerLevel level, BlockPos pos, RandomSource random, Operation<Void> original) {
		MainBlockEvents.Postpone(level, () -> original.call(level, pos, random));
	}

	/** Returns the place of this main block if it is not at its normal position. */
	@Unique
	private @Nullable Part wellplaced$movedMain(Level level, BlockPos pos) {
		if (PartStorage.Map(level, pos).IsEmpty() && Seat.Active(level) == null) {
			return null;
		}

		Part main = PartStorage.PlacedMain(level, pos, this.asState());
		return main == null || main.shift().equals(Vec3i.ZERO) ? null : main;
	}

	/** Returns the highest value of the main block and all parts. */
	@Unique
	private int wellplaced$strongest(int original, BlockGetter getter, BlockPos pos, ToIntFunction<BlockState> signal) {
		if (!(getter instanceof Level level) || PartFocus.At(level, pos) != null) {
			return original;
		}

		int strongest = original;
		for (Part part : PartStorage.Cell(level, pos).Parts()) {
			strongest = Math.max(strongest, PartFocus.Call(level, pos, part.Slot(), () -> signal.applyAsInt(part.state())));
		}

		return strongest;
	}
}
