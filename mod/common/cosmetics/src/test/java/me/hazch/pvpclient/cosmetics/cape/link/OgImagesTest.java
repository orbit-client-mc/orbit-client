package me.hazch.pvpclient.cosmetics.cape.link;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class OgImagesTest {

	@Test
	void findsTheImageTheTenorPageNames() {
		String page = """
			<html><head>
			<meta class="dynamic" name="twitter:image" content="https://media1.tenor.com/m/X/other.gif">
			<meta class="dynamic" property="og:image" content="https://media1.tenor.com/m/X/cat.gif">
			<meta class="dynamic" property="og:image:type" content="image/gif">
			""";

		assertThat(OgImages.in(page)).containsExactly("https://media1.tenor.com/m/X/cat.gif");
	}

	@Test
	void keepsThemInOrderAsTheGiphyPageListsThem() {
		String page = """
			<meta property="og:image" content="https://media3.giphy.com/media/a/giphy.webp"/>
			<meta property="og:image:type" content="image/webp"/>
			<meta property="og:image" content="https://media3.giphy.com/media/a/giphy.gif"/>
			<meta name="twitter:image" content="https://media3.giphy.com/media/a/giphy_s.gif"/>
			""";

		assertThat(OgImages.in(page)).containsExactly("https://media3.giphy.com/media/a/giphy.webp",
			"https://media3.giphy.com/media/a/giphy.gif");
	}

	@Test
	void readsTheAttributesInAnyOrderAndDecodesAmpersands() {
		String page = "<meta content='https://i.giphy.com/a.gif?x=1&amp;y=2' property='og:image' />";

		assertThat(OgImages.in(page)).containsExactly("https://i.giphy.com/a.gif?x=1&y=2");
	}

	@Test
	void aPageWithoutOneGivesNothing() {
		assertThat(OgImages.in("<html><meta property=\"og:title\" content=\"x\"><meta property=\"og:image\">"))
			.isEmpty();
		assertThat(OgImages.in("<meta property=\"og:image\" content=\"https://i.giphy.com/cut")).isEmpty();
	}

	@Test
	void aHostilePageIsReadQuickly() {
		String page = "<meta " + "a".repeat(500_000) + "<meta ".repeat(80_000) + "property=".repeat(10_000);

		long started = System.nanoTime();
		assertThat(OgImages.in(page)).isEmpty();

		assertThat(System.nanoTime() - started).isLessThan(5_000_000_000L);
	}
}
