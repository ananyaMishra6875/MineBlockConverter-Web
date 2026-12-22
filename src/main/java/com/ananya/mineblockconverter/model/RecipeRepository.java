package com.ananya.mineblockconverter.model;

import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Fills the {@link RecipeBook} from recipes.json, Minecraft's own recipe data (see
 * {@code RecipeImporter}), using the cheapest recipe for each item (see {@link RecipeChooser}).
 */
public class RecipeRepository {

    /**
     * Where "what to gather" stops, even though these can be crafted or smelted. The 16 dyes
     * are added to these. Anything that has no recipe at all, like logs, sand or red wool, is
     * gathered anyway.
     */
    static final Set<String> BASE_ITEMS = Set.of(
            // Gathered in the world. Their recipes are storage blocks (raw iron) or rarely used (string → wool).
            "cobblestone", "cobbled_deepslate", "white_wool", "raw_iron", "raw_gold", "raw_copper",
            "wheat", "slime_ball", "honey_bottle", "resin_clump", "clay", "packed_ice", "leather",
            // Kept in chests rather than crafted for a build
            "iron_ingot", "gold_ingot", "copper_ingot", "netherite_ingot", "diamond", "emerald",
            "lapis_lazuli", "redstone", "coal", "quartz");

    /** Tags shown as "any" items in totals, and their names. The page adds "(any wood)". */
    static final Map<String, String> ANY_ITEMS = Map.of("planks", "Planks", "logs", "Logs");

    /** Wood types in the order the picker shows them. */
    private static final List<String> WOOD_ORDER = List.of("oak", "spruce", "birch", "jungle", "acacia",
            "dark_oak", "mangrove", "cherry", "pale_oak", "poplar", "crimson", "warped", "bamboo");

    /** The kinds of item every wood type has, in picker order, after its logs and planks. */
    private static final Map<String, String> WOOD_KINDS = new LinkedHashMap<>();

    static {
        WOOD_KINDS.put("Stairs", "_stairs");
        WOOD_KINDS.put("Slabs", "_slab");
        WOOD_KINDS.put("Trapdoors", "_trapdoor");
        WOOD_KINDS.put("Doors", "_door");
        WOOD_KINDS.put("Fence Gates", "_fence_gate");
        WOOD_KINDS.put("Fences", "_fence");
        WOOD_KINDS.put("Signs", "_sign");
        WOOD_KINDS.put("Buttons", "_button");
        WOOD_KINDS.put("Pressure Plates", "_pressure_plate");
        WOOD_KINDS.put("Boats", "_boat");
        WOOD_KINDS.put("Rafts", "_raft");  // bamboo's boat, listed as its Boats
    }

    // Names that are the same for one or many, e.g. "White Wool", "Cobblestone"
    private static final Set<String> SAME_IN_PLURAL = Set.of(
            "Wool", "Stone", "Cobblestone", "Deepslate", "Bamboo", "Glass", "Sand", "Gravel", "Dirt",
            "Clay", "Terracotta", "Concrete", "Ice", "Snow", "Netherrack", "Obsidian", "Moss", "Leather",
            "Wheat", "Redstone", "Coal", "Quartz", "Lazuli", "Dust", "Powder", "Meal", "Dye");

    // The data only changes with a new build, so each book is made once
    private static RecipeBook usual;
    private static RecipeBook dyeingWool;

    /** The usual recipe book: coloured wool is gathered, from dyed sheep. */
    public static RecipeBook load() {
        return load(false);
    }

    /**
     * @param dyeWool true for the book where you dye your own wool: coloured wool is made from
     *                1 white wool + 1 dye in the crafting grid, and its carpets, beds and banners follow
     */
    public static synchronized RecipeBook load(boolean dyeWool) {
        if (dyeWool) {
            if (dyeingWool == null) dyeingWool = build(readData(), true);
            return dyeingWool;
        }
        if (usual == null) usual = build(readData(), false);
        return usual;
    }

