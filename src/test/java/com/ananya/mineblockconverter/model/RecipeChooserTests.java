package com.ananya.mineblockconverter.model;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeChooserTests {

    // recipe("stone_stairs", "stonecutter", "stone_stairs", 1, input(1, "stone"))
    private static RecipeData.Entry recipe(String id, String method, String result, int count, RecipeData.Input... inputs) {
        return new RecipeData.Entry(id, method, result, count, List.of(inputs));
    }

    private static RecipeData.Input input(int count, String... options) {
        return new RecipeData.Input(Arrays.asList(options), count);
    }

    private static RecipeChooser chooser(Map<String, List<String>> tags, Set<String> base, Set<String> anyTags,
                                         RecipeData.Entry... recipes) {
        Map<String, String> names = new HashMap<>();
        for (RecipeData.Entry recipe : recipes) {
            names.put(recipe.result(), recipe.result());
        }
        return new RecipeChooser(new RecipeData("test", names, tags, List.of(recipes)), base, anyTags);
    }

    private static RecipeChooser chooser(RecipeData.Entry... recipes) {
        return chooser(Map.of(), Set.of(), Set.of(), recipes);
    }

    @Test
    void picksTheCheaperRecipe() {
        RecipeChooser chooser = chooser(
                recipe("stone_stairs", "crafting", "stone_stairs", 4, input(6, "stone")),
                recipe("stone_stairs_from_stone_stonecutting", "stonecutter", "stone_stairs", 1, input(1, "stone")));

        RecipeChooser.Choice stairs = chooser.choice("stone_stairs").orElseThrow();
        assertEquals("stone_stairs_from_stone_stonecutting", stairs.recipe());
        assertEquals(List.of(new RecipeChooser.Part("stone", 1)), stairs.inputs());
    }

    @Test
    void anItemWithNoRecipeIsGathered() {
        RecipeChooser chooser = chooser(recipe("stone", "furnace", "stone", 1, input(1, "cobblestone")));

        assertTrue(chooser.choice("cobblestone").orElseThrow().gathered());
        assertFalse(chooser.choice("stone").orElseThrow().gathered());
    }

    @Test
    void recipesThatGoInACircleAreNeverChosenThatWay() {
        RecipeChooser chooser = chooser(
                recipe("iron_block", "crafting", "iron_block", 1, input(9, "iron_ingot")),
                recipe("iron_ingot_from_iron_block", "crafting", "iron_ingot", 9, input(1, "iron_block")),
                recipe("iron_ingot", "furnace", "iron_ingot", 1, input(1, "raw_iron")));

        assertEquals("iron_ingot", chooser.choice("iron_ingot").orElseThrow().recipe());
        assertEquals("iron_block", chooser.choice("iron_block").orElseThrow().recipe());
    }

    @Test
    void aBaseItemStopsThereEvenWithARecipe() {
        RecipeChooser chooser = chooser(Map.of(), Set.of("white_wool"), Set.of(),
                recipe("white_wool_from_string", "crafting", "white_wool", 1, input(4, "string")),
                recipe("white_carpet", "crafting", "white_carpet", 3, input(2, "white_wool")));

        assertTrue(chooser.choice("white_wool").orElseThrow().gathered());
    }

    @Test
    void anUnknownBaseItemIsAnError() {
        assertThrows(IllegalArgumentException.class, () -> chooser(Map.of(), Set.of("white_wol"), Set.of(),
                recipe("white_carpet", "crafting", "white_carpet", 3, input(2, "white_wool"))));
    }

    @Test
    void equallyCheapRecipesPreferTheOneWithFewerLeftovers() {
        RecipeChooser chooser = chooser(
                recipe("cobblestone_wall", "crafting", "cobblestone_wall", 6, input(6, "cobblestone")),
                recipe("cobblestone_wall_from_cobblestone_stonecutting", "stonecutter", "cobblestone_wall", 1,
                        input(1, "cobblestone")));

        assertEquals(1, chooser.choice("cobblestone_wall").orElseThrow().output());
    }

    @Test
    void equallyCheapRoutesPreferFewerSteps() {
        // Stone is smelted from cobblestone, so cutting stairs from stone is one step longer
        RecipeChooser chooser = chooser(
                recipe("stone", "furnace", "stone", 1, input(1, "cobblestone")),
                recipe("from_stone", "stonecutter", "cobblestone_stairs", 1, input(1, "stone")),
                recipe("from_cobblestone", "stonecutter", "cobblestone_stairs", 1, input(1, "cobblestone")));

        assertEquals("from_cobblestone", chooser.choice("cobblestone_stairs").orElseThrow().recipe());
    }

    @Test
    void aTagBecomesItsCheapestItem() {
        RecipeChooser chooser = chooser(Map.of("stone_crafting_materials", List.of("cobblestone", "blackstone")),
                Set.of(), Set.of(),
                recipe("furnace", "crafting", "furnace", 1, input(8, "#stone_crafting_materials")));

        // Both are gathered, so the first one listed is used
        assertEquals(List.of(new RecipeChooser.Part("cobblestone", 8)),
                chooser.choice("furnace").orElseThrow().inputs());
    }

    @Test
    void anAnyTagStaysAnyAndIsMadeLikeItsCheapestItem() {
        Map<String, List<String>> tags = Map.of(
                "planks", List.of("oak_planks", "bamboo_planks"),
                "logs", List.of("oak_log", "stripped_oak_log"),
                "oak_logs", List.of("oak_log", "stripped_oak_log"));
        RecipeChooser chooser = chooser(tags, Set.of(), Set.of("planks", "logs"),
                recipe("oak_planks", "crafting", "oak_planks", 4, input(1, "#oak_logs")),
                recipe("bamboo_planks", "crafting", "bamboo_planks", 2, input(1, "bamboo_block")),
                recipe("stick", "crafting", "stick", 4, input(2, "#planks")));

        assertEquals(List.of(new RecipeChooser.Part("#planks", 2)), chooser.choice("stick").orElseThrow().inputs());
        // Oak planks are the cheapest planks and come from oak logs, which are all "any logs"
        RecipeChooser.Choice anyPlanks = chooser.choice("#planks").orElseThrow();
        assertEquals(4, anyPlanks.output());
        assertEquals(List.of(new RecipeChooser.Part("#logs", 1)), anyPlanks.inputs());
        assertTrue(chooser.choice("#logs").orElseThrow().gathered());
    }

    @Test
    void strippedLogsComeFromLogs() {
        Map<String, String> names = Map.of("oak_log", "Oak Log", "stripped_oak_log", "Stripped Oak Log");
        RecipeChooser chooser = new RecipeChooser(new RecipeData("test", names, Map.of(), List.of()),
                Set.of(), Set.of());

        assertEquals(List.of(new RecipeChooser.Part("oak_log", 1)),
                chooser.choice("stripped_oak_log").orElseThrow().inputs());
    }

    @Test
    void recolouringRecipesAreIgnored() {
        RecipeChooser chooser = chooser(
                recipe("white_bed", "crafting", "white_bed", 1, input(3, "white_wool"), input(3, "oak_planks")),
                recipe("dye_white_bed", "crafting", "white_bed", 1, input(1, "white_dye"), input(1, "red_bed")));

        assertEquals("white_bed", chooser.choice("white_bed").orElseThrow().recipe());
    }

    @Test
    void recolouringRecipesCanBeAskedFor() {
        Map<String, String> names = Map.of("white_wool", "White Wool", "red_wool", "Red Wool", "red_dye", "Red Dye");
        RecipeData data = new RecipeData("test", names, Map.of(), List.of(
                recipe("dye_red_wool", "crafting", "red_wool", 1, input(1, "red_dye"), input(1, "white_wool"))));

        assertTrue(new RecipeChooser(data, Set.of(), Set.of()).choice("red_wool").orElseThrow().gathered());
        RecipeChooser dyeing = new RecipeChooser(data, Set.of(), Set.of(), Set.of("dye_red_wool"));
        assertEquals("dye_red_wool", dyeing.choice("red_wool").orElseThrow().recipe());
    }

    @Test
    void namesArePlural() {
        assertEquals("Oak Logs", RecipeRepository.plural("Oak Log"));
        assertEquals("Oak Stairs", RecipeRepository.plural("Oak Stairs"));
        assertEquals("Blocks of Bamboo", RecipeRepository.plural("Block of Bamboo"));
        assertEquals("White Wool", RecipeRepository.plural("White Wool"));
        assertEquals("Furnaces", RecipeRepository.plural("Furnace"));
        assertEquals("Magenta Dye", RecipeRepository.plural("Magenta Dye"));
        assertEquals("Oak Fence Gates", RecipeRepository.plural("Oak Fence Gate"));
    }
}
