import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

/**
 * Draws the Orbit client brand images: window icons, the badge under Mojang's logo on the loading screen, the
 * mod icon and the source image of the launcher icons. Run from the repository root:
 * {@code java mod/legacy/modules/brand/tools/GenerateBrandAssets.java [launcherSource.png]}.
 *
 * <p>The mark (a ring with a moon cut into its top right) uses the same geometry as
 * {@code me.hazch.pvpclient.gui.render.OrbitMark}; change both together.
 */
public final class GenerateBrandAssets {

	private static final Color INK = new Color(0x09090B);
	private static final Color SURFACE = new Color(0x18181B);
	private static final Color RING = new Color(0xF4F4F5);
	private static final Color MOON = new Color(0x818CF8);
	private static final Color MOON_ON_LIGHT = new Color(0x4F46E5);
	private static final Color MUTED_ON_LIGHT = new Color(0x71717A);
	private static final Color MUTED = new Color(0xA1A1AA);
	/** Size of the turning mark on the animated loading screen; it is drawn smaller, with mipmaps. */
	private static final int SPLASH_MARK_PX = 256;

	private static final Path BRAND = Path.of("mod/legacy/modules/brand/src/main/resources/assets/pvpclient-brand");
	private static final Path FONTS = Path.of("mod/legacy/modules/gui/src/main/resources/assets/pvpclient-gui/font");

	private static final Color DONOR_MOON = new Color(0xFFC13B);
	private static final Path NAME_BADGES =
		Path.of("mod/legacy/modules/cosmetics/src/main/resources/assets/pvpclient-cosmetics/icon");
	/** Pixels of a name badge; the game draws it 8 GUI pixels wide, with mipmaps. */
	private static final int NAME_BADGE_PX = 64;
	/** As tall as a capital letter, 7 of the line's 8 pixels, less a texture pixel of margin above and below. */
	private static final int NAME_BADGE_MARK_PX = NAME_BADGE_PX * 7 / 8 - 2;

	private static final int[] ICON_SIZES = {16, 24, 32, 48, 64};
	/** Badge pixels per GUI pixel; the loading screen draws it at 1/4 of its size. */
	private static final int BADGE_SCALE = 4;
	private static final int BADGE_MARK_GUI_PX = 11;

	private GenerateBrandAssets() {
	}

	public static void main(String[] args) throws Exception {
		Files.createDirectories(BRAND.resolve("icon"));
		Files.createDirectories(BRAND.resolve("textures"));
		for (int size : ICON_SIZES) {
			write(appIcon(size), BRAND.resolve("icon/icon_" + size + ".png"));
		}
		write(badge(), BRAND.resolve("textures/splash_badge.png"));
		write(titleBadge(), BRAND.resolve("textures/title_badge.png"));
		write(splashMark(), BRAND.resolve("textures/splash_mark.png"));
		write(splashWordmark(), BRAND.resolve("textures/splash_wordmark.png"));
		Path modIcon = Path.of("mod/legacy/src/main/resources/assets/pvpclient/icon.png");
		Files.createDirectories(modIcon.getParent());
		write(appIcon(128), modIcon);
		if (args.length > 0) {
			// Source for `tauri icon`; its icon.ico is then replaced by the one below, drawn per size.
			write(appIcon(1024), Path.of(args[0]));
		}
		writeIco(Path.of("launcher/src-tauri/icons/icon.ico"), 16, 24, 32, 48, 64, 256);
		Files.createDirectories(NAME_BADGES);
		// Contributors wear the launcher's mark as it is; a gold moon tells donors apart.
		write(nameBadge(MOON), NAME_BADGES.resolve("contributor.png"));
		write(nameBadge(DONOR_MOON), NAME_BADGES.resolve("donor.png"));
	}

	/**
	 * The mark beside a player's name, with nothing behind it, as the launcher draws it. Clear pixels keep the colour
	 * of the shape next to them: black ones would darken the edges when the game filters the texture.
	 */
	static BufferedImage nameBadge(Color moon) {
		BufferedImage image = new BufferedImage(NAME_BADGE_PX, NAME_BADGE_PX, BufferedImage.TYPE_INT_ARGB);
		double centreX = NAME_BADGE_PX / 2.0;
		double centreY = NAME_BADGE_MARK_PX / 2.0 + 1;
		Graphics2D g = graphics(image);
		// The texture is large, but on screen the badge is some 16 to 32 px: the small-size shapes.
		mark(g, centreX, centreY, NAME_BADGE_MARK_PX, RING, moon, true);
		g.dispose();

		// The small mark's grid (see mark()): outer radius 106, moon of radius 32 at 45 degrees, a gap of 12.
		double scale = NAME_BADGE_MARK_PX / 2.0 / (88 + 18);
		double moonOffset = 88 * Math.cos(Math.toRadians(45)) * scale;
		double moonReach = (32 + 6) * scale;
		for (int y = 0; y < NAME_BADGE_PX; y++) {
			for (int x = 0; x < NAME_BADGE_PX; x++) {
				if (image.getRGB(x, y) >>> 24 == 0) {
					boolean nearMoon = Math.hypot(x + 0.5 - centreX - moonOffset, y + 0.5 - centreY + moonOffset)
						<= moonReach;
					image.setRGB(x, y, (nearMoon ? moon : RING).getRGB() & 0x00FFFFFF);
				}
			}
		}
		return image;
	}

