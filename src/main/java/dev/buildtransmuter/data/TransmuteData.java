package dev.buildtransmuter.data;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import dev.buildtransmuter.BuildTransmuter;
import dev.buildtransmuter.core.ConversionMode;
import dev.buildtransmuter.core.Tier;

/**
 * The data-driven part of the mod. Reads, from every loaded data pack:
 * <ul>
 *   <li>data/&lt;namespace&gt;/buildtransmuter/modes/*.json - which items each mode and tier can give</li>
 *   <li>data/&lt;namespace&gt;/buildtransmuter/materials/*.json - what blocks are worth</li>
 * </ul>
 * Reloads with /reload.
 */
public final class TransmuteData {
	private static final String MODES = "buildtransmuter/modes";
	private static final String MATERIALS = "buildtransmuter/materials";

	public record Material(int value, int grade) {
		public static final Material DEFAULT = new Material(1, 0);
	}

	/** An entry as written in JSON. Tags and patterns are turned into items later, once tags are loaded. */
	private record RawEntry(
			Identifier item,
			Identifier tag,
			Pattern pattern,
			int value,
			int weight,
			int maxCount,
			Map<Identifier, OutputEntry.LevelRange> enchantments,
			Optional<JsonElement> components
	) {
	}

	private record Snapshot(
			Map<ConversionMode, Map<Tier, List<RawEntry>>> modes,
			Map<Identifier, Material> blockMaterials,
			Map<TagKey<Block>, Material> tagMaterials,
			Map<ConversionMode, Map<Tier, List<OutputEntry>>> resolved
	) {
	}

	private static volatile Snapshot current = new Snapshot(Map.of(), Map.of(), Map.of(), new EnumMap<>(ConversionMode.class));

	private TransmuteData() {
	}

	/** Everything the given mode can produce at the given tier. Call on the server thread. */
	public static List<OutputEntry> outputs(ConversionMode mode, Tier tier) {
		Snapshot data = current;

		return data.resolved()
				.computeIfAbsent(mode, key -> new EnumMap<>(Tier.class))
				.computeIfAbsent(tier, key -> resolve(data.modes().getOrDefault(mode, Map.of()).getOrDefault(tier, List.of())));
	}

	/** Exact block entries win over tag entries. Unlisted blocks are worth 1 point at grade 0. */
	public static Material material(BlockState state) {
		Snapshot data = current;
		Material exact = data.blockMaterials().get(BuiltInRegistries.BLOCK.getKey(state.getBlock()));

		if (exact != null) {
			return exact;
		}

		for (Map.Entry<TagKey<Block>, Material> entry : data.tagMaterials().entrySet()) {
			if (state.is(entry.getKey())) {
				return entry.getValue();
			}
		}

		return Material.DEFAULT;
	}

	public static void reload(ResourceManager manager) {
		Map<ConversionMode, Map<Tier, List<RawEntry>>> modes = new EnumMap<>(ConversionMode.class);
		Map<Identifier, Material> blocks = new HashMap<>();
		Map<TagKey<Block>, Material> tags = new LinkedHashMap<>();

		forEachFile(manager, MODES, json -> readMode(json, modes));
		forEachFile(manager, MATERIALS, json -> readMaterials(json, blocks, tags));

		current = new Snapshot(modes, blocks, tags, new EnumMap<>(ConversionMode.class));

		int entries = modes.values().stream().flatMap(tiers -> tiers.values().stream()).mapToInt(List::size).sum();
		BuildTransmuter.LOGGER.info("Loaded {} output entries and {} material values", entries, blocks.size() + tags.size());
	}

	private interface FileReader {
		void read(JsonObject json);
	}

	private static void forEachFile(ResourceManager manager, String folder, FileReader reader) {
		// The mod's own files come first, so "replace": true in any other pack always works.
		Comparator<Identifier> order = Comparator
				.comparing((Identifier id) -> !id.getNamespace().equals(BuildTransmuter.MOD_ID))
				.thenComparing(Identifier::toString);

		List<Map.Entry<Identifier, Resource>> files = manager
				.listResources(folder, path -> path.getPath().endsWith(".json"))
				.entrySet().stream()
				.sorted(Map.Entry.comparingByKey(order))
				.toList();

		for (Map.Entry<Identifier, Resource> file : files) {
			try (Reader input = file.getValue().openAsReader()) {
				reader.read(JsonParser.parseReader(input).getAsJsonObject());
			} catch (Exception e) {
				// One bad file in a modpack should not stop the others from loading.
				BuildTransmuter.LOGGER.error("Skipping {}: {}", file.getKey(), e.getMessage());
			}
		}
	}

