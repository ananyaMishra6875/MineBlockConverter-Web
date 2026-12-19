package com.ananya.mineblockconverter.importer;

import com.ananya.mineblockconverter.model.RecipeData;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RecipeImporterTests {

    // A tiny "game" with recipe files written the way Minecraft writes them
    private static Map<String, byte[]> game(Map<String, String> recipes) {
        Map<String, byte[]> files = new HashMap<>();
        files.put(RecipeImporter.VERSION, bytes("{\"id\": \"26.4.1\", \"name\": \"26.4.1\"}"));
        files.put(RecipeImporter.NAMES, bytes("""
                {
                  "block.minecraft.oak_stairs": "Oak Stairs",
                  "block.minecraft.oak_planks": "Oak Planks",
                  "item.minecraft.stick": "Stick",
                  "block.minecraft.bed.occupied": "This bed is occupied",
                  "gui.done": "Done"
                }"""));
        files.put(RecipeImporter.TAGS + "planks.json", bytes("""
                {"values": ["minecraft:oak_planks", "#minecraft:nether_planks", {"id": "minecraft:mod_planks", "required": false}]}"""));
        files.put(RecipeImporter.TAGS + "nether_planks.json", bytes("""
                {"values": ["minecraft:crimson_planks", "minecraft:warped_planks"]}"""));
        recipes.forEach((id, json) -> files.put(RecipeImporter.RECIPES + id + ".json", bytes(json)));
        return files;
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static RecipeData convert(Map<String, String> recipes) {
        return RecipeImporter.convert(game(recipes), new TreeMap<>());
    }

    @Test
    void shapedRecipeCountsEachSquare() {
        RecipeData data = convert(Map.of("oak_stairs", """
                {"type": "minecraft:crafting_shaped", "key": {"#": "minecraft:oak_planks"},
                 "pattern": ["#  ", "## ", "###"], "result": {"count": 4, "id": "minecraft:oak_stairs"}}"""));

        assertThat(data.recipes()).containsExactly(new RecipeData.Entry("oak_stairs", "crafting", "oak_stairs", 4,
                List.of(new RecipeData.Input(List.of("oak_planks"), 6))));
    }

    @Test
    void shapedRecipeWithTwoIngredientsKeepsBoth() {
        RecipeData data = convert(Map.of("white_bed", """
                {"type": "minecraft:crafting_shaped", "key": {"#": "minecraft:white_wool", "X": "#minecraft:planks"},
                 "pattern": ["###", "XXX"], "result": {"id": "minecraft:white_bed"}}"""));

        RecipeData.Entry bed = data.recipes().getFirst();
        assertThat(bed.count()).isEqualTo(1);  // no count in the file means 1
        assertThat(bed.inputs()).containsExactly(
                new RecipeData.Input(List.of("white_wool"), 3),
                new RecipeData.Input(List.of("#planks"), 3));
    }

    @Test
    void shapelessRecipeAddsUpRepeatedIngredients() {
        RecipeData data = convert(Map.of("oak_button", """
                {"type": "minecraft:crafting_shapeless",
                 "ingredients": ["minecraft:oak_planks", "minecraft:oak_planks", ["minecraft:coal", "minecraft:charcoal"]],
                 "result": {"count": 2, "id": "minecraft:thing"}}"""));

        assertThat(data.recipes().getFirst().inputs()).containsExactly(
                new RecipeData.Input(List.of("oak_planks"), 2),
                new RecipeData.Input(List.of("coal", "charcoal"), 1));
    }

    @Test
    void stonecutterAndFurnaceTakeOneItem() {
        RecipeData data = convert(Map.of(
                "stone_stairs_from_stone_stonecutting", """
                        {"type": "minecraft:stonecutting", "ingredient": "minecraft:stone",
                         "result": {"id": "minecraft:stone_stairs"}}""",
                "stone", """
                        {"type": "minecraft:smelting", "ingredient": "minecraft:cobblestone", "cookingtime": 200,
                         "result": {"id": "minecraft:stone"}}"""));

        assertThat(data.recipes()).containsExactly(
                new RecipeData.Entry("stone", "furnace", "stone", 1,
                        List.of(new RecipeData.Input(List.of("cobblestone"), 1))),
                new RecipeData.Entry("stone_stairs_from_stone_stonecutting", "stonecutter", "stone_stairs", 1,
                        List.of(new RecipeData.Input(List.of("stone"), 1))));
    }

    @Test
    void otherRecipeTypesAreSkippedAndCounted() {
        Map<String, Integer> skipped = new TreeMap<>();
        RecipeData data = RecipeImporter.convert(game(Map.of(
                "iron_ingot_from_blasting", """
                        {"type": "minecraft:blasting", "ingredient": "minecraft:raw_iron", "result": {"id": "minecraft:iron_ingot"}}""",
                "leather_boots_dyed", """
                        {"type": "minecraft:crafting_dye", "dye": "#minecraft:dyes", "target": "minecraft:leather_boots",
                         "result": {"id": "minecraft:leather_boots"}}""")), skipped);

        assertThat(data.recipes()).isEmpty();
        assertThat(skipped).containsExactly(Map.entry("minecraft:blasting", 1), Map.entry("minecraft:crafting_dye", 1));
    }

    @Test
    void usedTagsListEveryItemIncludingTagsInsideThem() {
        RecipeData data = convert(Map.of("stick", """
                {"type": "minecraft:crafting_shaped", "key": {"#": "#minecraft:planks"},
                 "pattern": ["#", "#"], "result": {"count": 4, "id": "minecraft:stick"}}"""));

        assertThat(data.tags()).containsExactly(
                Map.entry("planks", List.of("oak_planks", "crimson_planks", "warped_planks", "mod_planks")));
    }

    @Test
    void namesAreItemsAndBlocksOnly() {
        RecipeData data = convert(Map.of());

        assertThat(data.version()).isEqualTo("26.4.1");
        assertThat(data.names()).containsExactly(
                Map.entry("oak_planks", "Oak Planks"),
                Map.entry("oak_stairs", "Oak Stairs"),
                Map.entry("stick", "Stick"));
    }

    @Test
    void shapedRecipeWithAnUnknownSymbolIsAnError() {
        assertThatThrownBy(() -> convert(Map.of("broken", """
                {"type": "minecraft:crafting_shaped", "key": {"#": "minecraft:stone"},
                 "pattern": ["#X"], "result": {"id": "minecraft:thing"}}""")))
                .hasMessageContaining("'X'");
    }

    @Test
    void writtenJsonReadsBackAsTheSameData() {
        RecipeData data = convert(Map.of("stick", """
                {"type": "minecraft:crafting_shaped", "key": {"#": "#minecraft:planks"},
                 "pattern": ["#", "#"], "result": {"count": 4, "id": "minecraft:stick"}}"""));

        String json = RecipeImporter.toJson(data);

        assertThat(JsonMapper.builder().build().readValue(json, RecipeData.class)).isEqualTo(data);
        // One recipe per line
        assertThat(json).contains("\n    {\"id\":\"stick\",\"method\":\"crafting\"");
    }
}