    static RecipeData readData() {
        try (InputStream in = RecipeRepository.class.getResourceAsStream("/recipes.json")) {
            if (in == null) {
                throw new IllegalStateException("recipes.json is missing. Run RecipeImporter to make it.");
            }
            return JsonMapper.builder().build().readValue(in, RecipeData.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Builds the book. For now the dropdown offers the families the app had before it read
     * the game's data: each wood type, chests, stone, cobblestone and wool.
     */
    static RecipeBook build(RecipeData data, boolean dyeWool) {
        List<String> colours = data.tags().get("wool").stream()
                .map(wool -> wool.substring(0, wool.length() - "_wool".length()))
                .toList();
        Set<String> base = new HashSet<>(BASE_ITEMS);
        colours.forEach(colour -> base.add(colour + "_dye"));
        // e.g. "dye_magenta_wool": 1 magenta dye + 1 wool of another colour (white is cheapest) → 1 magenta wool
        Set<String> recolouring = new HashSet<>();
        if (dyeWool) {
            colours.forEach(colour -> recolouring.add("dye_" + colour + "_wool"));
        }
        RecipeChooser chooser = new RecipeChooser(data, base, ANY_ITEMS.keySet(), recolouring);
        Names names = new Names(data.names());

        // Family → the ids picked from it, in dropdown order
        Map<String, List<String>> families = new LinkedHashMap<>();
        // Wood type → (kind → id), e.g. "Bamboo" → ("Logs" → "bamboo_block")
        Map<String, Map<String, String>> woods = new LinkedHashMap<>();

        // The game's own list of planks, in the picker's order: overworld trees, then nether, then bamboo.
        // A wood type a new version adds that isn't in WOOD_ORDER goes at the end.
        List<String> allPlanks = new ArrayList<>(data.tags().get("planks"));
        allPlanks.sort(Comparator.comparingInt(planks -> {
            int place = WOOD_ORDER.indexOf(planks.substring(0, planks.length() - "_planks".length()));
            return place < 0 ? WOOD_ORDER.size() : place;
        }));
        for (String planks : allPlanks) {
            String wood = planks.substring(0, planks.length() - "_planks".length());
            String woodName = names.of(planks).replace(" Planks", "");
            Map<String, String> kinds = new LinkedHashMap<>();
            // Whatever its planks are made from plays the part of logs: oak logs, crimson stems, blocks of bamboo
            kinds.put("Logs", chooser.choice(planks).orElseThrow().inputs().getFirst().item());
            kinds.put("Planks", planks);
            WOOD_KINDS.forEach((kind, suffix) -> {
                if (chooser.choice(wood + suffix).isPresent()) {
                    kinds.put(kind.equals("Rafts") ? "Boats" : kind, wood + suffix);
                }
            });
            families.put(woodName, List.copyOf(kinds.values()));
            woods.put(woodName, kinds);
        }
        families.put("Any wood", List.of("chest"));
        families.put("Stone", List.of("stone", "stone_stairs", "stone_slab", "stone_bricks", "stone_button",
                "stone_pressure_plate"));
        families.put("Cobblestone", List.of("cobblestone", "cobblestone_stairs", "cobblestone_slab",
                "cobblestone_wall", "furnace"));
        List<String> wool = new ArrayList<>();
        for (String suffix : List.of("_wool", "_carpet", "_bed", "_banner")) {
            colours.forEach(colour -> wool.add(colour + suffix));
        }
        families.put("Wool", wool);

        // Everything the picked items are made from, all the way down
        Set<String> picked = new LinkedHashSet<>();
        families.values().forEach(picked::addAll);
        Set<String> inBook = new LinkedHashSet<>();
        Set<String> ingredients = new HashSet<>();
        Deque<String> toVisit = new ArrayDeque<>(picked);
        while (!toVisit.isEmpty()) {
            String item = toVisit.poll();
            if (!inBook.add(item)) continue;
            RecipeChooser.Choice choice = chooser.choice(item)
                    .orElseThrow(() -> new IllegalStateException(item + " can't be made or gathered."));
            choice.inputs().forEach(input -> {
                ingredients.add(input.item());
                toVisit.add(input.item());
            });
        }

        RecipeBook book = new RecipeBook();
        families.forEach((family, ids) -> {
            book.family(family);
            ids.forEach(id -> add(book, chooser, names, id, true, ingredients.contains(id)));
        });
        inBook.stream().filter(id -> !picked.contains(id))
                .forEach(id -> add(book, chooser, names, id, false, true));
        woods.forEach((wood, kinds) -> kinds.forEach((kind, id) -> book.woodItem(wood, kind, names.of(id))));
        return book;
    }

    /**
     * Adds one item. Building blocks (planks, stone, wool) are things other items in the book
     * are made from: they show up in "needs" and totals. Other picked items, like stairs, don't.
     */
    private static void add(RecipeBook book, RecipeChooser chooser, Names names, String id,
                            boolean pickable, boolean usedInRecipes) {
        RecipeChooser.Choice choice = chooser.choice(id).orElseThrow();
        String name = names.of(id);
        Ingredient[] inputs = choice.inputs().stream()
                .map(input -> new Ingredient(names.of(input.item()), input.count()))
                .toArray(Ingredient[]::new);

        if (!pickable) {
            if (choice.gathered()) book.ingredient(name);
            else book.ingredient(name, choice.output(), inputs);
        } else if (choice.gathered()) {
            book.block(name);
        } else if (usedInRecipes) {
            book.block(name, choice.output(), inputs);
        } else {
            book.item(name, choice.output(), inputs);
        }
    }

    /**
     * The app's names for game ids: the game's English name, in the plural the page uses
     * ("oak_log" → "Oak Logs", "furnace" → "Furnaces", "bamboo_block" → "Blocks of Bamboo").
     * "Any" items get their own names, e.g. "#planks" → "Planks".
     */
    private static class Names {
        private final Map<String, String> gameNames;
        private final Map<String, String> used = new HashMap<>();

        Names(Map<String, String> gameNames) {
            this.gameNames = gameNames;
        }

        String of(String id) {
            String name = id.startsWith("#") ? ANY_ITEMS.get(id.substring(1)) : plural(gameNames.get(id));
            if (name == null) {
                throw new IllegalStateException("The game has no name for " + id + ".");
            }
            String other = used.putIfAbsent(name, id);
            if (other != null && !other.equals(id)) {
                throw new IllegalStateException(id + " and " + other + " would both be called " + name + ".");
            }
            return name;
        }
    }

    // "Oak Log" → "Oak Logs", "Block of Bamboo" → "Blocks of Bamboo", "White Wool" stays
    static String plural(String name) {
        if (name == null) return null;
        if (name.startsWith("Block of ")) return "Blocks of " + name.substring("Block of ".length());
        String lastWord = name.substring(name.lastIndexOf(' ') + 1);
        if (name.endsWith("s") || SAME_IN_PLURAL.contains(lastWord)) return name;
        if (name.endsWith("x") || name.endsWith("ch") || name.endsWith("sh")) return name + "es";
        return name + "s";
    }
}
