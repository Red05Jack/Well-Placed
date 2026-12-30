package dev.wellplaced.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.Mixin;

/** Reads the piston that a resolver belongs to. */
@Mixin(PistonStructureResolver.class)
public interface PistonStructureResolverAccess {
	@Accessor("level")
	Level wellplaced$level();

	@Accessor("pistonPos")
	BlockPos wellplaced$pistonPos();
}
