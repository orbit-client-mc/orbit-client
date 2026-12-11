package me.hazch.pvpclient.security.guard;

import static org.assertj.core.api.Assertions.assertThat;

import me.hazch.pvpclient.security.guard.ResourcePackPolicy.Verdict;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

class ResourcePackPolicyTest {

	@ParameterizedTest
	@ValueSource(strings = {"https://cdn.example.net/pack.zip", "http://example.net/p.zip", "HTTPS://EXAMPLE.NET/P.ZIP"})
	void allowsHttpDownloads(String url) {
		assertThat(ResourcePackPolicy.evaluate(url, false)).isEqualTo(Verdict.REMOTE);
	}

	@ParameterizedTest
	@ValueSource(strings = {"file:///C:/Users/me/.ssh/id_rsa", "jar:file:/x.zip!/", "ftp://example.net/p.zip", "", "   ", "no-scheme"})
	void rejectsOtherSchemes(String url) {
		assertThat(ResourcePackPolicy.evaluate(url, false)).isEqualTo(Verdict.REJECT);
	}

	@Test
	void rejectsNullUrl() {
		assertThat(ResourcePackPolicy.evaluate(null, true)).isEqualTo(Verdict.REJECT);
	}

	@Test
	void allowsWorldPackOnlyInSingleplayer() {
		assertThat(ResourcePackPolicy.evaluate("level://My World/resources.zip", true)).isEqualTo(Verdict.LEVEL);
		assertThat(ResourcePackPolicy.evaluate("level://My World/resources.zip", false)).isEqualTo(Verdict.REJECT);
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"level://../../.minecraft/launcher_profiles.json",
		"level://world/../../options.txt",
		"level://../resources.zip",
		"level://C:/Windows/win.ini",
		"level:///etc/passwd",
		"level://world\\..\\..\\resources.zip",
		"level://world/sub/resources.zip",
		"level://world/other.zip",
		"level://",
	})
	void rejectsWorldPathsOutsideTheWorldFolder(String url) {
		assertThat(ResourcePackPolicy.evaluate(url, true)).isEqualTo(Verdict.REJECT);
	}
}
