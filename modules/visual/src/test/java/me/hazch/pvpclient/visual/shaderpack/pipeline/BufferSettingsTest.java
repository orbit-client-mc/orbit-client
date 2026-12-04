package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The {@code const} lines a pack uses to say how its colour buffers are made and cleared. */
class BufferSettingsTest {

	private static BufferSettings parse(String... sources) {
		return BufferSettings.parse(List.of(sources));
	}

	@Test
	void buffersAreRgba8AndClearedEveryFrameWhenThePackSaysNothing() {
		BufferSettings settings = parse("void main() {}");

		for (int buffer = 0; buffer < BufferSettings.COUNT; buffer++) {
			assertThat(settings.format(buffer)).isEqualTo(BufferFormat.RGBA8);
			assertThat(settings.clears(buffer)).isTrue();
			assertThat(settings.clearColor(buffer)).isEmpty();
			assertThat(settings.mipmaps(buffer)).isFalse();
		}
		assertThat(settings.problems()).isEmpty();
	}

	@Test
	void readsTheFormatOfABufferByItsNumberOrItsOldName() {
		BufferSettings settings = parse("""
			const int colortex0Format = RGBA16;
			const int colortex3Format = R11F_G11F_B10F;
			const int gaux1Format = RGBA16F;
			const int gnormalFormat = RGB10_A2;
			""");

		assertThat(settings.format(0)).isEqualTo(BufferFormat.RGBA16);
		assertThat(settings.format(3)).isEqualTo(BufferFormat.R11F_G11F_B10F);
		assertThat(settings.format(4)).isEqualTo(BufferFormat.RGBA16F);
		assertThat(settings.format(2)).isEqualTo(BufferFormat.RGB10_A2);
		assertThat(settings.format(1)).isEqualTo(BufferFormat.RGBA8);
	}

	@Test
	void readsDeclarationsThatAreInsideABlockCommentTheWaySildursWritesThem() {
		BufferSettings settings = parse("""
			/* Don't remove me
			const int colortex0Format = RGBA16;
			const int gaux4Format = R11F_G11F_B10F;
			-----------------------------------------*/
			void main() {}
			""");

		assertThat(settings.format(0)).isEqualTo(BufferFormat.RGBA16);
		assertThat(settings.format(7)).isEqualTo(BufferFormat.R11F_G11F_B10F);
	}

	@Test
	void ignoresADeclarationThatIsCommentedOutWithTwoSlashes() {
		BufferSettings settings = parse("//const int colortex0Format = RGBA16;\nvoid main() {}\n");

		assertThat(settings.format(0)).isEqualTo(BufferFormat.RGBA8);
	}

	@Test
	void readsTheDeclarationWithOrWithoutConstAndWithATrailingComment() {
		BufferSettings settings = parse("int colortex1Format = RG16; // normals\nconst   int colortex2Format=R8 ;\n");

		assertThat(settings.format(1)).isEqualTo(BufferFormat.RG16);
		assertThat(settings.format(2)).isEqualTo(BufferFormat.R8);
	}

	@Test
	void readsWhetherABufferIsClearedAndWithWhichColour() {
		BufferSettings settings = parse("""
			const bool gaux4Clear = false;
			const bool colortex2Clear = true;
			const vec4 colortex1ClearColor = vec4(1.0, 0.5, 0.0, 1.0);
			const vec4 colortex3ClearColor = vec4(0.25);
			""");

		assertThat(settings.clears(7)).isFalse();
		assertThat(settings.clears(2)).isTrue();
		assertThat(settings.clearColor(1)).contains(new float[] {1.0F, 0.5F, 0.0F, 1.0F});
		assertThat(settings.clearColor(3)).contains(new float[] {0.25F, 0.25F, 0.25F, 0.25F});
		assertThat(settings.clearColor(0)).isEmpty();
	}

	@Test
	void readsWhichBuffersNeedMipmaps() {
		BufferSettings settings = parse("const bool colortex7MipmapEnabled = true;\nconst bool gaux1MipmapEnabled = true;\n"
			+ "const bool colortex2MipmapEnabled = false;\n");

		assertThat(settings.mipmaps(7)).isTrue();
		assertThat(settings.mipmaps(4)).isTrue();
		assertThat(settings.mipmaps(2)).isFalse();
		assertThat(settings.mipmaps(0)).isFalse();
	}

	@Test
	void aFormatThatCannotBeUsedAsABufferKeepsRgba8AndIsNoted() {
		BufferSettings settings = parse("const int colortex0Format = RGBA32UI;\nconst int colortex1Format = NOT_A_FORMAT;\n");

		assertThat(settings.format(0)).isEqualTo(BufferFormat.RGBA8);
		assertThat(settings.format(1)).isEqualTo(BufferFormat.RGBA8);
		assertThat(settings.problems()).hasSize(2);
	}

	@Test
	void buffersBeyondTheOnesThisRendererHasAreIgnoredWithoutAnError() {
		BufferSettings settings = parse("const int colortex9Format = RGBA16;\nconst bool colortex12Clear = false;\n");

		for (int buffer = 0; buffer < BufferSettings.COUNT; buffer++) {
			assertThat(settings.format(buffer)).isEqualTo(BufferFormat.RGBA8);
			assertThat(settings.clears(buffer)).isTrue();
		}
		assertThat(settings.problems()).isEmpty();
	}

	@Test
	void aBadValueIsNotedAndTheDefaultKept() {
		BufferSettings settings = parse("const bool colortex1Clear = maybe;\nconst vec4 colortex2ClearColor = vec4(1.0, 2.0);\n");

		assertThat(settings.clears(1)).isTrue();
		assertThat(settings.clearColor(2)).isEmpty();
		assertThat(settings.problems()).hasSize(2);
	}

	@Test
	void theFirstProgramToDeclareABufferWinsWhenTwoDisagree() {
		BufferSettings settings = parse("const int colortex0Format = RGBA16;\n", "const int colortex0Format = RGBA16F;\n");

		assertThat(settings.format(0)).isEqualTo(BufferFormat.RGBA16);
	}

	@Test
	void everyFormatNamedHereIsOneTheGraphicsCardCanDrawInto() {
		for (BufferFormat format : BufferFormat.values()) {
			assertThat(BufferFormat.named(format.name())).contains(format);
			assertThat(format.glInternalFormat()).isPositive();
		}
	}

	@Test
	void aHostileFileOfDeclarationsIsReadInLinearTime() {
		StringBuilder text = new StringBuilder();
		for (int i = 0; i < 20_000; i++) {
			text.append("const int colortex").append(i % 8).append("Format = RGBA16; const const const\n");
		}

		org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(5), () -> parse(text.toString()));
	}

	@Test
	void aLineOfSpacesAfterAnEqualsSignIsReadInLinearTime() {
		String source = ("const int colortex0Format = " + " ".repeat(115) + "x\n").repeat(20_000);

		BufferSettings settings = assertTimeoutPreemptively(Duration.ofSeconds(10), () -> parse(source));

		assertThat(settings.format(0)).isEqualTo(BufferFormat.RGBA8);
	}
}
