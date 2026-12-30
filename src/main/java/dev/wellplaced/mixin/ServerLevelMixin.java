package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.wellplaced.part.PartFocus;
import dev.wellplaced.part.PartHolder;
import dev.wellplaced.part.PartSlots;
import dev.wellplaced.part.PartStorage;
import dev.wellplaced.part.PartTicks;
import dev.wellplaced.part.PartTicksHolder;
import dev.wellplaced.part.Seat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Gives parts their scheduled and random ticks. */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin implements PartTicksHolder {
	/** Vanilla ticks each position of a chunk section with this chance per random tick. */
	@Unique
	private static final int wellplaced$SECTION_VOLUME = 4096;

	@Unique
	private final PartTicks wellplaced$partTicks = new PartTicks();

	@Override
	public PartTicks wellplaced$partTicks() {
		return this.wellplaced$partTicks;
	}

	@WrapMethod(method = "tickBlock")
	private void wellplaced$tickParts(BlockPos pos, Block type, Operation<Void> original) {
		ServerLevel level = (ServerLevel) (Object) this;
		if (PartStorage.Cell(level, pos).Parts().isEmpty()) {
			original.call(pos, type);
		} else {
			this.wellplaced$partTicks.Tick(level, pos, type);
		}
	}

	@Inject(method = "tickChunk", at = @At("TAIL"))
	private void wellplaced$tickPartsRandomly(LevelChunk chunk, int tickSpeed, CallbackInfo ci) {
		ServerLevel level = (ServerLevel) (Object) this;
		RandomSource random = level.getRandom();
		for (BlockPos pos : ((PartHolder) chunk).wellplaced$parts().TickingPositions()) {
			PartFocus.ForEach(level, pos, PartStorage.Cell(level, pos).Parts(), state -> {
				for (int tick = 0; tick < tickSpeed; tick++) {
					if (random.nextInt(wellplaced$SECTION_VOLUME) == 0 && level.getBlockState(pos).isRandomlyTicking()) {
						level.getBlockState(pos).randomTick(level, pos, random);
					}
				}
			});
		}
	}

	/** Falling snow lies directly on a lowered block. Snow does not fall on slabs, as in the normal game. */
	@WrapMethod(method = "tickPrecipitation")
	private void wellplaced$snowOnLowered(BlockPos pos, Operation<Void> original) {
		ServerLevel level = (ServerLevel) (Object) this;
		BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, pos);
		BlockState snow = Blocks.SNOW.defaultBlockState();
		boolean isLowered = !PartSlots.IsHalf(PartStorage.MainBlock(level, top.below())) && Seat.Find(level, top, snow, Direction.UP, false) != 0;
		if (isLowered) {
			Seat.Use(level, top, Blocks.SNOW, -Seat.HALF, () -> original.call(pos));
		} else {
			original.call(pos);
		}
	}
}
