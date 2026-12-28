package ingameedit;

import ingameedit.audio.Player;
import ingameedit.audio.Soundtrack;
import ingameedit.audio.Track;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Picks the style of the edit and its song. */
public final class StylesScreen extends MenuScreen {
	private static final int TOP = 24;
	private static final int FOOTER = 74;
	private static final int GAP = 6;
	/** One card for each style and one for a random style. */
	private static final int CARDS = Style.values().length + 1;

	private final List<LivePreview> previews = new ArrayList<>();
	private final Player player = new Player();
	/** Style whose song plays, or null. */
	private Style listening;
	private boolean loading;
	private Button listenButton;
	private Component message;
	private int frame;

	StylesScreen(Screen parent) {
		super(Component.translatable("ingameedit.styles"), parent);
	}

	@Override
	public void added() {
		super.added();
		List<Clip> clips = InGameEdit.recorder().clips();
		if (!clips.isEmpty()) {
			for (Style style : Style.values()) {
				previews.add(new LivePreview("style_" + style.id(), clips, style.ordinal() % clips.size(), style));
			}
		}
	}

	@Override
	protected void init() {
		int inner = width - 16;
		int area = height - TOP - FOOTER;
		int columns = 1;
		int cardWidth = 0;
		for (int c = 1; c <= CARDS; c++) {
			int rows = (CARDS + c - 1) / c;
			int wide = Math.min((inner - (c - 1) * GAP) / c, (int) (((area - (rows - 1) * GAP) / rows - labelHeight()) * 16 / 9f));
			if (wide > cardWidth) {
				cardWidth = wide;
				columns = c;
			}
		}
		int cardHeight = cardWidth * 9 / 16 + labelHeight();
		int rows = (CARDS + columns - 1) / columns;
		int top = TOP + Math.max(0, (area - rows * (cardHeight + GAP) + GAP) / 2);
		for (int i = 0; i < CARDS; i++) {
			int inRow = Math.min(columns, CARDS - i / columns * columns);
			int left = (width - inRow * (cardWidth + GAP) + GAP) / 2;
			Style style = i < Style.values().length ? Style.values()[i] : null;
			addRenderableWidget(new Card(style, left + i % columns * (cardWidth + GAP), top + i / columns * (cardHeight + GAP),
				cardWidth, cardHeight));
		}

		int y = height - 50;
		int side = Math.min(90, inner / 4);
		int middle = Math.min(220, inner - 2 * side - 8);
		int left = (width - middle - 2 * side - 8) / 2;
		List<String> songs = new ArrayList<>(List.of(Soundtrack.OWN));
		Soundtrack.files().forEach(file -> songs.add(file.getFileName().toString()));
		Path current = InGameEdit.soundtrack().song();
		cycle(left, y, middle, 20, songs, current == null ? Soundtrack.OWN : current.getFileName().toString(),
			song -> songLabel(song, middle - 10), song -> {
				config.song = song;
				message = null;
				changed();
			}).setTooltip(Tooltip.create(Component.translatable("ingameedit.song.tip")));
		listenButton = button(listenLabel(), left + middle + 4, y, side, 20, this::listen);
		button(Component.translatable("ingameedit.song_folder"), left + middle + side + 8, y, side, 20, this::openFolder);

		int half = Math.min(150, (inner - 4) / 2);
		button(Component.translatable("ingameedit.watch"), width / 2 - half - 2, height - 26, half, 20, this::watch);
		button(CommonComponents.GUI_DONE, width / 2 + 2, height - 26, half, 20, this::onClose);
	}

	private int labelHeight() {
		return font.lineHeight + 4;
	}

	private Component songLabel(String song, int space) {
		if (song.equals(Soundtrack.OWN)) {
			return Component.translatable("ingameedit.song", Component.translatable("ingameedit.song.own"));
		}
		int prefix = font.width(Component.translatable("ingameedit.song", ""));
		String shown = font.plainSubstrByWidth(song, space - prefix - font.width("..."));
		return Component.translatable("ingameedit.song", shown.length() < song.length() ? shown + "..." : song);
	}

	private Component listenLabel() {
		return Component.translatable(loading ? "ingameedit.listen_loading" : listening != null ? "ingameedit.stop" : "ingameedit.listen");
	}

	private void select(Style style) {
		config.style = style == null ? Config.SURPRISE : style.id();
		changed();
	}

	/** Another style or song was picked. */
	private void changed() {
		config.save();
		InGameEdit.prepare();
		if (listening != null) {
			stopListening();
			listen();
		}
	}

	private void stopListening() {
		player.close();
		listening = null;
		loading = false;
		listenButton.setMessage(listenLabel());
	}

