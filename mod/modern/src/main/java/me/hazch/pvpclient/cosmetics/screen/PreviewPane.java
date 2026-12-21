package me.hazch.pvpclient.cosmetics.screen;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import me.hazch.pvpclient.cosmetics.CapeFeature;
import me.hazch.pvpclient.cosmetics.CosmeticsTexts;
import me.hazch.pvpclient.cosmetics.cape.CapeFraming;
import me.hazch.pvpclient.cosmetics.cape.CapePreview;
import me.hazch.pvpclient.cosmetics.cape.CapeRejectedException;
import me.hazch.pvpclient.cosmetics.cape.CapeSource;
import me.hazch.pvpclient.cosmetics.cape.CapeView;
import me.hazch.pvpclient.cosmetics.render.CapeTexture;
import me.hazch.pvpclient.gui.render.Textures;
import me.hazch.pvpclient.gui.render.Theme;
import me.hazch.pvpclient.gui.render.UiFonts;
import me.hazch.pvpclient.gui.screen.ScreenWidgets;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * The cape as it will look from behind, drawn from the whole image so that it follows the pointer at once, without
 * waiting for the cape itself to be made again. Render thread only.
 */
final class PreviewPane {

	private static final int WHITE = 0xFFFFFFFF;
	private static final int OPAQUE = 0xFF000000;
	private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("pvpclient", "cape/preview");
	private static final int NO_TEXTURE = -1;

	private final CapeFeature feature;
	private CapeSource shown;
	private CompletableFuture<CapePreview> loading;
	private CapePreview preview;
	/** Why the image cannot be shown, resolved when drawn; null when nothing is wrong. */
	private Supplier<String> problem;
	private int texture = NO_TEXTURE;

	PreviewPane(CapeFeature feature) {
		this.feature = feature;
	}

	/** The image being edited; null while there is none or it is still being read. */
	CapePreview preview() {
		return preview;
	}

	/** Follows the file the cape is made from; true when that is now another one. */
	boolean refresh() {
		CapeSource source = feature.source().orElse(null);
		boolean hasChanged = !Objects.equals(source, shown);
		if (hasChanged) {
			release();
			shown = source;
			loading = source == null ? null : feature.preview(source.file());
		}
		if (loading != null && loading.isDone()) {
			take(loading);
			loading = null;
		}
		return hasChanged;
	}

	private void take(CompletableFuture<CapePreview> done) {
		try {
			CapePreview read = done.join();
			CapeTexture uploaded = new CapeTexture(TEXTURE.toString(), read.image());
			Minecraft.getInstance().getTextureManager().register(TEXTURE, uploaded);
			texture = Textures.external(TEXTURE, uploaded.width(), uploaded.height());
			preview = read;
		} catch (RuntimeException e) {
			problem = e.getCause() instanceof CapeRejectedException rejected
				? () -> CosmeticsTexts.PREVIEW_CANNOT_USE.format(rejected.getMessage())
				: CosmeticsTexts.PREVIEW_UNREADABLE::get;
		}
	}

	void draw(ScreenWidgets ui, CapeFraming framing, int x, int y, int width, int height) {
		int edge = ui.hairline();
		ui.renderer().rect(x - edge, y - edge, width + 2 * edge, height + 2 * edge, Theme.BORDER);
		if (preview == null) {
			ui.renderer().rect(x, y, width, height, Theme.MUTED);
			String message = problem != null ? problem.get()
				: loading != null ? CosmeticsTexts.PREVIEW_LOADING.get() : CosmeticsTexts.PREVIEW_EMPTY.get();
			ui.paragraph(message, UiFonts.Face.REGULAR, 12, x + ui.px(10), y + height / 2 - ui.px(24),
				width - ui.px(20), ui.px(18), 4, Theme.MUTED_FOREGROUND);
			return;
		}
		ui.renderer().rect(x, y, width, height, OPAQUE | framing.backgroundRgb());
		CapeView view = CapeView.of(preview.sourceWidth(), preview.sourceHeight(), framing);
		float across = (float) (width / view.width());
		float down = (float) (height / view.height());
		float left = x - (float) view.x() * across;
		float top = y - (float) view.y() * down;
		ui.renderer().clip(x, y, width, height);
		ui.renderer().quad(texture, left, top, left + preview.sourceWidth() * across,
			top + preview.sourceHeight() * down, 0, 0, 1, 1, WHITE);
		ui.renderer().unclip();
	}

	/** Frees the texture; the next {@link #refresh} reads the image again. */
	void release() {
		if (texture != NO_TEXTURE) {
			Minecraft.getInstance().getTextureManager().release(TEXTURE);
			texture = NO_TEXTURE;
		}
		preview = null;
		loading = null;
		shown = null;
		problem = null;
	}
}
