package ingameedit;

import com.mojang.blaze3d.pipeline.RenderTarget;
import ingameedit.video.VideoExport;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;

/**
 * Takes the controls and pauses singleplayer while the edit plays. Afterwards it offers to save the edit as a video.
 */
public final class EditScreen extends Screen {
	public enum State {
		PLAYING, MENU, SAVING
	}

	private static final int BUTTON_WIDTH = 200;
	private static final int BUTTON_STEP = 24;

	private final Edit edit;
	private State state = State.PLAYING;
	private VideoExport export;
	private Path saved;
	private Component status = Component.empty();

	EditScreen(Edit edit) {
		super(Component.translatable("ingameedit.title"));
		this.edit = edit;
	}

	public Edit edit() {
		return edit;
	}

	public State state() {
		return state;
	}

	/** The last video saved from this screen, or null. */
	public Path saved() {
		return saved;
	}

	@Override
	public void added() {
		super.added();
		minecraft.getMusicManager().stopPlaying();
		edit.start();
	}

	@Override
	protected void init() {
		GLFW.glfwSetInputMode(minecraft.getWindow().handle(), GLFW.GLFW_CURSOR,
			state == State.PLAYING ? GLFW.GLFW_CURSOR_HIDDEN : GLFW.GLFW_CURSOR_NORMAL);
		int y = height / 2;
		if (state == State.SAVING) {
			button(CommonComponents.GUI_CANCEL, y + BUTTON_STEP, this::cancel);
		} else if (state == State.MENU) {
			if (saved == null) {
				button(Component.translatable("ingameedit.download"), y, this::save);
			} else {
				button(Component.translatable("ingameedit.show"), y, () -> Util.getPlatform().openPath(saved.getParent()));
			}
			half(Component.translatable("ingameedit.again"), 0, y + BUTTON_STEP, this::playAgain);
			half(Component.translatable("ingameedit.new_words"), 1, y + BUTTON_STEP, () -> InGameEdit.playFromMenu(minecraft, edit.style()));
			half(Component.translatable("ingameedit.change_style"), 0, y + 2 * BUTTON_STEP,
				() -> minecraft.setScreen(new StylesScreen(null)));
			half(Component.translatable("ingameedit.clips"), 1, y + 2 * BUTTON_STEP,
				() -> minecraft.setScreen(new ClipsScreen()));
			button(CommonComponents.GUI_DONE, y + 3 * BUTTON_STEP, this::onClose);
		}
	}

	private void button(Component text, int y, Runnable action) {
		addRenderableWidget(Button.builder(text, button -> action.run())
			.bounds((width - BUTTON_WIDTH) / 2, y, BUTTON_WIDTH, 20).build());
	}

	/** One of two buttons next to each other. */
	private void half(Component text, int column, int y, Runnable action) {
		int wide = (BUTTON_WIDTH - 4) / 2;
		addRenderableWidget(Button.builder(text, button -> action.run())
			.bounds((width - BUTTON_WIDTH) / 2 + column * (wide + 4), y, wide, 20).build());
	}

	private void enter(State next) {
		state = next;
		rebuildWidgets();
	}

	private void playAgain() {
		enter(State.PLAYING);
		edit.start();
	}

	private void save() {
		edit.stopMusic();
		if (!VideoExport.supported()) {
			status = Component.translatable("ingameedit.windows_only");
			enter(State.MENU);
			return;
		}
		RenderTarget screen = minecraft.getMainRenderTarget();
		saved = null;
		export = edit.export(screen.width / (double) screen.height);
		enter(State.SAVING);
	}

	private void cancel() {
		status = Component.empty();
		stopExport();
		enter(State.MENU);
	}

	/** A drive like D:\ has no name. */
	private static String folderName(Path folder) {
		return (folder.getFileName() == null ? folder : folder.getFileName()).toString();
	}

	private void stopExport() {
		if (export != null) {
			export.close();
			export = null;
		}
	}

	@Override
	public void tick() {
		if (state == State.PLAYING && edit.finished()) {
			edit.stopMusic();
			enter(State.MENU);
		} else if (state == State.SAVING && (export.result() != null || export.error() != null)) {
			saved = export.result();
			status = saved != null
				? Component.translatable("ingameedit.saved", folderName(saved.getParent()),
					saved.getFileName().toString())
				: Component.translatable("ingameedit.save_failed", String.valueOf(export.error().getMessage()));
			stopExport();
			enter(State.MENU);
		}
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == GLFW.GLFW_KEY_S && state != State.SAVING && saved == null) {
			save();
			return true;
		}
		if (event.key() == GLFW.GLFW_KEY_ESCAPE && state == State.SAVING) {
			cancel();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void removed() {
		GLFW.glfwSetInputMode(minecraft.getWindow().handle(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
		stopExport();
		edit.close();
	}

	/** Called after the game has drawn its own things. */
	public void draw(RenderTarget screen) {
		if (state == State.PLAYING) {
			edit.render(screen);
		} else if (state == State.SAVING) {
			export.step();
		}
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (state == State.PLAYING) {
			return;
		}
		super.render(graphics, mouseX, mouseY, partialTick);
		int y = height / 2;
		if (state == State.SAVING) {
			float progress = export.progress();
			graphics.drawCenteredString(font, Component.translatable("ingameedit.saving", (int) (progress * 100)),
				width / 2, y - 16, 0xFFFFFFFF);
			int left = (width - BUTTON_WIDTH) / 2;
			graphics.fill(left, y, left + BUTTON_WIDTH, y + 6, 0xFF3A3A3A);
			graphics.fill(left, y, left + Math.round(BUTTON_WIDTH * progress), y + 6, 0xFF9BFF3C);
		} else {
			var lines = font.split(status, Math.min(width - 20, 360));
			int line = y - 12 - lines.size() * (font.lineHeight + 1);
			graphics.drawCenteredString(font, Component.translatable("ingameedit.style_edit",
				Component.translatable("ingameedit.style." + edit.style().id())), width / 2, line - 20, 0xFFFFFFFF);
			for (var text : lines) {
				graphics.drawCenteredString(font, text, width / 2, line, 0xFFB8B8B8);
				line += font.lineHeight + 1;
			}
		}
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (state != State.PLAYING) {
			graphics.fill(0, 0, width, height, 0xFF101014);
		}
	}
}