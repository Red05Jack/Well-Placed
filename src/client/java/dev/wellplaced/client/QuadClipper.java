package dev.wellplaced.client;

import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;

/** Cuts pieces off quads together with their texture. */
final class QuadClipper {
	private static final int VERTICES = 4;
	private static final float TOLERANCE = 1.0E-4F;

	private QuadClipper() {
	}

	/**
	 * Keeps the part of the quad on one side of a limit. Returns false if nothing remains.
	 *
	 * @param keepsLower whether the side with the lower coordinates remains
	 */
	static boolean Keep(MutableQuadView quad, Direction.Axis axis, float limit, boolean keepsLower) {
		float[] excess = new float[VERTICES];
		float smallest = Float.MAX_VALUE;
		float largest = -Float.MAX_VALUE;
		for (int vertex = 0; vertex < VERTICES; vertex++) {
			float position = quad.posByIndex(vertex, axis.ordinal());
			excess[vertex] = keepsLower ? position - limit : limit - position;
			smallest = Math.min(smallest, excess[vertex]);
			largest = Math.max(largest, excess[vertex]);
		}

		if (largest > TOLERANCE && smallest >= -TOLERANCE) {
			return false;
		}

		if (largest > TOLERANCE) {
			Shorten(quad, excess);
		}

		return true;
	}

	/** Whether all vertices have the same coordinate on the axis. */
	static boolean IsFlat(MutableQuadView quad, Direction.Axis axis) {
		float first = quad.posByIndex(0, axis.ordinal());
		for (int vertex = 1; vertex < VERTICES; vertex++) {
			if (Math.abs(quad.posByIndex(vertex, axis.ordinal()) - first) > TOLERANCE) {
				return false;
			}
		}

		return true;
	}

	/** Pulls the vertices beyond the limit back to it along the edges of the quad. */
	private static void Shorten(MutableQuadView quad, float[] excess) {
		float[][] original = new float[VERTICES][];
		for (int vertex = 0; vertex < VERTICES; vertex++) {
			original[vertex] = new float[] {quad.x(vertex), quad.y(vertex), quad.z(vertex), quad.u(vertex), quad.v(vertex)};
		}

		for (int vertex = 0; vertex < VERTICES; vertex++) {
			int next = (vertex + 1) % VERTICES;
			int previous = (vertex + VERTICES - 1) % VERTICES;
			int inner = excess[next] < excess[previous] ? next : previous;
			if (excess[vertex] <= 0.0F || excess[inner] >= 0.0F) {
				continue;
			}

			float share = excess[vertex] / (excess[vertex] - excess[inner]);
			float[] from = original[vertex];
			float[] to = original[inner];
			quad.pos(vertex, Mth.lerp(share, from[0], to[0]), Mth.lerp(share, from[1], to[1]), Mth.lerp(share, from[2], to[2]));
			quad.uv(vertex, Mth.lerp(share, from[3], to[3]), Mth.lerp(share, from[4], to[4]));
		}
	}
}
