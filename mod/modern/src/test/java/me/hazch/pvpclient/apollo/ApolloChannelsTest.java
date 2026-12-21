package me.hazch.pvpclient.apollo;

import static org.assertj.core.api.Assertions.assertThat;

import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ApolloChannelsTest {

	@BeforeAll
	static void registerThePayloadTypes() {
		ApolloChannels.install();
	}

	private static FriendlyByteBuf bytes(int count) {
		FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer(count));
		for (int i = 0; i < count; i++) {
			buf.writeByte(i);
		}
		return buf;
	}

	@Test
	void listensOnTheChannelsServersExpect() {
		assertThat(ApolloChannels.PROTOBUF.id()).hasToString("lunar:apollo");
		assertThat(ApolloChannels.JSON.id()).hasToString("apollo:json");
	}

	@Test
	void knowingThePayloadTypesAnnouncesNoChannelToAnyServer() {
		assertThat(ClientPlayNetworking.getGlobalReceivers())
			.doesNotContain(ApolloChannels.PROTOBUF.id(), ApolloChannels.JSON.id());
	}

	@Test
	void theRegisteredCodecDiscardsWhatArrivesBeforeTheClientListens() {
		FriendlyByteBuf buf = bytes(10);

		CustomPacketPayload payload = ApolloChannels.codec(ApolloChannels.JSON).decode(buf);

		assertThat(payload).isInstanceOf(DiscardedPayload.class);
		assertThat(buf.readableBytes()).isZero();
	}

	@Test
	void skipsWhatArrivesWhileNotListeningAsADiscardedPayload() {
		FriendlyByteBuf buf = bytes(10);

		CustomPacketPayload payload = ApolloChannels.read(ApolloChannels.PROTOBUF, buf, false);

		assertThat(payload).isInstanceOf(DiscardedPayload.class);
		assertThat(payload.type().id()).isEqualTo(ApolloChannels.PROTOBUF.id());
		assertThat(buf.readableBytes()).isZero();
	}

	@Test
	void copiesEveryByteOfAMessageThatFits() {
		FriendlyByteBuf buf = bytes(3);

		CustomPacketPayload payload = ApolloChannels.read(ApolloChannels.JSON, buf, true);

		assertThat(payload).isInstanceOfSatisfying(ApolloPayload.class, apollo -> {
			assertThat(apollo.data()).containsExactly(0, 1, 2);
			assertThat(apollo.type()).isEqualTo(ApolloChannels.JSON);
		});
		assertThat(buf.readableBytes()).isZero();
	}

	@Test
	void skipsAMessageLargerThanTheLimitWithoutCopyingIt() {
		int size = ApolloPayload.MAX_BYTES + 1;
		FriendlyByteBuf buf = bytes(size);

		CustomPacketPayload payload = ApolloChannels.read(ApolloChannels.PROTOBUF, buf, true);

		assertThat(payload).isInstanceOfSatisfying(ApolloPayload.class, apollo -> {
			assertThat(apollo.isOversized()).isTrue();
			assertThat(apollo.size()).isEqualTo(size);
		});
		assertThat(buf.readableBytes()).isZero();
	}

	@Test
	void anEmptyMessageIsReadAsNoBytes() {
		CustomPacketPayload payload = ApolloChannels.read(ApolloChannels.JSON, bytes(0), true);

		assertThat(payload).isInstanceOfSatisfying(ApolloPayload.class, apollo -> assertThat(apollo.data()).isEmpty());
	}
}
