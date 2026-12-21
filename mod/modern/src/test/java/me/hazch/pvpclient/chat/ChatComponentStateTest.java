package me.hazch.pvpclient.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import sun.misc.Unsafe;

/**
 * A real chat built by its constructor (with the mixins applied) must have the client's own state ready: the first
 * message from a server reads it, and a failure there disconnects the player with "Network Protocol Error".
 */
class ChatComponentStateTest {

	@TempDir
	Path gameDirectory;

	@Test
	void aNewChatGivesItsStackerAndExtrasOnFirstUse() throws Exception {
		ChatComponent chat = new ChatComponent(minecraftIn(gameDirectory.toFile()));

		Object stacker = call(chat, "pvpclient$stacker");
		Object extras = call(chat, "pvpclient$extras");

		assertThat(stacker).isNotNull().isSameAs(call(chat, "pvpclient$stacker"));
		assertThat(extras).isNotNull().isSameAs(call(chat, "pvpclient$extras"));
	}

	/** Only the game directory is read by the chat's constructor, so a bare instance is enough. */
	private static Minecraft minecraftIn(File directory) throws Exception {
		Unsafe unsafe = unsafe();
		Minecraft minecraft = (Minecraft) unsafe.allocateInstance(Minecraft.class);
		Field gameDirectory = Minecraft.class.getDeclaredField("gameDirectory");
		unsafe.putObject(minecraft, unsafe.objectFieldOffset(gameDirectory), directory);
		return minecraft;
	}

	private static Unsafe unsafe() throws ReflectiveOperationException {
		Field field = Unsafe.class.getDeclaredField("theUnsafe");
		field.setAccessible(true);
		return (Unsafe) field.get(null);
	}

	private static Object call(Object owner, String name) throws ReflectiveOperationException {
		Method method = owner.getClass().getDeclaredMethod(name);
		method.setAccessible(true);
		return method.invoke(owner);
	}
}
