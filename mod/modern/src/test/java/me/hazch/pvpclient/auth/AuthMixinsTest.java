package me.hazch.pvpclient.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;

import com.mojang.realmsclient.RealmsAvailability;
import com.mojang.realmsclient.client.RealmsClient;
import me.hazch.pvpclient.mixin.AccountMinecraftAccessor;
import me.hazch.pvpclient.mixin.AccountRealmsAvailabilityAccessor;
import me.hazch.pvpclient.mixin.AccountRealmsClientAccessor;
import net.minecraft.client.Minecraft;
import org.junit.jupiter.api.Test;

/** Loading the game classes applies the account switcher's mixins, which fails here if a target moved. */
class AuthMixinsTest {

	private static final String PACK_DOWNLOADER = "net.minecraft.client.resources.server.DownloadedPackSource$4";

	private static String[] methodNames(Class<?> type) {
		return Arrays.stream(type.getDeclaredMethods()).map(Method::getName).toArray(String[]::new);
	}

	@Test
	void theAccountAndWhatIsBuiltFromItCanBeReplaced() {
		assertThat(AccountMinecraftAccessor.class).isAssignableFrom(Minecraft.class);
		assertThat(methodNames(Minecraft.class))
			.anyMatch(name -> name.contains("pvpclient$setUser"))
			.anyMatch(name -> name.contains("pvpclient$setProfileKeyPairManager"))
			.anyMatch(name -> name.contains("pvpclient$setUserPropertiesFuture"));
	}

	@Test
	void theServicesDiscoveryIsKeptAtStartUp() {
		assertThat(methodNames(Minecraft.class)).anyMatch(name -> name.contains("pvpclient$keepDiscovery"));
	}

	@Test
	void theRealmsClientCanBeDropped() {
		// A static accessor is renamed in the target; calling it proves the interface reaches it.
		AccountRealmsClientAccessor.pvpclient$setInstance(null);

		assertThat(methodNames(RealmsClient.class))
			.anyMatch(name -> name.contains("setInstance") && name.contains("pvpclient"));
	}

	@Test
	void theRealmsAvailabilityCheckCanBeDropped() {
		AccountRealmsAvailabilityAccessor.pvpclient$setCheck(null);

		assertThat(methodNames(RealmsAvailability.class))
			.anyMatch(name -> name.contains("setCheck") && name.contains("pvpclient"));
	}

	@Test
	void packDownloadsNameTheAccountInUse() throws ClassNotFoundException {
		Class<?> downloader = Class.forName(PACK_DOWNLOADER, false, Minecraft.class.getClassLoader());

		assertThat(methodNames(downloader))
			.anyMatch(name -> name.contains("pvpclient$currentName"))
			.anyMatch(name -> name.contains("pvpclient$currentId"));
	}
}
