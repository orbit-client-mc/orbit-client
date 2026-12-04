package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class SourceFinalizerHardeningTest {

	@Test
	void controlCharactersBecomeSpacesButTabsAndLineEndsStay() {
		String source = "#version 120\nvoid main() {\u0000\u001b\u007f}\t// ok\r\n";
		String result = SourceFinalizer.finish(source, Map.of()).source();
		assertThat(result).doesNotContain("\u0000").doesNotContain("\u001b").doesNotContain("\u007f");
		assertThat(result).contains("void main() {   }\t// ok");
	}

	@Test
	void cleanSourceIsNotChanged() {
		String source = "#version 120\nvoid main() {}\n";
		assertThat(SourceFinalizer.finish(source, Map.of()).source()).isEqualTo(source);
	}
}
