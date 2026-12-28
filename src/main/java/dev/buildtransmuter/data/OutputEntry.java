package dev.buildtransmuter.data;

import java.util.Map;
import java.util.Optional;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import dev.buildtransmuter.BuildTransmuter;
import dev.buildtransmuter.core.OutputSelector;

/** One concrete item the machine can produce, with its price in material points. */
public record OutputEntry(
		Item item,
		int value,
		int weight,
		int maxCount,
		Map<Identifier, LevelRange> enchantments,
		Optional<JsonElement> components
) implements OutputSelector.Priced {
	/** Enchantment level: min at quality 0, max at quality 1. */
	public record LevelRange(int min, int max) {
		public int at(double quality) {
			return this.min + (int) Math.round((this.max - this.min) * quality);
		}
	}

	public ItemStack createStack(int count, double quality, HolderLookup.Provider registries) {
		ItemStack stack = new ItemStack(this.item, count);

		this.components.ifPresent(json -> DataComponentPatch.CODEC
				.parse(registries.createSerializationContext(JsonOps.INSTANCE), json)
				.resultOrPartial(error -> BuildTransmuter.LOGGER.warn("Bad components for {}: {}", this.item, error))
				.ifPresent(stack::applyComponents));

		this.enchantments.forEach((id, range) -> {
			int level = range.at(quality);

			if (level > 0) {
				registries.lookupOrThrow(Registries.ENCHANTMENT)
						.get(ResourceKey.create(Registries.ENCHANTMENT, id))
						.ifPresentOrElse(
								enchantment -> stack.enchant(enchantment, level),
								() -> BuildTransmuter.LOGGER.warn("Unknown enchantment {} for {}", id, this.item));
			}
		});

		stack.limitSize(stack.getMaxStackSize());
		return stack;
	}
}
