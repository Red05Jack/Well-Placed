package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.wellplaced.part.PartFocus;
import dev.wellplaced.part.PartSlots;
import dev.wellplaced.part.PartStorage;
import dev.wellplaced.part.PlaceTarget;
import dev.wellplaced.part.Seat;
import dev.wellplaced.part.SmallBlocks;
import dev.wellplaced.part.Spaces;
import dev.wellplaced.part.TargetContext;
import dev.wellplaced.part.WireSteps;
import dev.wellplaced.rules.Feature;
import dev.wellplaced.rules.Rules;
import dev.wellplaced.slab.FixedContext;
import dev.wellplaced.slab.VerticalPlacement;
import dev.wellplaced.slab.VerticalSlabBlock;
import dev.wellplaced.slab.VerticalSlabs;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Places blocks as parts when an open slot is clicked. */
@Mixin(BlockItem.class)
abstract class BlockItemMixin {
	@Shadow
	@Final
	private Block block;

	@Shadow
	public abstract InteractionResult place(BlockPlaceContext context);

	/** Tries all places in the shared block space. If there are none, or if the block grows in place like candles do, vanilla takes over. */
	@WrapMethod(method = "useOn")
	private InteractionResult wellplaced$placeInSlot(UseOnContext context, Operation<InteractionResult> original) {
		Level level = context.getLevel();
		List<BlockPlaceContext> choices = VerticalPlacement.Choose(context, this.block);
		if (choices != null) {
			return this.wellplaced$placeFirst(level, choices);
		}

		BlockPos pos = context.getClickedPos();
		BlockHitResult hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(), pos, context.isInside());
		List<PlaceTarget> targets = PartSlots.TargetsAt(level, hit, this.block);
		// Without sneaking, a click opens a gate.
		boolean isGate = level.getBlockState(pos).getBlock() instanceof FenceGateBlock;
		boolean isNormal = context.isSecondaryUseActive() && SmallBlocks.IsRow(this.block) && !isGate;
		if (isNormal || targets.isEmpty() || PartFocus.Call(level, pos, PartSlots.PartSlotAt(level, hit), () -> this.wellplaced$grows(context))) {
			return original.call(context);
		}

		return this.wellplaced$placeFirst(level, targets.stream().map(target -> new TargetContext(context, target)).toList());
	}

	/** Uses the first choice that works. */
	@Unique
	private InteractionResult wellplaced$placeFirst(Level level, List<? extends BlockPlaceContext> choices) {
		for (BlockPlaceContext choice : choices) {
			InteractionResult result = switch (choice) {
				case TargetContext target -> PartFocus.Place(level, target.Target(), () -> this.place(target));
				case FixedContext fixed when fixed.Height() != 0 ->
					Seat.Use(level, fixed.getClickedPos(), this.block, fixed.Height(), () -> this.place(fixed));
				default -> this.place(choice);
			};
			if (result.consumesAction()) {
				return result;
			}
		}

		return InteractionResult.FAIL;
	}

	/** Slabs that are placed upright do not choose their state themselves. */
	@WrapOperation(
		method = "getPlacementState",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/Block;getStateForPlacement(Lnet/minecraft/world/item/context/BlockPlaceContext;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private @Nullable BlockState wellplaced$placeUpright(Block placed, BlockPlaceContext context, Operation<BlockState> original) {
		if (context instanceof FixedContext fixed) {
			return fixed.State();
		}

		VerticalSlabBlock form = VerticalSlabs.FormOf(placed);
		boolean isUpright = form != null && context instanceof TargetContext target && target.Support().getAxis().isHorizontal();
		return isUpright ? form.StateOf(placed.defaultBlockState(), ((TargetContext) context).Support()) : original.call(placed, context);
	}

	/** Whether the clicked block takes in another block of the same type, for example a candle. */
	@Unique
	private boolean wellplaced$grows(UseOnContext context) {
		BlockState clicked = context.getLevel().getBlockState(context.getClickedPos());
		return clicked.is(this.block) && clicked.canBeReplaced(new BlockPlaceContext(context));
	}

	/** Places normal blocks on slabs without a gap, and keeps them out of the space that small blocks reach into. */
	@WrapMethod(method = "place")
	private InteractionResult wellplaced$placeOnSlab(BlockPlaceContext context, Operation<InteractionResult> original) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		if (context instanceof TargetContext || SmallBlocks.CanShare(this.block.defaultBlockState()) || !PartSlots.IsOpen(level.getBlockState(pos))) {
			return original.call(context);
		}

		BlockState state = context instanceof FixedContext fixed ? fixed.State() : this.block.getStateForPlacement(context);
		if (state == null) {
			return original.call(context);
		}

		int seated = Seat.Find(level, pos, state, context.getClickedFace(), context.replacingClickedOnBlock());
		Vec3i lifted = seated == 0
			? Seat.OnItem(level, pos, this.block, context.getClickedFace(), context.getClickLocation())
			: Vec3i.ZERO;
		int height = seated + lifted.getY();
		boolean isDustOnStep = state.is(Blocks.REDSTONE_WIRE) && (height != 0 || WireSteps.CarriesDust(PartStorage.MainBlock(level, pos.below())));
		if (isDustOnStep && !Rules.Of(level).IsEnabled(Feature.HALF_STEP_REDSTONE)) {
			return InteractionResult.FAIL;
		}

		VoxelShape shape = SmallBlocks.Outline(state).move(lifted.getX() / 16.0, height / 16.0, lifted.getZ() / 16.0);
		if (Shapes.joinIsNotEmpty(shape, Spaces.Protruding(level, pos, false), BooleanOp.AND)) {
			return InteractionResult.FAIL;
		}

		if (!lifted.equals(Vec3i.ZERO)) {
			return Seat.Use(level, pos, this.block, lifted, context.getClickedFace().getOpposite(), () -> original.call(context));
		}

		return height == 0 ? original.call(context) : Seat.Use(level, pos, this.block, height, () -> original.call(context));
	}
}
