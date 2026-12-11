package me.hazch.pvpclient.nametags;

import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.util.RandomSource;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/**
 * The game's own {@link Font} over glyphs that need no GPU: each one writes down what it was asked to
 * draw instead of writing vertices.
 */
final class RecordingFont {
	/** Everything that reached the buffers, in drawing order. */
	final List<String> drawn = new ArrayList<>();
	/** Grows every time text is prepared from scratch. */
	int glyphLookups;
	float advance = 6;

	final Font font = new Font(new Font.Provider() {
		@Override
		public GlyphSource glyphs(FontDescription description) {
			return new GlyphSource() {
				@Override
				public BakedGlyph getGlyph(int codePoint) {
					glyphLookups++;
					return glyph(description, codePoint);
				}

				@Override
				public BakedGlyph getRandomGlyph(RandomSource random, int width) {
					glyphLookups++;
					return glyph(description, '?');
				}
			};
		}

		@Override
		public EffectGlyph effect() {
			return (left, top, right, bottom, depth, color, shadowColor, shadowOffset) -> new Effect(
					"efecto " + left + " " + top + " " + right + " " + bottom + " " + depth + " " + color + " "
							+ shadowColor + " " + shadowOffset);
		}
	});

	private BakedGlyph glyph(FontDescription description, int codePoint) {
		GlyphInfo info = GlyphInfo.simple(advance);
		return new BakedGlyph() {
			@Override
			public GlyphInfo info() {
				return info;
			}

			@Override
			public TextRenderable.Styled createGlyph(float x, float y, int color, int shadowColor, Style style,
					float boldOffset, float shadowOffset) {
				return new Glyph("glifo " + codePoint + " " + description + " " + x + " " + y + " " + color + " "
						+ shadowColor + " " + boldOffset + " " + shadowOffset, style);
			}
		};
	}

	private final class Glyph implements TextRenderable.Styled {
		private final String what;
		private final Style style;

		private Glyph(String what, Style style) {
			this.what = what;
			this.style = style;
		}

		/** By content, like the glyph records of the game. */
		@Override
		public boolean equals(Object other) {
			return other instanceof Glyph glyph && what.equals(glyph.what) && style.equals(glyph.style);
		}

		@Override
		public int hashCode() {
			return Objects.hash(what, style);
		}

		@Override
		public Style style() {
			return style;
		}

		@Override
		public float activeLeft() {
			return 0;
		}

		@Override
		public float activeTop() {
			return 0;
		}

		@Override
		public float activeRight() {
			return 0;
		}

		@Override
		public float activeBottom() {
			return 0;
		}

		@Override
		public void render(Matrix4fc pose, VertexConsumer buffer, int light, boolean flat) {
			record(what + " " + style, pose, light, flat);
		}

		@Override
		public RenderType renderType(Font.DisplayMode mode) {
			drawn.add("modo " + mode);
			return null;
		}

		@Override
		public GpuTextureView textureView() {
			return null;
		}

		@Override
		public RenderPipeline guiPipeline() {
			return null;
		}

		@Override
		public float left() {
			return 0;
		}

		@Override
		public float top() {
			return 0;
		}

		@Override
		public float right() {
			return 0;
		}

		@Override
		public float bottom() {
			return 0;
		}
	}

	private final class Effect implements TextRenderable {
		private final String what;

		private Effect(String what) {
			this.what = what;
		}

		@Override
		public boolean equals(Object other) {
			return other instanceof Effect effect && what.equals(effect.what);
		}

		@Override
		public int hashCode() {
			return what.hashCode();
		}

		@Override
		public void render(Matrix4fc pose, VertexConsumer buffer, int light, boolean flat) {
			record(what, pose, light, flat);
		}

		@Override
		public RenderType renderType(Font.DisplayMode mode) {
			drawn.add("modo " + mode);
			return null;
		}

		@Override
		public GpuTextureView textureView() {
			return null;
		}

		@Override
		public RenderPipeline guiPipeline() {
			return null;
		}

		@Override
		public float left() {
			return 0;
		}

		@Override
		public float top() {
			return 0;
		}

		@Override
		public float right() {
			return 0;
		}

		@Override
		public float bottom() {
			return 0;
		}
	}

	private void record(String what, Matrix4fc pose, int light, boolean flat) {
		drawn.add(what + " | " + new Matrix4f(pose) + " luz=" + light + " plano=" + flat);
	}
}
