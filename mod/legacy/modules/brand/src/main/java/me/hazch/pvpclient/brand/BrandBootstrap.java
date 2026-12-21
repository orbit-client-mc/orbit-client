package me.hazch.pvpclient.brand;

import net.ornithemc.osl.branding.api.BrandingContext;
import net.ornithemc.osl.branding.api.BrandingPatchEvents;
import net.ornithemc.osl.branding.api.Operation;
import net.ornithemc.osl.entrypoints.api.client.ClientModInitializer;

/**
 * "· Orbit client" after the version in the title screen's bottom-left corner, through OSL's branding API so it
 * lands after OSL's own parts (such as "/Fabric") instead of in the middle of them. The F3 overlay is left alone.
 */
public final class BrandBootstrap implements ClientModInitializer {

	private static final String COMPONENT = "pvpclient-brand|name";

	@Override
	public void initClient() {
		BrandingPatchEvents.REGISTER_MODIFIER_COMPONENT.register(registry ->
			registry.register(BrandingContext.TITLE_SCREEN, COMPONENT, Operation.APPEND, Brand.VERSION_SUFFIX));
	}
}
