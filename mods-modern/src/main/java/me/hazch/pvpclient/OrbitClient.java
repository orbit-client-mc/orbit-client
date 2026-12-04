package me.hazch.pvpclient;

import java.util.LinkedHashMap;
import java.util.Map;

import me.hazch.pvpclient.core.CoreBootstrap;
import me.hazch.pvpclient.measure.MeasureTarget;
import me.hazch.pvpclient.measure.MeterCommands;
import me.hazch.pvpclient.nametags.NameTagCommands;
import me.hazch.pvpclient.nametags.NameTagTarget;
import me.hazch.pvpclient.probe.CostProbes;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class OrbitClient implements ClientModInitializer {
	private static final String MOD_ID = "pvpclient";
	private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitializeClient() {
		CoreBootstrap.start();
		NameTagCommands.register();
		Map<String, MeasureTarget> targets = new LinkedHashMap<>();
		targets.put("nombres", new NameTagTarget());
		targets.putAll(CostProbes.targets());
		MeterCommands.register(targets);
		FabricLoader.getInstance().getModContainer(MOD_ID).ifPresent(mod -> LOGGER.info(
				"{} {} cargado", mod.getMetadata().getName(), mod.getMetadata().getVersion().getFriendlyString()));
	}
}
