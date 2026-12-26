package ingameedit.mixin;

import ingameedit.InGameEdit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
	// Both handlers first run on the network thread, which leaves them by throwing. RETURN is only reached on the render thread.

	@Inject(method = "handleEntityEvent", at = @At("RETURN"))
	private void ingameedit$totem(ClientboundEntityEventPacket packet, CallbackInfo ci) {
		if (packet.getEventId() == EntityEvent.PROTECTED_FROM_DEATH && Minecraft.getInstance().level != null) {
			Entity entity = packet.getEntity(Minecraft.getInstance().level);
			if (entity != null) {
				InGameEdit.highlights().totemUsed(entity);
			}
		}
	}

	@Inject(method = "handleExplosion", at = @At("RETURN"))
	private void ingameedit$explosion(ClientboundExplodePacket packet, CallbackInfo ci) {
		InGameEdit.highlights().explosion(packet.center());
	}
}