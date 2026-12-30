package dev.wellplaced.client;

import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** Everything that stays the same while one block space is drawn. */
record Canvas(
	QuadEmitter emitter, BlockAndTintGetter view, BlockPos pos, BlockState main, RandomSource random, Predicate<@Nullable Direction> cullTest
) {
}
