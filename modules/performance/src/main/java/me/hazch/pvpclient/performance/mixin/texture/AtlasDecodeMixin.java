package me.hazch.pvpclient.performance.mixin.texture;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import me.hazch.pvpclient.performance.texture.SpriteDecodes;
import net.minecraft.client.render.texture.TextureAtlas;
import net.minecraft.client.render.texture.TextureAtlasSprite;
import net.minecraft.client.render.texture.TextureUtil;
import net.minecraft.client.resource.Resource;
import net.minecraft.client.resource.manager.ResourceManager;
import net.minecraft.resource.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** The atlas' sprite PNGs decoded ahead on other cores, see {@link SpriteDecodes}. */
@Mixin(TextureAtlas.class)
abstract class AtlasDecodeMixin {

	private static final String LOAD_AND_STITCH = "loadAndStitch(Lnet/minecraft/client/resource/manager/ResourceManager;)V";

	@Shadow
	@Final
	private Map<String, TextureAtlasSprite> sourcedSprites;

	/** The prefetch of the load running now, if any. */
	@Unique
	private SpriteDecodes pvpclient$decodes;

	@Shadow
	private Identifier getResourceId(Identifier id, int mipLevel) {
		throw new AssertionError();
	}

	@WrapMethod(method = LOAD_AND_STITCH)
	private void pvpclient$prefetchSprites(ResourceManager manager, Operation<Void> original) {
		pvpclient$decodes = pvpclient$prefetch();
		try {
			original.call(manager);
		} finally {
			pvpclient$decodes = null;
		}
	}

	/** The sprites' base resources in the load's order (the same map, iterated the same way); none if a name is invalid. */
	@Unique
	private SpriteDecodes pvpclient$prefetch() {
		List<Identifier> order = new ArrayList<>(sourcedSprites.size());
		try {
			for (TextureAtlasSprite sprite : sourcedSprites.values()) {
				order.add(getResourceId(new Identifier(sprite.getName()), 0));
			}
		} catch (RuntimeException invalidName) {
			// The load itself fails on this name, as in vanilla; nothing to prefetch for it.
			return null;
		}
		return new SpriteDecodes(order, TextureUtil::readImage);
	}

	@WrapOperation(
		method = LOAD_AND_STITCH,
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/resource/manager/ResourceManager;getResource(Lnet/minecraft/resource/Identifier;)Lnet/minecraft/client/resource/Resource;",
			ordinal = 0)
	)
	private Resource pvpclient$prefetchedResource(ResourceManager manager, Identifier id, Operation<Resource> original)
		throws IOException {
		SpriteDecodes decodes = pvpclient$decodes;
		if (decodes == null) {
			return original.call(manager, id);
		}
		return decodes.lookup(id, next -> original.call(manager, next));
	}

	@WrapOperation(
		method = LOAD_AND_STITCH,
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/render/texture/TextureUtil;readImage(Ljava/io/InputStream;)Ljava/awt/image/BufferedImage;",
			ordinal = 0)
	)
	private BufferedImage pvpclient$prefetchedImage(InputStream stream, Operation<BufferedImage> original) throws IOException {
		SpriteDecodes decodes = pvpclient$decodes;
		if (decodes == null) {
			return original.call(stream);
		}
		return decodes.decode(stream, original::call);
	}
}
