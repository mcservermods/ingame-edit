package ingameedit.mixin;

import ingameedit.EditScreen;
import ingameedit.InGameEdit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	/** The edit covers the whole screen, so the world behind it does not need to be drawn. */
	@ModifyVariable(method = "extract", at = @At("HEAD"), argsOnly = true)
	private boolean ingameedit$skipLevel(boolean renderLevel) {
		return renderLevel && !(minecraft.gui.screen() instanceof EditScreen);
	}

	@Inject(method = "render", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel()V",
		shift = At.Shift.AFTER))
	private void ingameedit$capture(CallbackInfo ci) {
		if (minecraft.gui.screen() == null && !minecraft.isPaused()) {
			InGameEdit.recorder().capture(minecraft.gameRenderer.mainRenderTarget());
		}
	}

	@Inject(method = "render", at = @At("TAIL"))
	private void ingameedit$draw(CallbackInfo ci) {
		if (minecraft.gui.screen() instanceof EditScreen screen) {
			screen.draw(minecraft.gameRenderer.mainRenderTarget());
		}
	}
}