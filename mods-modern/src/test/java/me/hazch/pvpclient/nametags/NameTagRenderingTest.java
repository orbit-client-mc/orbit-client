package me.hazch.pvpclient.nametags;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What reaches the buffers through the cache has to be what the vanilla call would have sent. */
class NameTagRenderingTest {
	private static final MultiBufferSource BUFFERS = renderType -> null;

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

	private List<String> vanilla(Component name, Call call) {
		recording.drawn.clear();
		recording.font.drawInBatch(name, call.x(), call.y(), call.color(), call.shadow(), call.pose(), BUFFERS,
				call.mode(), call.backgroundColor(), call.light());
		return List.copyOf(recording.drawn);
	}

	private boolean ours(Component name, Call call) {
		recording.drawn.clear();
		return NameTagRendering.draw(recording.font, name, call.x(), call.y(), call.color(), call.shadow(),
				call.pose(), BUFFERS, call.mode(), call.backgroundColor(), call.light());
	}

	@Test
	void theFirstAndTheReusedDrawBothMatchVanilla() {
		for (Supplier<Component> name : NAMES) {
			for (Call call : List.of(SEE_THROUGH, NORMAL)) {
				List<String> expected = vanilla(name.get(), call);

				assertThat(ours(name.get(), call)).isTrue();
				assertThat(recording.drawn).as("primer dibujo").isEqualTo(expected);
				int lookups = recording.glyphLookups;
				assertThat(ours(name.get(), call)).isTrue();
				assertThat(recording.drawn).as("reutilizado").isEqualTo(expected);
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
	void offModeLeavesTheDrawingToVanilla() {
		NameTagRendering.setMode(NameTagRendering.Mode.OFF);

		assertThat(ours(NAMES.get(0).get(), NORMAL)).isFalse();
		assertThat(recording.drawn).isEmpty();
		assertThat(recording.glyphLookups).isZero();
	}
}
