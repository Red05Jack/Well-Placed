package dev.wellplaced.part;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.stream.Stream;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.Vec3;

/**
 * An additional block that shares a block space with the main block.
 *
 * @param octants the octants that are reserved for the part, or 0 for a main block that has no fixed place yet
 * @param support the direction to the surface that carries the part
 * @param shift the distance from the normal position of the block in sixteenths of a block
 * @param bends the horizontal directions in which a fence bends to a neighbor in the middle, as a mask of {@link RowShape#Bit}, or
 *     {@link #TURNED} for a lever that lies across a wall
 */
public record Part(int octants, Direction support, Vec3i shift, BlockState state, int bends) {
	/** Marks a lever on a wall that is turned by 90 degrees, which no state of the game can express. */
	public static final int TURNED = 1;

	private static final double TOLERANCE = 1.0E-6;

	public static final Codec<Part> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Codec.intRange(0, Octants.ALL).fieldOf("octants").forGetter(Part::octants),
		Direction.CODEC.fieldOf("support").forGetter(Part::support),
		Vec3i.CODEC.fieldOf("shift").forGetter(Part::shift),
		BlockState.CODEC.fieldOf("state").forGetter(Part::state),
		Codec.INT.optionalFieldOf("bends", 0).forGetter(Part::bends)
	).apply(instance, Part::new));

	/** A shift is never longer than two blocks, so each axis fits into a byte. */
	static final StreamCodec<ByteBuf, Vec3i> SHIFT_STREAM_CODEC = StreamCodec.of(
		(buffer, shift) -> buffer.writeByte(shift.getX()).writeByte(shift.getY()).writeByte(shift.getZ()),
		buffer -> new Vec3i(buffer.readByte(), buffer.readByte(), buffer.readByte())
	);
	public static final StreamCodec<RegistryFriendlyByteBuf, Part> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, Part::octants,
		Direction.STREAM_CODEC, Part::support,
		SHIFT_STREAM_CODEC, Part::shift,
		Block.BLOCK_STATE_REGISTRY_STREAM_CODEC, Part::state,
		ByteBufCodecs.VAR_INT, Part::bends,
		Part::new
	);

	/** Creates a block without bends. */
	public Part(int octants, Direction support, Vec3i shift, BlockState state) {
		this(octants, support, shift, state, 0);
	}

	/** Identifies the part within its block space, because no octant belongs to two parts. Fences keep it when their connections change. */
	public int Slot() {
		return this.IsRow() ? RowShape.PostOctant(this.shift) : Integer.numberOfTrailingZeros(this.octants);
	}

	/** Whether the block is a fence or something similar. */
	public boolean IsRow() {
		return SmallBlocks.IsRow(this.state.getBlock());
	}

	/** Whether the block is turned by 90 degrees around the direction to its support. */
	public boolean IsTurned() {
		return !this.IsRow() && this.bends == TURNED;
	}

	/** Returns the distance from the normal position in blocks. */
	public Vec3 Offset() {
		return Vec3.atLowerCornerOf(this.shift).scale(1.0 / 16.0);
	}

	/** The original hitbox at the position of the part. */
	public VoxelShape Outline() {
		return this.IsRow() ? RowShape.Outline(this) : SmallBlocks.Outline(this.state, this.IsTurned()).move(this.Offset());
	}

	/** The original collision at the position of the part. */
	public VoxelShape Collision() {
		return this.IsRow() ? RowShape.Collision(this) : SmallBlocks.Collision(this.state).move(this.Offset());
	}

	/** Returns the box around the hitbox. */
	public AABB Bounds() {
		return this.Outline().bounds();
	}

	/** Whether the hitbox touches the border of the block space in the direction. */
	public boolean Reaches(Direction direction) {
		AABB bounds = this.Bounds();
		return direction.getAxisDirection() == Direction.AxisDirection.POSITIVE
			? bounds.max(direction.getAxis()) >= 1.0 - TOLERANCE
			: bounds.min(direction.getAxis()) <= TOLERANCE;
	}

	/**
	 * Whether another block can continue the block in the direction. Unlike the border of the block space, the end of a block moves with it,
	 * for example half a block up on a slab.
	 */
	public boolean EndsAt(Direction direction) {
		return this.WithShift(this.shift.relative(direction.getAxis(), -this.shift.get(direction.getAxis()))).Reaches(direction);
	}

	/** Whether the hitbox reaches from one border of the block space to the other one. */
	public boolean Spans(Direction.Axis axis) {
		return this.Reaches(axis.getPositive()) && this.Reaches(axis.getNegative());
	}

	/** Whether the part has the given shift, apart from the axis. */
	public boolean IsAlignedWith(Vec3i otherShift, Direction.Axis axis) {
		return Stream.of(Direction.Axis.values()).allMatch(other -> other == axis || this.shift.get(other) == otherShift.get(other));
	}

	/** Returns a copy with another state at the same place. */
	public Part WithState(BlockState newState) {
		return new Part(this.OctantsFor(this.shift, newState), this.support, this.shift, newState, this.bends);
	}

	/** Returns a copy at another place. */
	public Part WithShift(Vec3i newShift) {
		return new Part(this.OctantsFor(newShift, this.state), this.support, newShift, this.state, this.bends);
	}

	/** Returns a copy with other connections. */
	public Part WithLinks(BlockState newState, int newBends) {
		return new Part(this.OctantsFor(this.shift, newState), this.support, this.shift, newState, newBends);
	}

	/** The space of a fence depends on its connections. */
	private int OctantsFor(Vec3i newShift, BlockState newState) {
		return this.octants != 0 && SmallBlocks.IsRow(newState.getBlock()) ? RowShape.Octants(newState, newShift) : this.octants;
	}
}
