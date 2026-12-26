package ingameedit;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Empty screen that takes the controls and pauses singleplayer while the edit plays. Escape closes it. */
public final class EditScreen extends Screen {
	private final Edit edit;

	EditScreen(Edit edit) {
		super(Component.translatable("ingameedit.title"));
		this.edit = edit;
	}

	public Edit edit() {
		return edit;
	}

	@Override
	public void added() {
		super.added();
		minecraft.getMusicManager().stopPlaying();
		edit.start();
	}

	@Override
	protected void init() {
		GLFW.glfwSetInputMode(minecraft.getWindow().handle(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_HIDDEN);
	}

	@Override
	public void tick() {
		if (edit.finished()) {
			onClose();
		}
	}

	@Override
	public void removed() {
		GLFW.glfwSetInputMode(minecraft.getWindow().handle(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
		edit.close();
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
	}
}