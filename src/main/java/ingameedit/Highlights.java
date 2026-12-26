package ingameedit;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Notices the moments that belong in an edit. */
public final class Highlights {
	/** Ticks after a hit in which a death still counts as the player's kill. */
	private static final int KILL_WINDOW = 100;
	private static final double EXPLOSION_RANGE = 12;

	private final Recorder recorder;
	private final Config config;
	private final Map<LivingEntity, Hit> hits = new HashMap<>();
	private int tick;
	private boolean wasDead;

	private record Hit(int tick, ItemStack weapon) {
	}

	Highlights(Recorder recorder, Config config) {
		this.recorder = recorder;
		this.config = config;
	}

	void register() {
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
			if (level.isClientSide() && player == Minecraft.getInstance().player) {
				attacked(player, entity);
			}
			return InteractionResult.PASS;
		});
	}

	static ItemStack heldItem() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player == null ? ItemStack.EMPTY : player.getMainHandItem().copy();
	}

	boolean clipNow() {
		return recorder.clipPast(95, heldItem());
	}

	private void add(int score, ItemStack weapon, String... words) {
		if (config.autoClip) {
			recorder.highlight(score, List.of(words), weapon);
		}
	}

	private void attacked(Player player, Entity entity) {
		if (entity instanceof EnderDragonPart part) {
			entity = part.parentMob;
		}
		if (!(entity instanceof LivingEntity target) || target.isDeadOrDying()) {
			return;
		}
		ItemStack weapon = player.getMainHandItem().copy();
		hits.put(target, new Hit(tick, weapon));

		boolean falling = player.fallDistance > 0 && !player.onGround() && !player.isInWater() && !player.isPassenger();
		if (falling && weapon.is(Items.MACE) && player.fallDistance > 1.5) {
			add(55, weapon, "MACE", "SMASH");
		} else if (falling && !player.isSprinting() && player.getAttackStrengthScale(0.5f) > 0.9f) {
			add(35, weapon, "CRITICAL");
		}
	}

	private void tick(Minecraft minecraft) {
		tick++;
		LocalPlayer player = minecraft.player;
		if (player == null || minecraft.level == null) {
			hits.clear();
			wasDead = false;
			return;
		}
		for (Iterator<Map.Entry<LivingEntity, Hit>> it = hits.entrySet().iterator(); it.hasNext(); ) {
			Map.Entry<LivingEntity, Hit> entry = it.next();
			LivingEntity target = entry.getKey();
			if (target.isDeadOrDying()) {
				killed(target, entry.getValue().weapon);
				it.remove();
			} else if (tick - entry.getValue().tick > KILL_WINDOW || target.isRemoved()) {
				it.remove();
			}
		}
		boolean dead = player.isDeadOrDying();
		if (dead && !wasDead) {
			add(45, player.getMainHandItem(), "GG");
		}
		wasDead = dead;
		if (minecraft.screen != null) {
			recorder.recordingStopped();
		}
	}

	private void killed(LivingEntity target, ItemStack weapon) {
		boolean isPlayer = target instanceof Player;
		boolean isBoss = target instanceof EnderDragon || target instanceof WitherBoss;
		String name = isPlayer ? target.getScoreboardName() : target.getType().getDescription().getString();
		int score = isBoss || isPlayer ? 100 : weapon.is(Items.MACE) ? 85 : 60;
		add(score, weapon, name, isPlayer ? "ELIMINATED" : isBoss ? "DEFEATED" : "DELETED");
	}

	/** Called when a totem of undying saved an entity. */
	public void totemUsed(Entity entity) {
		if (entity == Minecraft.getInstance().player) {
			add(90, new ItemStack(Items.TOTEM_OF_UNDYING), "NOT", "TODAY");
		}
	}

	public void explosion(Vec3 center) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null && player.position().distanceTo(center) < EXPLOSION_RANGE) {
			add(50, player.getMainHandItem(), "BOOM");
		}
	}
}