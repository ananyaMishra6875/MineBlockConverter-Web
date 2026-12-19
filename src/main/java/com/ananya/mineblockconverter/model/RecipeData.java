package com.ananya.mineblockconverter.model;

import java.util.List;
import java.util.Map;

/**
 * Minecraft's own recipe data, as {@code RecipeImporter} writes it to recipes.json.
 * Ids are the game's, without "minecraft:", e.g. "oak_stairs".
 *
 * @param version the Minecraft version it came from, e.g. "26.4.1"
 * @param names   every item and block's English name, e.g. "oak_stairs" → "Oak Stairs"
 * @param tags    the item groups recipes use, e.g. "planks" → every kind of planks
 * @param recipes every recipe, sorted by id
 */
public record RecipeData(String version, Map<String, String> names, Map<String, List<String>> tags,
                         List<Entry> recipes) {

    /**
     * One recipe, e.g. "oak_stairs": crafting 6 oak planks makes 4 oak stairs.
     *
     * @param id     the recipe's own name in the game, e.g. "stone_stairs_from_stone_stonecutting"
     * @param method "crafting", "stonecutter" or "furnace"
     * @param result the id of what it makes
     * @param count  how many it makes
     */
    public record Entry(String id, String method, String result, int count, List<Input> inputs) {
    }

    /**
     * One ingredient: {@code count} items, each one any of {@code options}.
     * An option starting with "#" is a tag, e.g. "#planks" for planks of any wood.
     */
    public record Input(List<String> options, int count) {
    }
}
