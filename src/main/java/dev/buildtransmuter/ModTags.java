package dev.buildtransmuter;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

public final class ModTags {
	/** Blocks the scanner walks past: never counted, never consumed. */
	public static final TagKey<Block> SCAN_IGNORED = TagKey.create(Registries.BLOCK, BuildTransmuter.id("scan_ignored"));

	private ModTags() {
	}
}
