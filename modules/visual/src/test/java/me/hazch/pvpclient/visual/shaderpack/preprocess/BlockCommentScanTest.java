package me.hazch.pvpclient.visual.shaderpack.preprocess;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import org.junit.jupiter.api.Test;

/** Where a line leaves off with regard to block comments, which decides whether the next line's directives count. */
class BlockCommentScanTest {

	@Test
	void aLineThatOpensABlockCommentAndNeverClosesItEndsInsideOne() {
		assertThat(IncludeExpander.endsInsideBlockComment("float x; /* open", false)).isTrue();
	}

	@Test
	void aBlockCommentThatClosesOnTheSameLineLeavesNoneOpen() {
		assertThat(IncludeExpander.endsInsideBlockComment("a /* b */ c", false)).isFalse();
	}

	@Test
	void aLineCommentHidesAnOpeningThatFollowsIt() {
		assertThat(IncludeExpander.endsInsideBlockComment("a // /* not a comment", false)).isFalse();
	}

	@Test
	void aLineCommentInsideABlockCommentHidesNothing() {
		assertThat(IncludeExpander.endsInsideBlockComment("/* a // b */ c /* d", false)).isTrue();
		assertThat(IncludeExpander.endsInsideBlockComment("/* a // b */ c // /* d", false)).isFalse();
	}

	@Test
	void aLineThatStartsInsideACommentEndsOutsideWhenItClosesIt() {
		assertThat(IncludeExpander.endsInsideBlockComment("still comment */ code", true)).isFalse();
		assertThat(IncludeExpander.endsInsideBlockComment("still comment", true)).isTrue();
	}

	@Test
	void aLineOfThousandsOfCommentsIsScannedInLinearTime() {
		String line = "/* */ ".repeat(300_000);

		boolean inside = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> IncludeExpander.endsInsideBlockComment(line, false));

		assertThat(inside).isFalse();
	}
}
