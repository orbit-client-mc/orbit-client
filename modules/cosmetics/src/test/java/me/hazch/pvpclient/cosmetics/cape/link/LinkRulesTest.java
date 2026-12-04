package me.hazch.pvpclient.cosmetics.cape.link;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;

import me.hazch.pvpclient.cosmetics.cape.CapeRejectedException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LinkRulesTest {

	private final LinkRules rules = LinkRules.TRUSTED;

	@ParameterizedTest
	@ValueSource(strings = {
		"https://tenor.com/view/dancing-cat-gif-6175276899638972005",
		"https://media1.tenor.com/m/VbL9n0ioDmUAAAAC/dancing-cat.gif",
		"https://giphy.com/gifs/KEhWVzBJUJwo9d9hWd",
		"https://media3.giphy.com/media/KEhWVzBJUJwo9d9hWd/giphy.gif?cid=1&rid=giphy.gif",
		"https://i.giphy.com/media/KEhWVzBJUJwo9d9hWd/giphy.gif",
		"https://i.imgur.com/abc123.png",
		"https://i.pinimg.com/originals/aa/bb/cc.jpg",
		"  https://i.imgur.com/abc123.png\n",
		"HTTPS://I.IMGUR.COM/abc123.png",
		"https://i.imgur.com:443/abc123.png",
		"https://tenor.com/view/let's-go-gif-2454019792788457306",
	})
	void acceptsLinksToTheTrustedSites(String link) throws Exception {
		assertThat(rules.parse(link)).isNotNull();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"http://i.imgur.com/abc.png",
		"ftp://i.imgur.com/abc.png",
		"file:///C:/Windows/win.ini",
		"https://tenor.com.evil.net/a.gif",
		"https://eviltenor.com/a.gif",
		"https://evil.net/tenor.com/a.gif",
		"https://tenor.com@evil.net/a.gif",
		"https://user:pass@i.imgur.com/a.png",
		"https://i.imgur.com:8443/a.png",
		"https://127.0.0.1/a.png",
		"https://localhost/a.png",
		"https://i.imgur.com\\@evil.net/a.png",
		"https:i.imgur.com/a.png",
		"//i.imgur.com/a.png",
		"i.imgur.com/a.png",
		"https://i.imgur.com/a b.png",
		"https://i.imgur.cоm/a.png",
		"not a link",
		"",
	})
	void refusesEverythingElse(String link) {
		assertThatThrownBy(() -> rules.parse(link)).isInstanceOf(CapeRejectedException.class);
	}

	/** Whatever was on the clipboard, a password say, must not end up in the log with the error. */
	@ParameterizedTest
	@ValueSource(strings = {"hunter2 is my password", "line one\nline two", "https://[secret", "secret%"})
	void aRefusedTextIsNotKeptWithTheError(String clipboard) {
		assertThatThrownBy(() -> rules.parse(clipboard)).isInstanceOf(CapeRejectedException.class)
			.hasNoCause().hasMessageNotContaining("secret").hasMessageNotContaining("hunter2")
			.hasMessageNotContaining("line");
	}

	@Test
	void refusesNothingAndVeryLongText() {
		assertThatThrownBy(() -> rules.parse(null)).isInstanceOf(CapeRejectedException.class);
		assertThatThrownBy(() -> rules.parse("https://i.imgur.com/" + "a".repeat(LinkRules.MAX_LINK_LENGTH)))
			.isInstanceOf(CapeRejectedException.class);
	}

	@Test
	void onlyTheSitesWithPagesAreAskedForOne() {
		assertThat(rules.isPage(URI.create("https://tenor.com/view/x"))).isTrue();
		assertThat(rules.isPage(URI.create("https://www.giphy.com/gifs/x"))).isTrue();
		assertThat(rules.isPage(URI.create("https://i.imgur.com/x.png"))).isFalse();
		assertThat(rules.isMedia(URI.create("https://media1.tenor.com/m/x.gif"))).isTrue();
		assertThat(rules.isMedia(URI.create("https://tenor.com/x.gif"))).isFalse();
	}

	@Test
	void anImgurVideoLinkIsAskedForAsAGif() throws Exception {
		assertThat(rules.parse("https://i.imgur.com/abc123.gifv"))
			.isEqualTo(URI.create("https://i.imgur.com/abc123.gif"));
	}
}
