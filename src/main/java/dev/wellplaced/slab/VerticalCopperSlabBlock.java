package dev.wellplaced.slab;

import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.WeatheringCopper;

/** A vertical slab that other copper blocks recognize as copper. */
final class VerticalCopperSlabBlock extends VerticalSlabBlock implements WeatheringCopper {
	/** Creates the upright form of a copper slab. */
	VerticalCopperSlabBlock(SlabBlock slab, BlockBehaviour.Properties properties) {
		super(slab, properties);
	}

	@Override
	public WeatheringCopper.WeatherState getAge() {
		return ((WeatheringCopper) this.Slab()).getAge();
	}
}
