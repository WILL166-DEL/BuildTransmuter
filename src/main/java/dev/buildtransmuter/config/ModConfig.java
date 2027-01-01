package dev.buildtransmuter.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import org.slf4j.Logger;

/** Read once at startup from config/buildtransmuter.json. The server's copy is the one that counts. */
public class ModConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	// Scanning limits
	public int maxScanVolume = 65536;
	public int maxScannedBlocks = 16384;
	public int maxRadius = 16;
	public int cellsPerTick = 2048;

	// Remote
	public int remoteRange = 128;
	public int maxRegionDistance = 64;
	public int cooldownSeconds = 10;

	// Conversion
	public boolean consumeBlocksByDefault = true;
	public int maxOutputStacks = 6;
	public double minMaterialShare = 0.10;
	public double[] tierMultipliers = {0.70, 0.80, 0.85, 0.90};
	public double complexityBonus = 0.10;

	// Safety
	public boolean conserveValue = true;
	public boolean blueprintGivesItems = false;
	public int rememberedBlueprints = 64;
	public boolean ownerOnly = true;
	public boolean respectBreakProtection = true;

	// Feedback
	public boolean scanParticles = true;
	public boolean scanSounds = true;

	// Deathmatch
	public boolean deathmatchEnabled = true;
	public int deathmatchMinutes = 30;
	public boolean deathmatchRepeats = false;
	public int deathmatchMinPlayers = 1;
	public int arenaSize = 100;
	public int arenaFinalSize = 8;
	public int arenaShrinkSeconds = 300;
	public int arenaGraceSeconds = 10;
	public double arenaBorderDamage = 2.0;
	public int suddenDeathSeconds = 60;
	public boolean losersDropItems = false;

	public static ModConfig load(Path file, Logger logger) {
		ModConfig config = new ModConfig();

		if (Files.exists(file)) {
			try {
				ModConfig loaded = GSON.fromJson(Files.readString(file), ModConfig.class);

				if (loaded != null) {
					config = loaded;
				}
			} catch (IOException | JsonParseException e) {
				// Keep the broken file so the player can repair it instead of losing their settings.
				logger.error("Could not read {}, using default settings", file, e);
				return config;
			}
		}

		config.sanitize();

		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, GSON.toJson(config));
		} catch (IOException e) {
			logger.warn("Could not write {}", file, e);
		}

		return config;
	}

	private void sanitize() {
		this.maxScanVolume = Math.clamp(this.maxScanVolume, 1, 1_000_000);
		this.maxScannedBlocks = Math.clamp(this.maxScannedBlocks, 1, 131_072);
		this.maxRadius = Math.clamp(this.maxRadius, 1, 64);
		this.cellsPerTick = Math.clamp(this.cellsPerTick, 16, 65_536);
		this.remoteRange = Math.clamp(this.remoteRange, 4, 4096);
		this.maxRegionDistance = Math.clamp(this.maxRegionDistance, 4, 512);
		this.cooldownSeconds = Math.clamp(this.cooldownSeconds, 0, 86_400);
		this.maxOutputStacks = Math.clamp(this.maxOutputStacks, 1, 9);
		this.minMaterialShare = Math.clamp(this.minMaterialShare, 0.0, 1.0);
		this.complexityBonus = Math.clamp(this.complexityBonus, 0.0, 10.0);
		this.rememberedBlueprints = Math.clamp(this.rememberedBlueprints, 0, 4096);

		this.deathmatchMinutes = Math.clamp(this.deathmatchMinutes, 1, 1440);
		this.deathmatchMinPlayers = Math.clamp(this.deathmatchMinPlayers, 1, 100);
		this.arenaSize = Math.clamp(this.arenaSize, 30, 100);
		this.arenaFinalSize = Math.clamp(this.arenaFinalSize, 1, this.arenaSize);
		this.arenaShrinkSeconds = Math.clamp(this.arenaShrinkSeconds, 5, 3600);
		this.arenaGraceSeconds = Math.clamp(this.arenaGraceSeconds, 0, 300);
		this.arenaBorderDamage = Math.clamp(this.arenaBorderDamage, 0.0, 100.0);
		this.suddenDeathSeconds = Math.clamp(this.suddenDeathSeconds, 0, 3600);

		if (this.tierMultipliers == null || this.tierMultipliers.length != 4) {
			this.tierMultipliers = new double[] {0.70, 0.80, 0.85, 0.90};
		}

		for (int i = 0; i < 4; i++) {
			this.tierMultipliers[i] = Math.clamp(this.tierMultipliers[i], 0.0, 100.0);
		}
	}
}
