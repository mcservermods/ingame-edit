package ingameedit.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Collects 3D pictures for one frame. World space is centred on the screen: y goes from -1 to 1,
 * x from -aspect to aspect, and z points towards the viewer.
 */
public final class MeshBuilder implements AutoCloseable {
	private static final float FIELD_OF_VIEW = (float) Math.toRadians(50);
	private static final Vector3f LIGHT = new Vector3f(-0.35f, 0.65f, 0.7f).normalize();

	/** Six faces: normal, then four corners. A corner picks low (0) or high (1) on x, y and z. */
	private static final int[][] FACES = {
		{0, 0, 1, 0b001, 0b101, 0b111, 0b011},
		{0, 0, -1, 0b100, 0b000, 0b010, 0b110},
		{1, 0, 0, 0b101, 0b100, 0b110, 0b111},
		{-1, 0, 0, 0b000, 0b001, 0b011, 0b010},
		{0, 1, 0, 0b011, 0b111, 0b110, 0b010},
		{0, -1, 0, 0b000, 0b100, 0b101, 0b001},
	};

	/** Picks the colour of a face. */
	public interface Shade {
		/**
		 * @param argb  colour of the pixel
		 * @param row   0 at the top of the picture, 1 at the bottom
		 * @param front whether this is the front face
		 * @param light brightness from 0 to 1
		 */
		int color(int argb, float row, boolean front, float light);
	}

	private final Matrix4f camera;
	private final ByteBufferBuilder memory = new ByteBufferBuilder(1 << 16);
	private final BufferBuilder buffer =
		new BufferBuilder(memory, PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
	private final Vector4f[] corners = {new Vector4f(), new Vector4f(), new Vector4f(), new Vector4f()};

	/** Depth goes from 0 (near) to 1 (far), the shader adapts it to the graphics card. */
	public MeshBuilder(float aspect) {
		float distance = 1 / (float) Math.tan(FIELD_OF_VIEW / 2);
		camera = new Matrix4f().perspective(FIELD_OF_VIEW, aspect, 0.05f, 50f, true).translate(0, 0, -distance);
	}

	/** Adds a picture centred on the origin of the model matrix, where one unit is one pixel. */
	public void add(Solid solid, Matrix4f model, float thickness, Shade shade) {
		Matrix4f full = new Matrix4f(camera).mul(model);
		int[] colors = new int[6];
		float[] lights = new float[6];
		for (int f = 0; f < 6; f++) {
			Vector3f normal = model.transformDirection(new Vector3f(FACES[f][0], FACES[f][1], FACES[f][2])).normalize();
			lights[f] = 0.5f + 0.5f * Math.max(0, normal.dot(LIGHT));
		}
		for (int y = 0; y < solid.height(); y++) {
			for (int x = 0; x < solid.width(); x++) {
				if (!solid.filled(x, y)) {
					continue;
				}
				int argb = solid.argb()[y * solid.width() + x];
				float row = y / (float) Math.max(1, solid.height() - 1);
				for (int f = 0; f < 6; f++) {
					colors[f] = shade.color(argb, row, f == 0, lights[f]);
				}
				float left = x - solid.width() / 2f;
				float bottom = solid.height() / 2f - y - 1;
				for (int f = 0; f < 6; f++) {
					int[] face = FACES[f];
					// Skip faces between two filled pixels. The picture's y axis points down.
					if (face[2] == 0 && solid.filled(x + face[0], y - face[1])) {
						continue;
					}
					face(full, face, left, bottom, thickness, colors[f]);
				}
			}
		}
	}

	private void face(Matrix4f matrix, int[] face, float left, float bottom, float thickness, int color) {
		for (int i = 0; i < 4; i++) {
			int corner = face[3 + i];
			Vector4f v = corners[i].set(
				left + (corner >> 2 & 1), bottom + (corner >> 1 & 1), ((corner & 1) - 0.5f) * thickness, 1);
			matrix.transform(v);
			if (v.w < 0.06f) {
				return; // Behind the viewer.
			}
			v.div(v.w);
		}
		Vector4f a = corners[0];
		Vector4f b = corners[1];
		Vector4f c = corners[2];
		Vector4f d = corners[3];
		if ((c.x - a.x) * (d.y - b.y) - (d.x - b.x) * (c.y - a.y) <= 0) {
			return; // Faces away from the viewer.
		}
		vertex(a, color);
		vertex(b, color);
		vertex(c, color);
		vertex(a, color);
		vertex(c, color);
		vertex(d, color);
	}

	private void vertex(Vector4f v, int color) {
		buffer.addVertex(v.x, v.y, v.z).setColor(color);
	}

	/** Null if nothing is visible. Close the mesh before this builder. */
	MeshData build() {
		return buffer.build();
	}

	@Override
	public void close() {
		memory.close();
	}
}