	/** A Windows .ico of PNG entries, each size drawn on its own so the small ones keep a thick ring. */
	static void writeIco(Path path, int... sizes) throws IOException {
		byte[][] images = new byte[sizes.length][];
		for (int i = 0; i < sizes.length; i++) {
			java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
			ImageIO.write(appIcon(sizes[i]), "png", png);
			images[i] = png.toByteArray();
		}
		java.nio.ByteBuffer ico = java.nio.ByteBuffer.allocate(6 + 16 * sizes.length
			+ java.util.Arrays.stream(images).mapToInt(b -> b.length).sum()).order(java.nio.ByteOrder.LITTLE_ENDIAN);
		ico.putShort((short) 0).putShort((short) 1).putShort((short) sizes.length);
		int offset = 6 + 16 * sizes.length;
		for (int i = 0; i < sizes.length; i++) {
			int side = sizes[i] >= 256 ? 0 : sizes[i];
			ico.put((byte) side).put((byte) side).put((byte) 0).put((byte) 0);
			ico.putShort((short) 1).putShort((short) 32).putInt(images[i].length).putInt(offset);
			offset += images[i].length;
		}
		for (byte[] image : images) {
			ico.put(image);
		}
		Files.write(path, ico.array());
		System.out.println("wrote " + path + " (" + sizes.length + " sizes)");
	}

	/** Rounded dark tile with the mark, as on the taskbar and the launcher. */
	static BufferedImage appIcon(int size) {
		BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = graphics(image);
		double radius = size * 0.22;
		g.setColor(SURFACE);
		g.fill(new RoundRectangle2D.Double(0, 0, size, size, radius * 2, radius * 2));
		double diameter = size * (size <= 24 ? 0.78 : 0.68);
		mark(g, size / 2.0, size / 2.0, diameter, RING, MOON);
		g.dispose();
		return image;
	}

