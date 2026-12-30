package ingameedit.render;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import ingameedit.Frame;
import ingameedit.InGameEdit;
import net.minecraft.client.renderer.RenderPassLayouts;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

import java.util.Optional;
import java.util.OptionalDouble;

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
		.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
		.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
		.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
		.withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, true))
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
		BindGroupLayout.Builder inputs = BindGroupLayout.builder();
		for (String sampler : samplers) {
			inputs.withUniform(sampler, UniformType.COMBINED_IMAGE_SAMPLER);
		}
		if (usesFx) {
			inputs.withUniform("Fx", UniformType.UNIFORM_BUFFER);
		}
		return RenderPipeline.builder()
			.withLocation(InGameEdit.id("pipeline/" + name))
			.withVertexShader("core/screentriangle")
			.withFragmentShader(InGameEdit.id("core/" + name))
			.withBindGroupLayout(inputs.build())
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
			.withColorTargetState(ColorTargetState.DEFAULT)
			.withCull(false)
			.build();
	}

	private static void usePipeline(RenderPass pass, RenderPipeline pipeline) {
		pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
	}

	private static GpuSampler linear() {
		return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
	}

	/** Copies the screen into a (smaller) recorded frame. */
	public static void capture(GpuTextureView from, GpuTextureView to) {
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
			.createRenderPass(() -> "In-game edit capture", RenderPassLayouts.COLOR_ONLY, to, Optional.empty())) {
			usePipeline(pass, CAPTURE);
			pass.setUniform("InSampler", from, linear());
			pass.draw(3, 1, 0, 0);
		}
	}

	/** Prepares the offscreen scene for a new picture. */
	public void begin(int width, int height, int background) {
		if (scene == null || scene.width != width || scene.height != height) {
			close();
			double aspect = width / (double) height;
			scene = new TextureTarget("In-game edit scene", width, height, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
			output = target("In-game edit output", width, height);
			near = target("In-game edit near glow", size(NEAR_HEIGHT, aspect), NEAR_HEIGHT);
			nearTemp = target("In-game edit near glow 2", size(NEAR_HEIGHT, aspect), NEAR_HEIGHT);
			wide = target("In-game edit wide glow", size(WIDE_HEIGHT, aspect), WIDE_HEIGHT);
			wideTemp = target("In-game edit wide glow 2", size(WIDE_HEIGHT, aspect), WIDE_HEIGHT);
		}
		RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
			scene.getColorTexture(), new Vector4f((background >> 16 & 255) / 255f, (background >> 8 & 255) / 255f,
				(background & 255) / 255f, (background >>> 24) / 255f), scene.getDepthTexture(), 1.0);
	}

	private static TextureTarget target(String name, int width, int height) {
		return new TextureTarget(name, width, height, GpuFormat.RGBA8_UNORM, null);
	}

	private static int size(int height, double aspect) {
		return Math.max(1, (int) Math.round(height * aspect));
	}

	public void clip(Frame a, Frame b, Fx fx) {
		GpuBufferSlice slice = writeUniforms(fx);
		try (RenderPass pass = pass("clip", scene.getColorTextureView())) {
			usePipeline(pass, CLIP);
			pass.setUniform("Fx", slice);
			pass.setUniform("FrameA", a.view, linear());
			pass.setUniform("FrameB", b.view, linear());
			pass.draw(3, 1, 0, 0);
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
			RenderPassLayouts.COLOR_DEPTH, to, Optional.empty(), scene.getDepthTextureView(), OptionalDouble.empty())) {
			usePipeline(pass, MESH);
			pass.setVertexBuffer(0, mesh.vertices.slice());
			pass.draw(mesh.count, 1, 0, 0);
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
			usePipeline(pass, FINISH);
			pass.setUniform("Fx", slice);
			pass.setUniform("InSampler", scene.getColorTextureView(), linear());
			pass.setUniform("NearSampler", near.getColorTextureView(), linear());
			pass.setUniform("WideSampler", wide.getColorTextureView(), linear());
			pass.draw(3, 1, 0, 0);
		}
	}

	private void copy(RenderPipeline pipeline, TextureTarget from, TextureTarget to, Fx fx, float stepX, float stepY) {
		fx.stepX = stepX;
		fx.stepY = stepY;
		GpuBufferSlice slice = writeUniforms(fx);
		try (RenderPass pass = pass("glow", to.getColorTextureView())) {
			usePipeline(pass, pipeline);
			pass.setUniform("Fx", slice);
			pass.setUniform("InSampler", from.getColorTextureView(), linear());
			pass.draw(3, 1, 0, 0);
		}
	}

	private static RenderPass pass(String name, GpuTextureView to) {
		return RenderSystem.getDevice().createCommandEncoder()
			.createRenderPass(() -> "In-game edit " + name, RenderPassLayouts.COLOR_ONLY, to, Optional.empty());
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