package com.ananya.mineblockconverter;

import com.ananya.mineblockconverter.model.BatchResult;
import com.ananya.mineblockconverter.model.ConversionResult;
import com.ananya.mineblockconverter.model.Ingredient;
import com.ananya.mineblockconverter.model.MaterialGroup;
import com.ananya.mineblockconverter.model.ResourceAmount;
import com.ananya.mineblockconverter.model.WoodType;
import com.ananya.mineblockconverter.service.ConverterService;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ConverterServiceTests {

    private final ConverterService service = new ConverterService();

    // needs("Planks", 12, "Logs", 3) -> [12 Planks, 3 Logs]
    private static List<ResourceAmount> needs(Object... itemsAndCounts) {
        List<ResourceAmount> list = new ArrayList<>();
        for (int i = 0; i < itemsAndCounts.length; i += 2) {
            list.add(new ResourceAmount((String) itemsAndCounts[i], ((Number) itemsAndCounts[i + 1]).longValue()));
        }
        return list;
    }

    @Test
    void calculatesStairsAndLogs() {
        ConversionResult result = service.convert("Oak Stairs", 5);

        assertEquals(needs("Oak Planks", 12, "Oak Logs", 3), result.needs());
        assertEquals(4, result.recipeOutput());
        assertEquals(List.of(new Ingredient("Oak Planks", 6)), result.recipeInputs());
    }

    @Test
    void everyWoodTypeHasItsOwnFamily() {
        assertEquals(needs("Dark Oak Planks", 12, "Dark Oak Logs", 3),
                service.convert("Dark Oak Stairs", 5).needs());
        assertEquals(needs("Cherry Planks", 5, "Cherry Logs", 2),
                service.convert("Cherry Boats", 1).needs());
    }

    @Test
    void netherWoodComesFromStemsAndHasNoBoats() {
        assertEquals(needs("Crimson Planks", 12, "Crimson Stems", 3),
                service.convert("Crimson Stairs", 5).needs());
        assertFalse(service.getMaterialNames().contains("Crimson Boats"));
        assertFalse(service.getMaterialNames().contains("Warped Boats"));
    }

    @Test
    void bambooWorksBackToBambooAndHasRafts() {
        // 4 stairs need 6 planks. A block of bamboo makes only 2 planks, so that's 3 blocks,
        // and each block takes 9 bamboo.
        assertEquals(needs("Bamboo Planks", 6, "Blocks of Bamboo", 3, "Bamboo", 27),
                service.convert("Bamboo Stairs", 4).needs());
        assertEquals(needs("Bamboo Planks", 5, "Blocks of Bamboo", 3, "Bamboo", 27),
                service.convert("Bamboo Rafts", 1).needs());
        assertFalse(service.getMaterialNames().contains("Bamboo Boats"));
    }

    @Test
    void woodTypesSayWhatEachItemIsCalled() {
        Map<String, WoodType> woods = new LinkedHashMap<>();
        service.getWoodTypes().forEach(wood -> woods.put(wood.name(), wood));

        assertEquals(13, woods.size());
        assertEquals(List.of("Logs", "Planks", "Stairs", "Slabs", "Trapdoors", "Doors", "Fence Gates",
                        "Fences", "Signs", "Buttons", "Pressure Plates", "Boats"),
                List.copyOf(woods.get("Oak").items().keySet()));
        assertEquals("Dark Oak Stairs", woods.get("Dark Oak").items().get("Stairs"));
        // Nether wood: logs are stems, and there are no boats
        assertEquals("Crimson Stems", woods.get("Crimson").items().get("Logs"));
        assertFalse(woods.get("Crimson").items().containsKey("Boats"));
        // Bamboo: a block of bamboo takes the place of logs, and its boat is a raft
        assertEquals("Blocks of Bamboo", woods.get("Bamboo").items().get("Logs"));
        assertEquals("Bamboo Rafts", woods.get("Bamboo").items().get("Boats"));
        // Every name the picker can produce can be worked out
        woods.values().forEach(wood -> wood.items().values().forEach(name ->
                assertTrue(service.getMaterialNames().contains(name), name)));
    }

    @Test
    void chestsUsePlanksOfAnyWood() {
        assertEquals(needs("Planks", 16, "Logs", 4), service.convert("Chests", 2).needs());
    }

    @Test
    void poplarIsAWoodTypeToo() {
        // Poplar was added in Minecraft 26.4 and came in with the game's data
        assertEquals(needs("Poplar Planks", 6, "Poplar Logs", 2), service.convert("Poplar Stairs", 4).needs());
    }

    @Test
    void stoneStairsComeFromTheStonecutter() {
        ConversionResult result = service.convert("Stone Stairs", 8);

        // The stonecutter makes 1 stair from 1 stone; the crafting table would need 12 stone for 8
        assertEquals(needs("Stone", 8, "Cobblestone", 8), result.needs());
        assertEquals(1, result.recipeOutput());
        assertEquals(List.of(new Ingredient("Stone", 1)), result.recipeInputs());
    }

    @Test
    void equallyCheapRecipesPreferFewerLeftovers() {
        // Slabs cost half a stone either way, but the stonecutter makes 2 at a time, not 6
        assertEquals(needs("Stone", 2, "Cobblestone", 2), service.convert("Stone Slabs", 3).needs());
        // Same for walls: 1 at a time, so 7 walls are 7 cobblestone (two crafts of 6 would be 12)
        assertEquals(needs("Cobblestone", 7), service.convert("Cobblestone Walls", 7).needs());
    }

    @Test
    void cobblestoneItemsNeedOnlyCobblestone() {
        // Furnaces take any stone crafting material; cobblestone is listed first, so it's used
        assertEquals(needs("Cobblestone", 24), service.convert("Furnaces", 3).needs());
        // Cobblestone stairs could also be cut from stone, but that would mean smelting it first
        assertEquals(needs("Cobblestone", 5), service.convert("Cobblestone Stairs", 5).needs());
    }

    @Test
    void stoneAndCobblestoneItemsShareCobblestone() {
        Map<String, Integer> list = new LinkedHashMap<>();
        list.put("Stone Stairs", 8);  // 8 stone, smelted from 8 cobblestone
        list.put("Furnaces", 1);      // 8 cobblestone

        BatchResult result = service.convertBatch(list);

        assertEquals(needs("Stone", 8, "Cobblestone", 16), result.totals());
    }

    @Test
    void calculatesCarpetsWithNothingBehindWool() {
        ConversionResult result = service.convert("White Carpets", 30);

        assertEquals(needs("White Wool", 20), result.needs());  // 2 wool make 3 carpets
    }

    @Test
    void bedsNeedWoolAndPlanks() {
        ConversionResult result = service.convert("White Beds", 2);

        assertEquals(needs("White Wool", 6, "Planks", 6, "Logs", 2), result.needs());
        assertEquals(List.of(new Ingredient("White Wool", 3), new Ingredient("Planks", 3)), result.recipeInputs());
    }

    @Test
    void woolItemsComeInEveryColour() {
        // Coloured wool is gathered from dyed sheep, so red beds stop at red wool, not dye
        assertEquals(needs("Red Wool", 3, "Planks", 3, "Logs", 1), service.convert("Red Beds", 1).needs());
        assertEquals(needs("Light Blue Wool", 2), service.convert("Light Blue Carpets", 3).needs());
        // White wool can be crafted from string, but it's on the base list, so it stops there too
        assertEquals(needs("White Wool", 2), service.convert("White Carpets", 3).needs());
    }

    @Test
    void dyeingYourOwnWoolNeedsWhiteWoolAndDye() {
        // Usually coloured wool is gathered from dyed sheep
        assertEquals(needs("Magenta Wool", 200), service.convert("Magenta Wool", 200).needs());

        // Dyed in the crafting grid instead: 1 dye + 1 white wool make 1 magenta wool
        ConversionResult dyed = service.convert("Magenta Wool", 200, true);
        assertEquals(needs("Magenta Wool", 200, "Magenta Dye", 200, "White Wool", 200), dyed.needs());
        assertEquals(List.of(new Ingredient("Magenta Dye", 1), new Ingredient("White Wool", 1)), dyed.recipeInputs());
    }

    @Test
    void dyeingYourOwnWoolCarriesThroughToCarpetsBedsAndBanners() {
        assertEquals(needs("Red Wool", 2, "Red Dye", 2, "White Wool", 2),
                service.convert("Red Carpets", 3, true).needs());
        assertEquals(needs("Red Wool", 3, "Planks", 3, "Red Dye", 3, "White Wool", 3, "Logs", 1),
                service.convert("Red Beds", 1, true).needs());
        // White wool has nothing to dye
        assertEquals(needs("White Wool", 2), service.convert("White Carpets", 3, true).needs());
    }

    @Test
    void dyeingYourOwnWoolWorksForTheWholeList() {
        Map<String, Integer> list = new LinkedHashMap<>();
        list.put("White Carpets", 3);  // 2 white wool
        list.put("Blue Wool", 10);     // 10 white wool + 10 blue dye

        assertEquals(needs("Blue Wool", 10, "White Wool", 12, "Blue Dye", 10),
                service.convertBatch(list, true).totals());
        assertEquals(needs("Blue Wool", 10, "White Wool", 2), service.convertBatch(list).totals());
    }

    @Test
    void bannersWorkBackThroughSticks() {
        ConversionResult result = service.convert("White Banners", 2);

        // 2 sticks is one craft (2 planks make 4 sticks), and 2 planks need 1 log
        assertEquals(needs("White Wool", 12, "Sticks", 2, "Planks", 2, "Logs", 1), result.needs());
    }

    @Test
    void fencesGatesAndSignsNeedSticksToo() {
        // Sticks can be made from any wood, so their planks are counted as "any wood"
        // Planks and Logs (2 planks make 4 sticks), apart from the oak the item itself uses.
        // Fences ×3: 4 oak planks + 2 sticks
        assertEquals(needs("Oak Planks", 4, "Sticks", 2, "Oak Logs", 1, "Planks", 2, "Logs", 1),
                service.convert("Oak Fences", 3).needs());
        // Fence Gates ×1: 4 sticks + 2 oak planks (the game lists the sticks first)
        assertEquals(needs("Sticks", 4, "Oak Planks", 2, "Planks", 2, "Oak Logs", 1, "Logs", 1),
                service.convert("Oak Fence Gates", 1).needs());
        // Signs ×3: 6 oak planks + 1 stick
        assertEquals(needs("Oak Planks", 6, "Sticks", 1, "Oak Logs", 2, "Planks", 2, "Logs", 1),
                service.convert("Oak Signs", 3).needs());
    }

    @Test
    void listTotalsShareLeftoversBetweenItems() {
        Map<String, Integer> list = new LinkedHashMap<>();
        list.put("Oak Stairs", 4);   // 6 planks: 2 logs on its own
        list.put("Oak Buttons", 2);  // 2 planks: 1 log on its own

        BatchResult result = service.convertBatch(list);

        assertEquals(2, result.items().size());
        // Together it's 8 planks, which is 2 logs, not 3
        assertEquals(needs("Oak Planks", 8, "Oak Logs", 2), result.totals());
    }

    @Test
    void listTotalsKeepWoodTypesApart() {
        Map<String, Integer> list = new LinkedHashMap<>();
        list.put("Oak Stairs", 4);     // 6 oak planks
        list.put("Spruce Stairs", 4);  // 6 spruce planks
        list.put("Chests", 1);         // 8 planks of any wood

        BatchResult result = service.convertBatch(list);

        assertEquals(needs("Oak Planks", 6, "Spruce Planks", 6, "Planks", 8,
                "Oak Logs", 2, "Spruce Logs", 2, "Logs", 2), result.totals());
    }

    @Test
    void listTotalsKeepFamiliesApart() {
        Map<String, Integer> list = new LinkedHashMap<>();
        list.put("Oak Stairs", 24);
        list.put("Stone Stairs", 8);
        list.put("White Carpets", 30);

        BatchResult result = service.convertBatch(list);

        assertEquals(needs("Oak Planks", 36, "Stone", 8, "White Wool", 20, "Oak Logs", 9, "Cobblestone", 8),
                result.totals());
    }

    @Test
    void buildingBlocksCanBePickedButSticksAndAnyWoodCant() {
        assertTrue(service.getMaterialNames().containsAll(
                List.of("Oak Logs", "Oak Planks", "Stone", "Cobblestone", "White Wool")));
        for (String hidden : List.of("Sticks", "Planks", "Logs", "Bamboo")) {
            assertFalse(service.getMaterialNames().contains(hidden));
            assertThrows(IllegalArgumentException.class, () -> service.convert(hidden, 4));
        }
    }

    @Test
    void dropdownStartsEachFamilyWithItsBlocks() {
        List<String> names = service.getMaterialNames();

        assertEquals(List.of("Oak Logs", "Oak Planks", "Oak Stairs"), names.subList(0, 3));
        assertEquals(names.indexOf("Stone Stairs") - 1, names.indexOf("Stone"));
    }

    @Test
    void dropdownIsGroupedByFamily() {
        List<MaterialGroup> groups = service.getMaterialGroups();

        assertEquals(List.of("Oak", "Spruce", "Birch", "Jungle", "Acacia", "Dark Oak", "Mangrove",
                        "Cherry", "Pale Oak", "Poplar", "Crimson", "Warped", "Bamboo", "Any wood",
                        "Stone", "Cobblestone", "Wool"),
                groups.stream().map(MaterialGroup::family).toList());
        // 16 colours each of wool, carpets, beds and banners
        List<String> wool = groups.getLast().items();
        assertEquals(64, wool.size());
        assertEquals(List.of("White Wool", "Orange Wool"), wool.subList(0, 2));
        assertEquals(List.of("White Carpets", "White Beds", "White Banners"),
                List.of(wool.get(16), wool.get(32), wool.get(48)));
        assertEquals(List.of("Chests"), groups.get(13).items());
        // The groups hold the same names, in the same order, as the plain list
        assertEquals(service.getMaterialNames(),
                groups.stream().flatMap(group -> group.items().stream()).toList());
    }

    @Test
    void craftedBlockListsItselfAndWhatItsMadeFrom() {
        ConversionResult result = service.convert("Oak Planks", 20);

        assertEquals(needs("Oak Planks", 20, "Oak Logs", 5), result.needs());
        assertEquals(List.of(new Ingredient("Oak Logs", 1)), result.recipeInputs());
        assertEquals(4, result.recipeOutput());
    }

    @Test
    void gatheredBlockHasNoRecipe() {
        ConversionResult result = service.convert("Oak Logs", 64);

        assertEquals(needs("Oak Logs", 64), result.needs());
        assertEquals(List.of(), result.recipeInputs());
        assertEquals(0, result.recipeOutput());
    }

    @Test
    void pickedBlocksAddToWhatItemsNeed() {
        Map<String, Integer> list = new LinkedHashMap<>();
        list.put("Oak Planks", 10);  // to place
        list.put("Oak Stairs", 4);   // 6 more planks to craft
        list.put("Oak Logs", 8);     // to place, on top of the logs for the planks

        BatchResult result = service.convertBatch(list);

        // 16 planks is 4 logs, plus the 8 picked = 12 logs
        assertEquals(needs("Oak Planks", 16, "Oak Logs", 12), result.totals());
    }

    @Test
    void rejectsUnknownMaterial() {
        assertThrows(IllegalArgumentException.class,
                () -> service.convert("Rockets", 1));
    }

    @Test
    void rejectsInvalidQuantity() {
        assertThrows(IllegalArgumentException.class,
                () -> service.convert("Oak Slabs", 0));
        assertThrows(IllegalArgumentException.class,
                () -> service.convert("Oak Slabs", 1_000_001));
    }

    @Test
    void rejectsEmptyOrIncompleteList() {
        assertThrows(IllegalArgumentException.class, () -> service.convertBatch(Map.of()));

        Map<String, Integer> missingQuantity = new LinkedHashMap<>();
        missingQuantity.put("Oak Stairs", null);
        assertThrows(IllegalArgumentException.class, () -> service.convertBatch(missingQuantity));
    }
}
