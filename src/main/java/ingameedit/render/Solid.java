package ingameedit.render;

import com.mojang.blaze3d.platform.NativeImage;
import ingameedit.InGameEdit;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.item.Item;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** A small picture that gets drawn as a 3D object with one block per pixel, like items in Minecraft. */
public record Solid(int width, int height, int[] argb) {
	private static final int MAX_ITEM_PIXELS = 32;
	private static final Identifier FONT = Identifier.withDefaultNamespace("textures/font/ascii.png");

	public boolean filled(int x, int y) {
		return x >= 0 && y >= 0 && x < width && y < height && (argb[y * width + x] >>> 24) > 100;
	}

	/** Loads the icon of an item from the current resource packs. Null if it has no simple icon. */
	public static Solid item(Item item) {
		Identifier key = BuiltInRegistries.ITEM.getKey(item);
		for (String folder : new String[] {"textures/item/", "textures/block/"}) {
			try (NativeImage image = read(key.withPath(path -> folder + path + ".png"))) {
				if (image == null) {
					continue;
				}
				// Animated textures stack their pictures vertically.
				int size = Math.min(image.getWidth(), image.getHeight());
				int pixels = Math.min(size, MAX_ITEM_PIXELS);
				return sample(image, 0, 0, size, pixels);
			}
		}
		return null;
	}

	/** Loads the letters of Minecraft's font. */
	public static Map<Character, Solid> font() {
		Map<Character, Solid> letters = new HashMap<>();
		try (NativeImage image = read(FONT)) {
			if (image == null) {
				return letters;
			}
			int cell = image.getWidth() / 16;
			for (char c = '!'; c <= '~'; c++) {
				Solid full = sample(image, c % 16 * cell, c / 16 * cell, cell, 8);
				int width = 0;
				for (int y = 0; y < 8; y++) {
					for (int x = 0; x < 8; x++) {
						if (full.filled(x, y)) {
							width = Math.max(width, x + 1);
						}
					}
				}
				if (width > 0) {
					int[] argb = new int[width * 8];
					for (int y = 0; y < 8; y++) {
						System.arraycopy(full.argb, y * 8, argb, y * width, width);
					}
					letters.put(c, new Solid(width, 8, argb));
				}
			}
		}
		return letters;
	}

	private static Solid sample(NativeImage image, int left, int top, int size, int pixels) {
		int[] argb = new int[pixels * pixels];
		for (int y = 0; y < pixels; y++) {
			for (int x = 0; x < pixels; x++) {
				int sx = left + (int) ((x + 0.5) * size / pixels);
				int sy = top + (int) ((y + 0.5) * size / pixels);
				argb[y * pixels + x] = sx < image.getWidth() && sy < image.getHeight() ? image.getPixel(sx, sy) : 0;
			}
		}
		return new Solid(pixels, pixels, argb);
	}

	private static NativeImage read(Identifier file) {
		Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(file);
		if (resource.isEmpty()) {
			return null;
		}
		try (InputStream in = resource.get().open()) {
			return NativeImage.read(in);
		} catch (IOException e) {
			InGameEdit.LOGGER.warn("Could not read {}", file, e);
			return null;
		}
	}
}