	/** The mark alone on a transparent ground, for the animated loading screen (it turns, so the moon orbits). */
	static BufferedImage splashMark() {
		BufferedImage image = new BufferedImage(SPLASH_MARK_PX, SPLASH_MARK_PX, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = graphics(image);
		// A pixel of margin so the ring's antialiased edge is not clipped by the texture border.
		mark(g, SPLASH_MARK_PX / 2.0, SPLASH_MARK_PX / 2.0, SPLASH_MARK_PX - 4, RING, MOON);
		g.dispose();
		return image;
	}

	/** "orbit client" in plain type for the dark loading screen, under the turning mark. */
	static BufferedImage splashWordmark() throws IOException, java.awt.FontFormatException {
		FontRenderContext context = new FontRenderContext(null, true, true);
		float wordSize = 15 * BADGE_SCALE;
		Font word = font("Geist-SemiBold.ttf").deriveFont(wordSize);
		Font secondary = font("Geist-Regular.ttf").deriveFont(wordSize * 0.62f);
		GlyphVector orbit = word.createGlyphVector(context, "orbit");
		GlyphVector client = secondary.createGlyphVector(context, "client");
		Rectangle2D orbitBounds = orbit.getVisualBounds();
		Rectangle2D clientBounds = client.getVisualBounds();
		double gap = wordSize * 0.22;
		double padding = BADGE_SCALE * 2;
		double ascent = -orbitBounds.getY();
		double descent = Math.max(orbitBounds.getMaxY(), clientBounds.getMaxY());
		double width = padding * 2 + orbitBounds.getMaxX() + gap + clientBounds.getMaxX();
		double height = padding * 2 + ascent + descent;
		BufferedImage image = new BufferedImage((int) Math.ceil(width), (int) Math.ceil(height), BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = graphics(image);
		double baseline = padding + ascent;
		g.setColor(RING);
		g.fill(orbit.getOutline((float) padding, (float) baseline));
		g.setColor(MUTED);
		g.fill(client.getOutline((float) (padding + orbitBounds.getMaxX() + gap), (float) baseline));
		g.dispose();
		return image;
	}

	/** "◯rbit client" for a white ground: the mark stands in for the o. */
	static BufferedImage badge() throws IOException, java.awt.FontFormatException {
		return lockup(INK, MOON_ON_LIGHT, MUTED_ON_LIGHT, null);
	}

	/**
	 * The same lockup in light colours for the title screen, over the blurred panorama, with a dark shadow one GUI
	 * pixel down and right like the game's own text so it reads on any part of the background.
	 */
	static BufferedImage titleBadge() throws IOException, java.awt.FontFormatException {
		return lockup(RING, MOON, MUTED, new Color(0, 0, 0, 110));
	}

	private static BufferedImage lockup(Color ink, Color moon, Color muted, Color shadow)
		throws IOException, java.awt.FontFormatException {
		Font semibold = font("Geist-SemiBold.ttf");
		Font regular = font("Geist-Regular.ttf");
		double markDiameter = BADGE_MARK_GUI_PX * BADGE_SCALE;
		FontRenderContext context = new FontRenderContext(null, true, true);
		// Size the type so its x-height matches the ring.
		double xHeight = semibold.deriveFont(100f).createGlyphVector(context, "x").getVisualBounds().getHeight() / 100;
		float wordSize = (float) (markDiameter / 1.06 / xHeight);
		Font word = semibold.deriveFont(wordSize);
		Font secondary = regular.deriveFont(wordSize * 0.42f);

		GlyphVector rbit = word.createGlyphVector(context, "rbit");
		GlyphVector client = secondary.createGlyphVector(context, "client");
		double tracking = wordSize * 0.03;
		double markGap = wordSize * 0.03;
		double wordGap = wordSize * 0.2;
		Rectangle2D rbitBounds = rbit.getVisualBounds();
		Rectangle2D clientBounds = client.getVisualBounds();

		double padding = BADGE_SCALE * 2;
		double shadowOffset = shadow == null ? 0 : BADGE_SCALE;
		double ascent = Math.max(-rbitBounds.getY(), markDiameter);
		double descent = Math.max(rbitBounds.getMaxY(), clientBounds.getMaxY());
		double width = shadowOffset + padding * 2 + markDiameter + markGap + rbitBounds.getMaxX() - tracking + wordGap + clientBounds.getMaxX();
		double height = shadowOffset + padding * 2 + ascent + descent;
		BufferedImage image = new BufferedImage((int) Math.ceil(width), (int) Math.ceil(height), BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = graphics(image);
		if (shadow != null) {
			drawLockup(g, padding + shadowOffset, padding + ascent + shadowOffset, markDiameter, markGap, wordGap, rbit,
				rbitBounds, client, shadow, shadow, shadow);
		}
		drawLockup(g, padding, padding + ascent, markDiameter, markGap, wordGap, rbit, rbitBounds, client, ink, moon, muted);
		g.dispose();
		return image;
	}

	private static void drawLockup(Graphics2D g, double x, double baseline, double markDiameter, double markGap,
		double wordGap, GlyphVector rbit, Rectangle2D rbitBounds, GlyphVector client, Color ink, Color moon, Color muted) {
		// The ring sits on the baseline with a hair of overshoot, like a round letter.
		mark(g, x + markDiameter / 2, baseline - markDiameter / 2 + markDiameter * 0.02, markDiameter, ink, moon);
		x += markDiameter + markGap;
		g.setColor(ink);
		g.fill(rbit.getOutline((float) x, (float) baseline));
		x += rbitBounds.getMaxX() + wordGap;
		g.setColor(muted);
		g.fill(client.getOutline((float) x, (float) baseline));
	}

	/**
	 * The mark centred on (cx, cy), {@code diameter} across the ring's outer edge. Below 40 px the ring and moon
	 * thicken so they survive small sizes.
	 */
	static void mark(Graphics2D g, double cx, double cy, double diameter, Color ring, Color moon) {
		mark(g, cx, cy, diameter, ring, moon, diameter < 40);
	}

	/** @param small the thicker ring and larger moon, for a mark that ends up below 40 px on screen */
	private static void mark(Graphics2D g, double cx, double cy, double diameter, Color ring, Color moon,
		boolean small) {
		double radius = 88;
		double stroke = small ? 36 : 28;
		double moonRadius = small ? 32 : 24;
		double gap = small ? 12 : 8;
		double scale = diameter / 2 / (radius + stroke / 2);
		double moonX = radius * Math.cos(Math.toRadians(45));
		double moonY = -radius * Math.sin(Math.toRadians(45));

		Area ringArea = new Area(circle(0, 0, radius + stroke / 2));
		ringArea.subtract(new Area(circle(0, 0, radius - stroke / 2)));
		ringArea.subtract(new Area(circle(moonX, moonY, moonRadius + gap)));

		Graphics2D local = (Graphics2D) g.create();
		local.translate(cx, cy);
		local.scale(scale, scale);
		local.setColor(ring);
		local.fill(ringArea);
		local.setColor(moon);
		local.fill(circle(moonX, moonY, moonRadius));
		local.dispose();
	}

	private static Shape circle(double cx, double cy, double r) {
		return new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2);
	}

	private static Font font(String file) throws IOException, java.awt.FontFormatException {
		try (InputStream in = Files.newInputStream(FONTS.resolve(file))) {
			return Font.createFont(Font.TRUETYPE_FONT, in);
		}
	}

	private static Graphics2D graphics(BufferedImage image) {
		Graphics2D g = image.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		return g;
	}

	private static void write(BufferedImage image, Path path) throws IOException {
		ImageIO.write(image, "png", path.toFile());
		System.out.println("wrote " + path + " (" + image.getWidth() + "x" + image.getHeight() + ")");
	}
}
