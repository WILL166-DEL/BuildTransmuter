package dev.buildtransmuter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.resource.v1.DataResourceLoader;
import net.fabricmc.loader.api.FabricLoader;

import dev.buildtransmuter.config.ModConfig;
import dev.buildtransmuter.data.TransmuteData;
import dev.buildtransmuter.deathmatch.Deathmatch;
import dev.buildtransmuter.deathmatch.DeathmatchCommand;
import dev.buildtransmuter.net.ModNetworking;

public class BuildTransmuter implements ModInitializer {
	public static final String MOD_ID = "buildtransmuter";
	public static final Logger LOGGER = LoggerFactory.getLogger("BuildTransmuter");

	private static ModConfig config = new ModConfig();

	@Override
	public void onInitialize() {
		config = ModConfig.load(FabricLoader.getInstance().getConfigDir().resolve(MOD_ID + ".json"), LOGGER);

		ModContent.initialize();
		ModNetworking.initialize();
		Deathmatch.initialize();
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> DeathmatchCommand.register(dispatcher));
		DataResourceLoader.get().registerReloadListener(id("transmute_data"), (ResourceManagerReloadListener) TransmuteData::reload);
	}

	public static ModConfig config() {
		return config;
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
