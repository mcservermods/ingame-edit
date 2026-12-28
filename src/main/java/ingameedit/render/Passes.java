package ingameedit.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import ingameedit.Frame;
import ingameedit.InGameEdit;
import org.lwjgl.system.MemoryStack;

import java.util.OptionalDouble;
import java.util.OptionalInt;

/** Everything that talks to the graphics card. Draws into an offscreen scene and then onto the game's screen. */
public final class Passes implements AutoCloseable {
	private static final int NEAR_HEIGHT = 256;
	private static final int WIDE_HEIGHT = 96;
	private static final int FX_SIZE = 9 * 16;

	private static final RenderPipeline CAPTURE = fullscreen("capture", false, "InSampler");
	private static final RenderPipeline CLIP = fullscreen("clip", true, "FrameA", "FrameB");
	private static final RenderPipeline BRIGHT = fullscreen("bright", true, "InSampler");
	private static final RenderPipeline BLUR = fullscreen("blur", true, "InSampler");
	private static final RenderPipeline FINISH = fullscreen("finish", true, "InSampler", "NearSampler", "WideSampler");
	private static final RenderPipeline MESH = RenderPipeline.builder()
		.withLocation(InGameEdit.id("pipeline/mesh"))
		.withVertexShader(InGameEdit.id("core/mesh"))
		.withFragmentShader(InGameEdit.id("core/mesh"))
		.withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES)
		.withBlend(BlendFunction.TRANSLUCENT)
		.withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
		.withDepthWrite(true)
		.withCull(false)
		.build();

	private TextureTarget scene;
	/**
	 * The finished picture. It is not drawn straight onto the screen, because the game remembers which depth textures were
	 * used with the screen, and would mix up those of an earlier edit with the current one.
	 */
	private TextureTarget output;
	private TextureTarget near;
	private TextureTarget nearTemp;
	private TextureTarget wide;
	private TextureTarget wideTemp;
	private GpuBuffer uniforms;

	private static RenderPipeline fullscreen(String name, boolean usesFx, String... samplers) {
		RenderPipeline.Builder builder = RenderPipeline.builder()
			.withLocation(InGameEdit.id("pipeline/" + name))
			.withVertexShader("core/screenquad")
			.withFragmentShader(InGameEdit.id("core/" + name))
			.withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES)
			.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
			.withDepthWrite(false)
			.withCull(false)
			.withoutBlend();
		for (String sampler : samplers) {
			builder.withSampler(sampler);
		}
		if (usesFx) {
			builder.withUniform("Fx", UniformType.UNIFORM_BUFFER);
		}
		return builder.build();
	}

	private static GpuSampler linear() {
		return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
	}

	/** Copies the screen into a (smaller) recorded frame. */
	public static void capture(GpuTextureView from, GpuTextureView to) {
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
			.createRenderPass(() -> "In-game edit capture", to, OptionalInt.empty())) {
			pass.setPipeline(CAPTURE);
			pass.bindTexture("InSampler", from, linear());
			pass.draw(0, 3);
		}
	}

	/** Prepares the offscreen scene for a new picture. */
	public void begin(int width, int height, int background) {
		if (scene == null || scene.width != width || scene.height != height) {
			close();
			double aspect = width / (double) height;
			scene = new TextureTarget("In-game edit scene", width, height, true);
			output = new TextureTarget("In-game edit output", width, height, false);
			near = new TextureTarget("In-game edit near glow", size(NEAR_HEIGHT, aspect), NEAR_HEIGHT, false);
			nearTemp = new TextureTarget("In-game edit near glow 2", size(NEAR_HEIGHT, aspect), NEAR_HEIGHT, false);
			wide = new TextureTarget("In-game edit wide glow", size(WIDE_HEIGHT, aspect), WIDE_HEIGHT, false);
			wideTemp = new TextureTarget("In-game edit wide glow 2", size(WIDE_HEIGHT, aspect), WIDE_HEIGHT, false);
		}
		RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
			scene.getColorTexture(), background, scene.getDepthTexture(), 1.0);
	}

	private static int size(int height, double aspect) {
		return Math.max(1, (int) Math.round(height * aspect));
	}

	public void clip(Frame a, Frame b, Fx fx) {
		GpuBufferSlice slice = writeUniforms(fx);
		try (RenderPass pass = pass("clip", scene.getColorTextureView())) {
			pass.setPipeline(CLIP);
			pass.setUniform("Fx", slice);
			pass.bindTexture("FrameA", a.view, linear());
			pass.bindTexture("FrameB", b.view, linear());
			pass.draw(0, 3);
		}
	}

	/** A mesh on the graphics card that can be drawn more than once. */
	public record Mesh(GpuBuffer vertices, int count) implements AutoCloseable {
		@Override
		public void close() {
			if (vertices != null) {
				vertices.close();
			}
		}
	}

	/** The caller still has to close the builder. */
	public static Mesh upload(MeshBuilder builder) {
		try (MeshData mesh = builder.build()) {
			return mesh == null ? new Mesh(null, 0) : new Mesh(RenderSystem.getDevice().createBuffer(
				() -> "In-game edit mesh", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer()), mesh.drawState().vertexCount());
		}
	}

	/** Draws into the scene, where the mesh glows and gets darker corners like everything else. */
	public void drawInScene(Mesh mesh) {
		draw(mesh, scene.getColorTextureView());
	}

	/** Draws over the finished picture, but still behind closer parts of the scene. */
	public void drawOnTop(Mesh mesh) {
		draw(mesh, output.getColorTextureView());
	}

	/** Shows the finished picture. The screen has to have the size given to {@link #begin}. */
	public void present(GpuTextureView screen) {
		RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(output.getColorTexture(), screen.texture(),
			0, 0, 0, 0, 0, output.width, output.height);
	}

	private void draw(Mesh mesh, GpuTextureView to) {
		if (mesh.count == 0) {
			return;
		}
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "In-game edit mesh",
			to, OptionalInt.empty(), scene.getDepthTextureView(), OptionalDouble.empty())) {
			pass.setPipeline(MESH);
			pass.setVertexBuffer(0, mesh.vertices);
			pass.draw(0, mesh.count);
		}
	}

	/** Adds glow, vignette, flash and fade. */
	public void finish(Fx fx) {
		if (fx.nearGlow > 0 || fx.wideGlow > 0) {
			copy(BRIGHT, scene, near, fx, 1f / scene.width, 1f / scene.height);
			copy(BLUR, near, nearTemp, fx, 1f / near.width, 0);
			copy(BLUR, nearTemp, near, fx, 0, 1f / near.height);
			float threshold = fx.glowThreshold;
			fx.glowThreshold = 0;
			copy(BRIGHT, near, wide, fx, 1f / near.width, 1f / near.height);
			fx.glowThreshold = threshold;
			copy(BLUR, wide, wideTemp, fx, 1f / wide.width, 0);
			copy(BLUR, wideTemp, wide, fx, 0, 1f / wide.height);
		}
		GpuBufferSlice slice = writeUniforms(fx);
		try (RenderPass pass = pass("finish", output.getColorTextureView())) {
			pass.setPipeline(FINISH);
			pass.setUniform("Fx", slice);
			pass.bindTexture("InSampler", scene.getColorTextureView(), linear());
			pass.bindTexture("NearSampler", near.getColorTextureView(), linear());
			pass.bindTexture("WideSampler", wide.getColorTextureView(), linear());
			pass.draw(0, 3);
		}
	}

	private void copy(RenderPipeline pipeline, TextureTarget from, TextureTarget to, Fx fx, float stepX, float stepY) {
		fx.stepX = stepX;
		fx.stepY = stepY;
		GpuBufferSlice slice = writeUniforms(fx);
		try (RenderPass pass = pass("glow", to.getColorTextureView())) {
			pass.setPipeline(pipeline);
			pass.setUniform("Fx", slice);
			pass.bindTexture("InSampler", from.getColorTextureView(), linear());
			pass.draw(0, 3);
		}
	}

	private static RenderPass pass(String name, GpuTextureView to) {
		return RenderSystem.getDevice().createCommandEncoder()
			.createRenderPass(() -> "In-game edit " + name, to, OptionalInt.empty());
	}

	private GpuBufferSlice writeUniforms(Fx fx) {
		if (uniforms == null) {
			uniforms = RenderSystem.getDevice().createBuffer(() -> "In-game edit uniforms",
				GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, FX_SIZE);
		}
		GpuBufferSlice slice = uniforms.slice();
		try (MemoryStack stack = MemoryStack.stackPush()) {
			RenderSystem.getDevice().createCommandEncoder().writeToBuffer(slice, Std140Builder.onStack(stack, FX_SIZE)
				.putVec4(fx.frameBlend, fx.zoom, fx.rotation, fx.mirror ? -1 : 1)
				.putVec4(fx.shiftX, fx.shiftY, fx.outAspect, fx.inAspect)
				.putVec4(fx.blurX, fx.blurY, fx.radialBlur, fx.chroma)
				.putVec4(fx.saturation, fx.contrast, fx.brightness, fx.invert)
				.putVec4((fx.tint >> 16 & 255) / 255f, (fx.tint >> 8 & 255) / 255f, (fx.tint & 255) / 255f, fx.tintAmount)
				.putVec4(fx.fisheye, fx.vignette, fx.flash, fx.fade)
				.putVec4(fx.nearGlow, fx.wideGlow, fx.glowThreshold, fx.time)
				.putVec4(fx.stepX, fx.stepY, fx.grain, 0)
				.putVec4(fx.pixels, fx.bars, fx.scanlines, fx.split)
				.get());
		}
		return slice;
	}

	@Override
	public void close() {
		for (TextureTarget target : new TextureTarget[] {scene, output, near, nearTemp, wide, wideTemp}) {
			if (target != null) {
				target.destroyBuffers();
			}
		}
		scene = output = near = nearTemp = wide = wideTemp = null;
		if (uniforms != null) {
			uniforms.close();
			uniforms = null;
		}
	}
}