package me.hazch.pvpclient.network.srv;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ServerAddressResolverTest {

	@Test
	void parsesSrvRecordAndStripsTrailingDot() {
		assertThat(SrvRecord.parse("0 5 25565 play.battle.rip.")).contains(new SrvRecord("play.battle.rip", 25565));
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "0 5 25565", "0 5 notaport host.", "0 5 0 host.", "0 5 70000 host.", "0 5 25565 ."})
	void rejectsMalformedSrvRecords(String value) {
		assertThat(SrvRecord.parse(value)).isEmpty();
	}

	@Test
	void usesSrvTargetWhenRecordExists() {
		ServerAddressResolver resolver = new ServerAddressResolver(host -> Optional.of(new SrvRecord("play.battle.rip", 25570)));

		assertThat(resolver.resolve("battle.rip")).containsExactly("play.battle.rip", "25570");
	}

	@Test
	void fallsBackToDefaultPortWithoutSrvRecord() {
		ServerAddressResolver resolver = new ServerAddressResolver(host -> Optional.empty());

		assertThat(resolver.resolve("mc.example.net")).containsExactly("mc.example.net", "25565");
	}

	@ParameterizedTest
	@ValueSource(strings = {"127.0.0.1", "192.168.1.20", "localhost", "::1", "2001:db8::1"})
	void skipsDnsLookupForLiteralAddresses(String address) {
		List<String> lookedUp = new ArrayList<>();
		ServerAddressResolver resolver = new ServerAddressResolver(host -> {
			lookedUp.add(host);
			return Optional.empty();
		});

		assertThat(resolver.resolve(address)).containsExactly(address, "25565");
		assertThat(lookedUp).isEmpty();
	}
}
