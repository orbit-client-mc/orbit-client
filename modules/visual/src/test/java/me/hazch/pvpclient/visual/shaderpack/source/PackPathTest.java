package me.hazch.pvpclient.visual.shaderpack.source;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PackPathTest {

	@Test
	void normalizesSlashesAndDots() {
		assertThat(PackPath.normalize("shaders\\lib/./a.glsl")).contains("shaders/lib/a.glsl");
	}

	@Test
	void collapsesParentSegmentsInsideThePack() {
		assertThat(PackPath.normalize("shaders/lib/../final.fsh")).contains("shaders/final.fsh");
	}

	@Test
	void rejectsPathsThatClimbOutOfThePack() {
		assertThat(PackPath.normalize("../secret.txt")).isEmpty();
		assertThat(PackPath.normalize("shaders/../../secret.txt")).isEmpty();
	}

	@Test
	void rejectsAbsoluteAndDrivePaths() {
		assertThat(PackPath.normalize("/etc/passwd")).isEmpty();
		assertThat(PackPath.normalize("C:/Windows/win.ini")).isEmpty();
	}

	@Test
	void rejectsEmptyAndNullPaths() {
		assertThat(PackPath.normalize("")).isEmpty();
		assertThat(PackPath.normalize(null)).isEmpty();
	}

	@Test
	void rejectsNamesWindowsWouldMisreadOnEverySystem() {
		String[] unsafe = {
			"shaders/x?.glsl", "shaders/a<b.fsh", "shaders/a>b", "shaders/a\"b", "shaders/a|b", "shaders/a*b",
			"shaders/trailing ", "shaders/trailing.", "shaders/...", "shaders/CON", "shaders/nul.txt", "shaders/Com1.glsl",
			"shaders/lpt9", "shaders/aux.fsh", "shaders/control\u0001.fsh", "shaders/nul\0.fsh"
		};
		for (String path : unsafe) {
			assertThat(PackPath.normalize(path)).as(path).isEmpty();
		}
	}

	@Test
	void keepsNamesThatOnlyLookLikeReservedOnes() {
		for (String path : new String[] {"shaders/console.glsl", "shaders/com10.glsl", "shaders/aux2.fsh", "shaders/my.con"}) {
			assertThat(PackPath.normalize(path)).as(path).contains(path);
		}
	}

	@Test
	void relativeIncludeResolvesFromTheIncludingFolder() {
		assertThat(PackPath.resolveInclude("shaders/lib/a.glsl", "const.inc")).contains("shaders/lib/const.inc");
		assertThat(PackPath.resolveInclude("shaders/lib/a.glsl", "../common.inc")).contains("shaders/common.inc");
	}

	@Test
	void absoluteIncludeResolvesFromTheShadersFolder() {
		assertThat(PackPath.resolveInclude("shaders/lib/a.glsl", "/world-55/lib.inc")).contains("shaders/world-55/lib.inc");
	}

	@Test
	void includeCannotEscapeThePack() {
		assertThat(PackPath.resolveInclude("shaders/a.glsl", "../../outside.inc")).isEmpty();
	}
}