	private static void readMode(JsonObject json, Map<ConversionMode, Map<Tier, List<RawEntry>>> modes) {
		ConversionMode mode = ConversionMode.byId(string(json, "mode"));

		if (mode == null) {
			throw new JsonParseException("unknown mode '" + string(json, "mode") + "'");
		}

		// Parse the whole file before touching anything, so a broken file changes nothing.
		Map<Tier, List<RawEntry>> parsed = new EnumMap<>(Tier.class);
		JsonObject tiers = json.getAsJsonObject("tiers");

		for (Tier tier : Tier.values()) {
			JsonArray list = tiers.getAsJsonArray(tier.id());

			if (list != null) {
				List<RawEntry> entries = new ArrayList<>();
				list.forEach(element -> entries.add(readEntry(element.getAsJsonObject())));
				parsed.put(tier, entries);
			}
		}

		if (json.has("replace") && json.get("replace").getAsBoolean()) {
			modes.remove(mode);
		}

		Map<Tier, List<RawEntry>> target = modes.computeIfAbsent(mode, key -> new EnumMap<>(Tier.class));
		parsed.forEach((tier, entries) -> target.computeIfAbsent(tier, key -> new ArrayList<>()).addAll(entries));
	}

	private static RawEntry readEntry(JsonObject json) {
		Identifier item = json.has("item") ? Identifier.parse(string(json, "item")) : null;
		Identifier tag = json.has("tag") ? Identifier.parse(string(json, "tag")) : null;
		Pattern pattern = json.has("pattern") ? Pattern.compile(string(json, "pattern")) : null;

		if (item == null && tag == null && pattern == null) {
			throw new JsonParseException("each entry needs \"item\", \"tag\" or \"pattern\"");
		}

		Map<Identifier, OutputEntry.LevelRange> enchantments = new LinkedHashMap<>();

		if (json.has("enchantments")) {
			for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("enchantments").entrySet()) {
				enchantments.put(Identifier.parse(entry.getKey()), readLevels(entry.getValue()));
			}
		}

		return new RawEntry(
				item,
				tag,
				pattern,
				Math.max(1, integer(json, "value", 1)),
				Math.clamp(integer(json, "weight", 10), 1, 10_000),
				Math.clamp(integer(json, "max_count", 1), 1, 99),
				enchantments,
				Optional.ofNullable(json.get("components"))
		);
	}

	private static OutputEntry.LevelRange readLevels(JsonElement json) {
		if (json.isJsonArray()) {
			return new OutputEntry.LevelRange(json.getAsJsonArray().get(0).getAsInt(), json.getAsJsonArray().get(1).getAsInt());
		}

		return new OutputEntry.LevelRange(json.getAsInt(), json.getAsInt());
	}

	private static void readMaterials(JsonObject json, Map<Identifier, Material> blocks, Map<TagKey<Block>, Material> tags) {
		Map<Identifier, Material> newBlocks = new HashMap<>();
		Map<TagKey<Block>, Material> newTags = new LinkedHashMap<>();

		for (JsonElement element : json.getAsJsonArray("entries")) {
			JsonObject entry = element.getAsJsonObject();
			Material material = new Material(Math.max(0, integer(entry, "value", 1)), Math.clamp(integer(entry, "grade", 0), 0, 3));

			if (entry.has("block")) {
				newBlocks.put(Identifier.parse(string(entry, "block")), material);
			} else {
				newTags.put(TagKey.create(Registries.BLOCK, Identifier.parse(string(entry, "tag"))), material);
			}
		}

		if (json.has("replace") && json.get("replace").getAsBoolean()) {
			blocks.clear();
			tags.clear();
		}

		blocks.putAll(newBlocks);
		tags.putAll(newTags);
	}

	private static List<OutputEntry> resolve(List<RawEntry> entries) {
		List<OutputEntry> result = new ArrayList<>();

		for (RawEntry entry : entries) {
			if (entry.item() != null) {
				// Items from mods that are not installed are simply left out.
				if (BuiltInRegistries.ITEM.containsKey(entry.item())) {
					addResolved(result, entry, List.of(BuiltInRegistries.ITEM.getValue(entry.item())));
				}
			} else if (entry.tag() != null) {
				List<Item> items = new ArrayList<>();

				for (Holder<Item> holder : BuiltInRegistries.ITEM.getTagOrEmpty(TagKey.create(Registries.ITEM, entry.tag()))) {
					items.add(holder.value());
				}

				addResolved(result, entry, items);
			} else {
				addResolved(result, entry, BuiltInRegistries.ITEM.stream()
						.filter(item -> entry.pattern().matcher(BuiltInRegistries.ITEM.getKey(item).toString()).matches())
						.toList());
			}
		}

		return result;
	}

	private static void addResolved(List<OutputEntry> result, RawEntry entry, List<Item> items) {
		items.stream()
				.filter(item -> item != Items.AIR)
				// Sorted by name so the outcome does not depend on mod load order.
				.sorted(Comparator.comparing(item -> BuiltInRegistries.ITEM.getKey(item).toString()))
				.forEach(item -> result.add(new OutputEntry(
						item,
						entry.value(),
						entry.weight(),
						Math.min(entry.maxCount(), item.getDefaultMaxStackSize()),
						entry.enchantments(),
						entry.components()
				)));
	}

	private static String string(JsonObject json, String key) {
		if (!json.has(key)) {
			throw new JsonParseException("missing \"" + key + "\"");
		}

		return json.get(key).getAsString();
	}

	private static int integer(JsonObject json, String key, int fallback) {
		return json.has(key) ? json.get(key).getAsInt() : fallback;
	}
}