	private void listen() {
		if (listening != null) {
			stopListening();
			return;
		}
		Style style = InGameEdit.prepare();
		CompletableFuture<Track> song = InGameEdit.soundtrack().get(style);
		listening = style;
		loading = true;
		listenButton.setMessage(listenLabel());
		song.whenCompleteAsync((track, error) -> {
			// The player may have picked something else or left in the meantime.
			if (minecraft.screen != this || listening != style || !loading || InGameEdit.soundtrack().get(style) != song) {
				return;
			}
			loading = false;
			if (error != null) {
				stopListening();
				return;
			}
			minecraft.getMusicManager().stopPlaying();
			float volume = minecraft.options.getFinalSoundSourceVolume(SoundSource.MASTER) * config.volume;
			player.start(track, volume, Math.max(0, style.timeline.drop() - 4) * track.secondsPerBeat());
			listenButton.setMessage(listenLabel());
			String failed = InGameEdit.soundtrack().failedFile();
			if (failed != null) {
				message = Component.translatable("ingameedit.song_failed", failed);
			}
		}, minecraft);
	}

	@Override
	public void tick() {
		if (listening != null && !loading) {
			Track track = InGameEdit.soundtrack().get(listening).getNow(null);
			if (track == null || player.seconds() > listening.timeline.end() * track.secondsPerBeat()) {
				stopListening();
			}
		}
	}

	private void openFolder() {
		try {
			Files.createDirectories(Config.folder());
		} catch (IOException e) {
			InGameEdit.LOGGER.warn("Could not create the song folder", e);
		}
		Util.getPlatform().openPath(Config.folder());
	}

	/** Songs can be dropped onto the window. */
	@Override
	public void onFilesDrop(List<Path> files) {
		for (Path file : files) {
			if (!Soundtrack.isSong(file) || !Files.isRegularFile(file)) {
				message = Component.translatable("ingameedit.song_type");
				continue;
			}
			Path target = Config.folder().resolve(file.getFileName().toString());
			try {
				Files.createDirectories(Config.folder());
				if (!Files.exists(target) || !Files.isSameFile(file, target)) {
					Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
				}
				config.song = target.getFileName().toString();
				message = Component.translatable("ingameedit.song_added", config.song);
			} catch (IOException e) {
				InGameEdit.LOGGER.warn("Could not add {}", file, e);
				message = Component.translatable("ingameedit.song_failed", file.getFileName().toString());
			}
		}
		changed();
		rebuildWidgets();
	}

	private void watch() {
		if (parent instanceof ClipsScreen clips) {
			clips.deleteNow();
		}
		InGameEdit.playFromMenu(minecraft, null);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		frame++;
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(font, title, width / 2, 8, 0xFFFFFFFF);
		Component text = message != null ? message : Component.translatable("ingameedit.style." + config.style + ".about");
		graphics.drawCenteredString(font, font.plainSubstrByWidth(text.getString(), width - 10), width / 2, height - 64,
			message != null ? 0xFFFFD27A : 0xFFB8B8B8);
	}

	@Override
	public void removed() {
		player.close();
		listening = null;
		previews.forEach(LivePreview::close);
		previews.clear();
	}

	/** A style with a moving picture of what it does to the player's own clips. */
	private final class Card extends AbstractWidget {
		private final Style style;

		private Card(Style style, int x, int y, int width, int height) {
			super(x, y, width, height, Component.translatable("ingameedit.style." + (style == null ? Config.SURPRISE : style.id())));
			this.style = style;
		}

		private boolean selected() {
			return style == null ? Config.SURPRISE.equals(config.style) : style.id().equals(config.style);
		}

		@Override
		public void onClick(MouseButtonEvent event, boolean doubleClick) {
			select(style);
		}

		@Override
		public boolean keyPressed(KeyEvent event) {
			if (event.isSelection()) {
				playDownSound(minecraft.getSoundManager());
				select(style);
				return true;
			}
			return false;
		}

		@Override
		protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			int left = getX();
			int top = getY();
			int bottom = getBottom() - labelHeight();
			int color = style == null ? 0xFFFFFFFF : style.color;
			if (selected() || isHoveredOrFocused()) {
				graphics.fill(left - 2, top - 2, getRight() + 2, getBottom() + 1, selected() ? color : 0xFF6A6A72);
			}
			graphics.fill(left, top, getRight(), getBottom(), 0xFF1E1E24);
			if (style != null && !previews.isEmpty()) {
				// All of them at once would be a lot of work, so the others take turns.
				boolean update = selected() || isHovered() || frame % previews.size() == style.ordinal();
				previews.get(style.ordinal()).draw(graphics, left, top, getRight(), bottom, update);
			} else if (style != null) {
				graphics.fillGradient(left, top, getRight(), bottom, color, 0xFF1E1E24);
			} else {
				int count = Style.values().length;
				for (int i = 0; i < count; i++) {
					graphics.fillGradient(left + width * i / count, top, left + width * (i + 1) / count, bottom,
						Style.values()[i].color, 0xFF1E1E24);
				}
				graphics.drawCenteredString(font, "?", left + width / 2, (top + bottom - font.lineHeight) / 2, 0xFFFFFFFF);
			}
			String name = font.plainSubstrByWidth(getMessage().getString(), width - 2);
			graphics.drawCenteredString(font, name, left + width / 2, bottom + 3, 0xFFFFFFFF);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}
}
