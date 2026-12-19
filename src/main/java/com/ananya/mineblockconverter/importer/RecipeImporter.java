package com.ananya.mineblockconverter.importer;

import com.ananya.mineblockconverter.model.RecipeData;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Turns Minecraft's own recipe files into the app's recipes.json.
 *
 * Give it the official server.jar (from minecraft.net, or Mojang's version list) and where to
 * write the result:
 * <pre>
 * mvnw compile exec:java -Dexec.mainClass=com.ananya.mineblockconverter.importer.RecipeImporter
 *      -Dexec.args="path/to/server.jar src/main/resources/recipes.json"
 * </pre>
 *
 * It keeps crafting, stonecutter and furnace recipes. Blasting, smoking and campfire recipes
 * only repeat furnace ones, and the rest (dyeing armour, smithing, copying banners...) don't
 * make blocks, so those are skipped.
 */
public class RecipeImporter {
    static final String RECIPES = "data/minecraft/recipe/";
    static final String TAGS = "data/minecraft/tags/item/";
    static final String NAMES = "assets/minecraft/lang/en_us.json";
    static final String VERSION = "version.json";

    private static final Map<String, String> METHODS = Map.of(
            "minecraft:crafting_shaped", "crafting",
            "minecraft:crafting_shapeless", "crafting",
            "minecraft:stonecutting", "stonecutter",
            "minecraft:smelting", "furnace");

    // e.g. "block.minecraft.oak_stairs", but not "block.minecraft.bed.occupied"
    private static final Pattern NAME_KEY = Pattern.compile("(?:block|item)\\.minecraft\\.([a-z0-9_]+)");

    private static final ObjectMapper JSON = JsonMapper.builder().build();

    public static void main(String[] args) throws IOException {
        if (args.length != 2) {
            System.err.println("Usage: RecipeImporter <server.jar> <recipes.json to write>");
            System.exit(1);
        }
        Map<String, byte[]> files = readGameFiles(Path.of(args[0]));
        Map<String, Integer> skipped = new TreeMap<>();
        RecipeData data = convert(files, skipped);

        Files.writeString(Path.of(args[1]), toJson(data), StandardCharsets.UTF_8);
        System.out.printf("Minecraft %s: %d recipes, %d names, %d tags written to %s%n",
                data.version(), data.recipes().size(), data.names().size(), data.tags().size(), args[1]);
        skipped.forEach((type, count) -> System.out.printf("  skipped %d %s%n", count, type));
    }

    /**
     * The files the importer needs from server.jar. Since 1.18 the game itself is a jar inside
     * server.jar, under META-INF/versions/, so this looks inside that one.
     */
    static Map<String, byte[]> readGameFiles(Path serverJar) throws IOException {
        try (ZipInputStream outer = new ZipInputStream(Files.newInputStream(serverJar))) {
            ZipEntry entry;
            while ((entry = outer.getNextEntry()) != null) {
                if (entry.getName().matches("META-INF/versions/[^/]+/server-[^/]+\\.jar")) {
                    byte[] gameJar = outer.readAllBytes();
                    try (ZipInputStream inner = new ZipInputStream(new ByteArrayInputStream(gameJar))) {
                        return collect(inner);
                    }
                }
            }
        }
        // An older server.jar with the game directly inside
        try (ZipInputStream jar = new ZipInputStream(Files.newInputStream(serverJar))) {
            return collect(jar);
        }
    }

    private static Map<String, byte[]> collect(ZipInputStream jar) throws IOException {
        Map<String, byte[]> files = new HashMap<>();
        ZipEntry entry;
        while ((entry = jar.getNextEntry()) != null) {
            String name = entry.getName();
            boolean wanted = name.equals(NAMES) || name.equals(VERSION)
                    || (name.endsWith(".json") && (name.startsWith(RECIPES) || name.startsWith(TAGS)));
            if (wanted) {
                files.put(name, jar.readAllBytes());
            }
        }
        if (!files.containsKey(NAMES) || !files.containsKey(VERSION)) {
            throw new IOException("That doesn't look like a Minecraft server.jar: no " + NAMES + " or " + VERSION + ".");
        }
        return files;
    }

    /**
     * Converts the game's files (path → contents) into recipe data. Recipe types that are
     * skipped are counted in {@code skipped}.
     */
    static RecipeData convert(Map<String, byte[]> files, Map<String, Integer> skipped) {
        String version = read(files, VERSION).path("id").asString();

        Map<String, String> names = new TreeMap<>();
        for (Map.Entry<String, JsonNode> entry : read(files, NAMES).properties()) {
            Matcher key = NAME_KEY.matcher(entry.getKey());
            if (key.matches()) {
                names.putIfAbsent(key.group(1), entry.getValue().asString());
            }
        }

        List<RecipeData.Entry> recipes = new ArrayList<>();
        new TreeMap<>(files).forEach((path, contents) -> {
            if (!path.startsWith(RECIPES)) return;
            String id = path.substring(RECIPES.length(), path.length() - ".json".length());
            JsonNode recipe = read(files, path);
            String type = recipe.path("type").asString();
            String method = METHODS.get(type);
            if (method == null) {
                skipped.merge(type, 1, Integer::sum);
            } else {
                recipes.add(parseRecipe(id, method, recipe));
            }
        });

        // Only the tags recipes use, each with the items in it (tags inside tags included)
        Map<String, List<String>> tags = new TreeMap<>();
        for (RecipeData.Entry recipe : recipes) {
            for (RecipeData.Input input : recipe.inputs()) {
                for (String option : input.options()) {
                    if (option.startsWith("#")) {
                        String tag = option.substring(1);
                        tags.computeIfAbsent(tag, name -> List.copyOf(tagItems(name, files, new LinkedHashSet<>())));
                    }
                }
            }
        }

        return new RecipeData(version, names, tags, recipes);
    }

    /** One recipe file, e.g. stairs: a shaped recipe with 6 "#" squares, each oak planks. */
    static RecipeData.Entry parseRecipe(String id, String method, JsonNode recipe) {
        // Counts how many of each ingredient the recipe takes, in the order it first appears
        Map<List<String>, Integer> counts = new LinkedHashMap<>();
        switch (recipe.path("type").asString()) {
            case "minecraft:crafting_shaped" -> {
                JsonNode key = recipe.path("key");
                for (JsonNode row : recipe.path("pattern").values()) {
                    for (char symbol : row.asString().toCharArray()) {
                        if (symbol == ' ') continue;
                        JsonNode ingredient = key.get(String.valueOf(symbol));
                        if (ingredient == null) {
                            throw new IllegalArgumentException(
                                    "Recipe " + id + " uses '" + symbol + "' but doesn't say what it is.");
                        }
                        counts.merge(options(ingredient), 1, Integer::sum);
                    }
                }
            }
            case "minecraft:crafting_shapeless" ->
                    recipe.path("ingredients").values().forEach(ingredient -> counts.merge(options(ingredient), 1, Integer::sum));
            default -> counts.put(options(recipe.path("ingredient")), 1);  // stonecutter and furnace take one item
        }
        if (counts.isEmpty()) {
            throw new IllegalArgumentException("Recipe " + id + " has no ingredients.");
        }

        List<RecipeData.Input> inputs = counts.entrySet().stream()
                .map(input -> new RecipeData.Input(input.getKey(), input.getValue()))
                .toList();
        JsonNode result = recipe.path("result");
        return new RecipeData.Entry(id, method, shortId(result.path("id").asString()),
                result.path("count").asInt(1), inputs);
    }

    // An ingredient is one item or tag, e.g. "minecraft:oak_planks", or a list to choose from
    private static List<String> options(JsonNode ingredient) {
        if (ingredient.isArray()) {
            return ingredient.values().stream().map(option -> shortId(option.asString())).toList();
        }
        return List.of(shortId(ingredient.asString()));
    }

    /** Every item in a tag, e.g. "logs" → oak_log, oak_wood, ..., following tags inside it. */
    private static Set<String> tagItems(String tag, Map<String, byte[]> files, Set<String> visiting) {
        if (!visiting.add(tag)) {
            throw new IllegalStateException("Tag " + tag + " includes itself.");
        }
        String path = TAGS + tag + ".json";
        if (!files.containsKey(path)) {
            throw new IllegalArgumentException("A recipe uses tag " + tag + ", which the game doesn't have.");
        }
        Set<String> items = new LinkedHashSet<>();
        for (JsonNode value : read(files, path).path("values").values()) {
            // A value is "minecraft:oak_log", "#minecraft:oak_logs", or {"id": ..., "required": false}
            String id = shortId(value.isObject() ? value.path("id").asString() : value.asString());
            if (id.startsWith("#")) {
                items.addAll(tagItems(id.substring(1), files, visiting));
            } else {
                items.add(id);
            }
        }
        visiting.remove(tag);
        return items;
    }

    // "minecraft:oak_planks" → "oak_planks", "#minecraft:planks" → "#planks"
    private static String shortId(String id) {
        return id.replace("minecraft:", "");
    }

    private static JsonNode read(Map<String, byte[]> files, String path) {
        try (InputStream in = new ByteArrayInputStream(files.get(path))) {
            return JSON.readTree(in);
        } catch (IOException e) {
            throw new IllegalArgumentException("Couldn't read " + path, e);
        }
    }

    /**
     * Writes the data as JSON with one name, tag or recipe per line, so that updating to a new
     * Minecraft version shows up in git as a readable list of changed lines.
     */
    static String toJson(RecipeData data) {
        StringBuilder json = new StringBuilder("{\n");
        json.append("  \"version\": ").append(JSON.writeValueAsString(data.version())).append(",\n");
        appendLines(json, "names", "{", "}", data.names().entrySet().stream()
                .map(name -> JSON.writeValueAsString(name.getKey()) + ": " + JSON.writeValueAsString(name.getValue()))
                .toList());
        json.append(",\n");
        appendLines(json, "tags", "{", "}", data.tags().entrySet().stream()
                .map(tag -> JSON.writeValueAsString(tag.getKey()) + ": " + JSON.writeValueAsString(tag.getValue()))
                .toList());
        json.append(",\n");
        appendLines(json, "recipes", "[", "]", data.recipes().stream().map(JSON::writeValueAsString).toList());
        return json.append("\n}\n").toString();
    }

    private static void appendLines(StringBuilder json, String field, String open, String close, List<String> lines) {
        json.append("  \"").append(field).append("\": ").append(open).append("\n    ")
                .append(String.join(",\n    ", lines))
                .append("\n  ").append(close);
    }
}
