package me.hazch.pvpclient.security.mixin.client;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.security.SecurityLog;
import me.hazch.pvpclient.security.guard.PngHeader;
import net.minecraft.client.gui.widget.ServerListEntryWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Checks the declared size of a server icon before decoding it. Vanilla decodes first and validates 64x64
 * afterwards, so a tiny PNG declaring huge dimensions can exhaust memory from the server list.
 */
@Mixin(ServerListEntryWidget.class)
abstract class ServerListEntryWidgetMixin {

	private static final int ICON_SIZE = 64;

	@WrapOperation(
		method = "loadServerIcon",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/texture/TextureUtil;readImage(Ljava/io/InputStream;)Ljava/awt/image/BufferedImage;")
	)
	private BufferedImage pvpclient$checkIconHeader(InputStream stream, Operation<BufferedImage> original) throws IOException {
		stream.mark(PngHeader.HEADER_BYTES);
		byte[] header = stream.readNBytes(PngHeader.HEADER_BYTES);
		stream.reset();
		if (!PngHeader.hasSize(header, ICON_SIZE, ICON_SIZE)) {
			SecurityLog.rejected("server-icon", "server icon is not a {}x{} PNG", ICON_SIZE, ICON_SIZE);
			// Vanilla catches this, logs it and clears the icon.
			throw new IOException("Server icon is not a 64x64 PNG");
		}
		return original.call(stream);
	}
}
