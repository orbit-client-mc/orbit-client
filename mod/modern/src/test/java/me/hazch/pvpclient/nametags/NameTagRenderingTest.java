package me.hazch.pvpclient.nametags;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.client.resources.language.FormattedBidiReorder;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What reaches the buffers through the cache has to be what the vanilla call would have sent. */
class NameTagRenderingTest {
	private final RecordingFont recording = new RecordingFont();

	/** The arguments of one vanilla draw call, besides the text. */
	private record Call(float x, float y, int color, boolean shadow, Matrix4fc pose, Font.DisplayMode mode,
			int backgroundColor, int light) {
	}

	private static final Call SEE_THROUGH = new Call(-30, 0, 0x80FFFFFF, false, new Matrix4f().translate(1, 2, 3),
			Font.DisplayMode.SEE_THROUGH, 0x40000000, 0xF000F0);
	private static final Call NORMAL = new Call(-30, -10, -1, true, new Matrix4f().rotateY(1).translate(4, 5, 6),
			Font.DisplayMode.NORMAL, 0, 0x00A000B0);

	/** Names are built on every call, like the game does on every frame. */
	private static final List<Supplier<Component>> NAMES = List.of(
			() -> Component.literal("Jugador"),
			() -> Component.empty().append(Component.literal("[MVP+] ").withStyle(ChatFormatting.AQUA))
					.append(Component.literal("Nombre").withStyle(ChatFormatting.BOLD, ChatFormatting.ITALIC)),
			() -> Component.literal("subrayado y tachado")
					.withStyle(ChatFormatting.UNDERLINE, ChatFormatting.STRIKETHROUGH),
			() -> Component.literal("§6§lPREMIO§r §7(2) §c❤"),
			() -> Component.translatable("entity.minecraft.zombie").withStyle(ChatFormatting.GREEN),
			() -> Component.literal("עברית y árabe مرحبا 123"),
			() -> Component.literal(""));

	@BeforeEach
	void startClean() {
		NameTagRendering.setMode(NameTagRendering.Mode.ON);
		NameTagRendering.beginPass();
	}

	/** Visits the prepared text the way the game draws it: with the pose, light and mode of the submit. */
	private List<String> draw(Font.PreparedText prepared, Call call) {
		recording.drawn.clear();
		prepared.visit(new Font.GlyphVisitor() {
			@Override
			public void acceptRenderable(TextRenderable renderable) {
				renderable.renderType(call.mode());
				renderable.render(call.pose(), null, call.light(), false);
			}
		});
		return List.copyOf(recording.drawn);
	}

	private static FormattedCharSequence visualOrder(Component name) {
		return FormattedBidiReorder.reorder(name, false);
	}

	private List<String> vanilla(Component name, Call call) {
		return draw(recording.font.prepareText(visualOrder(name), call.x(), call.y(), call.color(), call.shadow(),
				false, call.backgroundColor()), call);
	}

	/** What the game does with a name tag: the sequence is tagged when submitted and prepared later. */
	private List<String> ours(Component name, Call call) {
		FormattedCharSequence sequence = NameTagRendering.tagged(name, visualOrder(name));
		Font.PreparedText prepared = NameTagRendering.prepare(recording.font, sequence, call.x(), call.y(),
				call.color(), call.shadow(), call.backgroundColor(),
				() -> recording.font.prepareText(sequence, call.x(), call.y(), call.color(), call.shadow(), false,
						call.backgroundColor()));
		return draw(prepared, call);
	}

	@Test
	void theFirstAndTheReusedDrawBothMatchVanilla() {
		for (Supplier<Component> name : NAMES) {
			for (Call call : List.of(SEE_THROUGH, NORMAL)) {
				List<String> expected = vanilla(name.get(), call);

				assertThat(ours(name.get(), call)).as("primer dibujo").isEqualTo(expected);
				int lookups = recording.glyphLookups;
				assertThat(ours(name.get(), call)).as("reutilizado").isEqualTo(expected);
				assertThat(recording.glyphLookups).as("sin volver a preparar").isEqualTo(lookups);
			}
		}
	}

	/** {@code NORMAL} with other values for what goes into preparing the text. */
	private static Call prepared(float x, float y, int color, boolean shadow, int backgroundColor) {
		return new Call(x, y, color, shadow, NORMAL.pose(), NORMAL.mode(), backgroundColor, NORMAL.light());
	}

