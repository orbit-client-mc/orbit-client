package me.hazch.pvpclient.network;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;

import net.minecraft.network.Connection;
import net.minecraft.network.PacketProcessor;
import org.junit.jupiter.api.Test;

/** Loading the connection and the game thread's packet queue applies their mixins, which fails here if a target moved. */
class NetworkMixinsTest {

	private static String[] methodNames(Class<?> type) {
		return Arrays.stream(type.getDeclaredMethods()).map(Method::getName).toArray(String[]::new);
	}

	@Test
	void everyPlayPacketIsTimestamped() {
		assertThat(methodNames(Connection.class)).anyMatch(name -> name.contains("pvpclient$timestamp"));
	}

	@Test
	void theWaitForTheGameThreadIsMeasured() {
		assertThat(methodNames(PacketProcessor.class))
			.anyMatch(name -> name.contains("pvpclient$noteQueued"))
			.anyMatch(name -> name.contains("pvpclient$measureWait"));
	}
}
