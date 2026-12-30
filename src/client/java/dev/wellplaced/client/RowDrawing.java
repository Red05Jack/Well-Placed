package dev.wellplaced.client;

import dev.wellplaced.part.Part;
import dev.wellplaced.part.Rows;
import dev.wellplaced.part.RowShape;
import java.util.EnumSet;
import java.util.Set;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Moves the quads of fences that are not in the middle of their block space. */
final class RowDrawing {
	private static final int VERTICES = 4;
	private static final float TOLERANCE = 1.0E-4F;

	private RowDrawing() {
	}

	/** Returns the sides on which an equal block in line with the row continues it, for example glass panes. */
	static Set<Direction> HiddenSides(ClientLevel level, BlockPos pos, Part row) {
		Set<Direction> sides = EnumSet.noneOf(Direction.class);
		for (Direction direction : Direction.values()) {
			boolean isHidden = Rows.At(level, pos.relative(direction)).stream().anyMatch(other ->
				row.IsAlignedWith(other.shift(), direction.getAxis())
					&& row.state().skipRendering(other.state(), direction)
			);
			if (isHidden) {
				sides.add(direction);
			}
		}

		return sides;
	}

	/** Moves the post and adjusts the arms. Returns false for faces that are never visible. */
	static boolean Move(MutableQuadView quad, Part row, Set<Direction> hiddenSides) {
		if (hiddenSides.contains(quad.cullFace())) {
			return false;
		}

		MoveAlong(quad, row, Direction.Axis.X);
		MoveAlong(quad, row, Direction.Axis.Z);
		return true;
	}

	/** Cuts the piece out of a whole arm and moves it to the border. */
	static boolean Cut(MutableQuadView quad, RowShape.Bend bend, Vec3 height) {
		if (!QuadClipper.Keep(quad, bend.axis(), (float) bend.limit(), bend.keepsLower())) {
			return false;
		}

		quad.translate((float) bend.move().x(), (float) (bend.move().y() + height.y()), (float) bend.move().z());
		return true;
	}

	/** Moves all vertices along one axis. The texture of an arm that becomes longer continues instead of being stretched. */
	private static void MoveAlong(MutableQuadView quad, Part row, Direction.Axis axis) {
		float[] start = new float[VERTICES];
		float[] distance = new float[VERTICES];
		float[][] texture = new float[VERTICES][];
		int fixed = 0;
		for (int vertex = 0; vertex < VERTICES; vertex++) {
			start[vertex] = quad.posByIndex(vertex, axis.ordinal());
			distance[vertex] = (float) RowShape.Map(row, axis, start[vertex]) - start[vertex];
			texture[vertex] = new float[] {quad.u(vertex), quad.v(vertex)};
			fixed = Math.abs(distance[vertex]) < Math.abs(distance[fixed]) ? vertex : fixed;
		}

		for (int vertex = 0; vertex < VERTICES; vertex++) {
			float moved = start[vertex] + distance[vertex];
			quad.pos(vertex, axis == Direction.Axis.X ? moved : quad.x(vertex), quad.y(vertex), axis == Direction.Axis.Z ? moved : quad.z(vertex));
			int next = (vertex + 1) % VERTICES;
			int across = Math.abs(start[next] - start[vertex]) > TOLERANCE ? next : (vertex + VERTICES - 1) % VERTICES;
			float length = start[across] - start[vertex];
			if (Math.abs(length) > TOLERANCE) {
				float share = (distance[vertex] - distance[fixed]) / length;
				quad.uv(
					vertex,
					texture[vertex][0] + (texture[across][0] - texture[vertex][0]) * share,
					texture[vertex][1] + (texture[across][1] - texture[vertex][1]) * share
				);
			}
		}
	}
}