	@Test
	void changingOneArgumentOfThePreparedTextDoesNotReuseTheOldOne() {
		List<Call> changes = List.of(
				prepared(-31, -10, -1, true, 0),
				prepared(-30, -11, -1, true, 0),
				prepared(-30, -10, 0xFFFF0000, true, 0),
				prepared(-30, -10, -1, false, 0),
				prepared(-30, -10, -1, true, 0x80000000));

		for (Call changed : changes) {
			NameTagRendering.invalidate();
			ours(NAMES.get(0).get(), NORMAL);

			ours(NAMES.get(0).get(), changed);

			assertThat(List.copyOf(recording.drawn)).as(changed.toString())
					.isEqualTo(vanilla(NAMES.get(0).get(), changed));
		}
	}

	@Test
	void theSecondDrawDoesNotPrepareTheTextAgain() {
		ours(NAMES.get(1).get(), NORMAL);
		int lookups = recording.glyphLookups;

		ours(NAMES.get(1).get(), NORMAL);

		assertThat(lookups).isPositive();
		assertThat(recording.glyphLookups).isEqualTo(lookups);
	}

	@Test
	void poseLightAndDisplayModeAreTakenFromEachCallNotFromTheCache() {
		ours(NAMES.get(0).get(), NORMAL);
		Call moved = new Call(NORMAL.x(), NORMAL.y(), NORMAL.color(), NORMAL.shadow(),
				new Matrix4f().translate(9, 9, 9), Font.DisplayMode.SEE_THROUGH, NORMAL.backgroundColor(), 7);
		int lookups = recording.glyphLookups;

		ours(NAMES.get(0).get(), moved);

		assertThat(recording.glyphLookups).isEqualTo(lookups);
		assertThat(List.copyOf(recording.drawn)).isEqualTo(vanilla(NAMES.get(0).get(), moved));
	}

	@Test
	void obfuscatedTextIsPreparedEveryTime() {
		ours(Component.literal("§kabc"), NORMAL);
		int lookups = recording.glyphLookups;

		ours(Component.literal("§kabc"), NORMAL);

		assertThat(recording.glyphLookups).isGreaterThan(lookups);
	}

	@Test
	void invalidatingPreparesTheTextAgain() {
		ours(NAMES.get(0).get(), NORMAL);
		recording.advance = 8;

		NameTagRendering.invalidate();
		ours(NAMES.get(0).get(), NORMAL);

		assertThat(List.copyOf(recording.drawn)).isEqualTo(vanilla(NAMES.get(0).get(), NORMAL));
	}

	@Test
	void verifyModeCountsNoDifferenceWhenAFreshTextMatchesTheCachedOne() {
		NameTagRendering.setMode(NameTagRendering.Mode.VERIFY);
		ours(NAMES.get(2).get(), SEE_THROUGH);

		ours(NAMES.get(2).get(), SEE_THROUGH);

		assertThat(NameTagRendering.counters()).endsWith("verificados=1 distintos=0");
	}

	@Test
	void verifyModeDrawsTheFreshTextAndDropsACachedOneThatNoLongerMatches() {
		NameTagRendering.setMode(NameTagRendering.Mode.VERIFY);
		ours(NAMES.get(0).get(), NORMAL);
		// Something changed that nothing told the cache about.
		recording.advance = 8;

		ours(NAMES.get(0).get(), NORMAL);

		assertThat(List.copyOf(recording.drawn)).isEqualTo(vanilla(NAMES.get(0).get(), NORMAL));
		assertThat(NameTagRendering.counters()).endsWith("verificados=1 distintos=1");
		ours(NAMES.get(0).get(), NORMAL);
		ours(NAMES.get(0).get(), NORMAL);
		// A stale entry left in place would have differed again.
		assertThat(NameTagRendering.counters()).endsWith("verificados=2 distintos=1");
	}

	@Test
	void offModePreparesTheTextEveryTime() {
		NameTagRendering.setMode(NameTagRendering.Mode.OFF);
		ours(NAMES.get(0).get(), NORMAL);
		int lookups = recording.glyphLookups;

		List<String> second = ours(NAMES.get(0).get(), NORMAL);

		assertThat(recording.glyphLookups).isGreaterThan(lookups);
		assertThat(second).isEqualTo(vanilla(NAMES.get(0).get(), NORMAL));
	}

	@Test
	void aTextThatIsNotANameTagIsLeftToVanilla() {
		FormattedCharSequence plain = visualOrder(NAMES.get(0).get());
		Font.PreparedText prepared = NameTagRendering.prepare(recording.font, plain, -30, -10, -1, true, 0,
				() -> recording.font.prepareText(plain, -30, -10, -1, true, false, 0));
		int lookups = recording.glyphLookups;

		NameTagRendering.prepare(recording.font, plain, -30, -10, -1, true, 0,
				() -> recording.font.prepareText(plain, -30, -10, -1, true, false, 0));

		assertThat(prepared).isNotNull();
		assertThat(recording.glyphLookups).isGreaterThan(lookups);
		assertThat(NameTagRendering.counters()).startsWith("dibujos=0 ");
	}
}
