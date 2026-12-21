package me.hazch.pvpclient.waypoints;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;

import net.minecraft.client.multiplayer.ClientHandshakePacketListenerImpl;
import org.junit.jupiter.api.Test;

/** Loading the login listener applies its mixin, which fails here if its target moved. */
class WaypointsMixinsTest {

	@Test
	void connectionsOpenedByATransferAreNoted() {
		assertThat(Arrays.stream(ClientHandshakePacketListenerImpl.class.getDeclaredMethods()).map(Method::getName))
			.anyMatch(name -> name.contains("pvpclient$noteTransfer"));
	}
}
