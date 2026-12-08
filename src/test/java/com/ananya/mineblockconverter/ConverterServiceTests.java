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

        assertEquals(12, woods.size());
        assertEquals(List.of("Logs", "Planks", "Stairs", "Slabs", "Trapdoors", "Doors", "Gates",
                        "Fence Posts", "Signs", "Buttons", "Pressure Plates", "Boats"),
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
    void calculatesStoneStairsAndCobblestone() {
        ConversionResult result = service.convert("Stone Stairs", 8);

        assertEquals(needs("Stone", 12, "Cobblestone", 12), result.needs());
    }

    @Test
    void cobblestoneItemsNeedOnlyCobblestone() {
        assertEquals(needs("Cobblestone", 24), service.convert("Furnaces", 3).needs());
        // 7 walls is two crafts of 6
        assertEquals(needs("Cobblestone", 12), service.convert("Cobblestone Walls", 7).needs());
    }

    @Test
    void stoneAndCobblestoneItemsShareCobblestone() {
        Map<String, Integer> list = new LinkedHashMap<>();
        list.put("Stone Stairs", 8);  // 12 stone, smelted from 12 cobblestone
        list.put("Furnaces", 1);      // 8 cobblestone

        BatchResult result = service.convertBatch(list);

        assertEquals(needs("Stone", 12, "Cobblestone", 20), result.totals());
    }

    @Test
    void calculatesCarpetsWithNothingBehindWool() {
        ConversionResult result = service.convert("Carpets", 30);

        assertEquals(needs("Wool", 20), result.needs());  // 2 wool make 3 carpets
    }

    @Test
    void bedsNeedWoolAndPlanks() {
        ConversionResult result = service.convert("Beds", 2);

        assertEquals(needs("Wool", 6, "Planks", 6, "Logs", 2), result.needs());
        assertEquals(List.of(new Ingredient("Wool", 3), new Ingredient("Planks", 3)), result.recipeInputs());
    }

    @Test
    void bannersWorkBackThroughSticks() {
        ConversionResult result = service.convert("Banners", 2);

        // 2 sticks is one craft (2 planks make 4 sticks), and 2 planks need 1 log
        assertEquals(needs("Wool", 12, "Sticks", 2, "Planks", 2, "Logs", 1), result.needs());
    }

    @Test
    void fencesGatesAndSignsNeedSticksToo() {
        // Sticks can be made from any wood, so their planks are counted as "any wood"
        // Planks and Logs (2 planks make 4 sticks), apart from the oak the item itself uses.
        // Fence Posts ×3: 4 oak planks + 2 sticks
        assertEquals(needs("Oak Planks", 4, "Sticks", 2, "Oak Logs", 1, "Planks", 2, "Logs", 1),
                service.convert("Oak Fence Posts", 3).needs());
        // Gates ×1: 2 oak planks + 4 sticks
        assertEquals(needs("Oak Planks", 2, "Sticks", 4, "Oak Logs", 1, "Planks", 2, "Logs", 1),
                service.convert("Oak Gates", 1).needs());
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
        list.put("Carpets", 30);

        BatchResult result = service.convertBatch(list);

        assertEquals(needs("Oak Planks", 36, "Stone", 12, "Wool", 20, "Oak Logs", 9, "Cobblestone", 12),
                result.totals());
    }

    @Test
    void buildingBlocksCanBePickedButSticksAndAnyWoodCant() {
        assertTrue(service.getMaterialNames().containsAll(
                List.of("Oak Logs", "Oak Planks", "Stone", "Cobblestone", "Wool")));
        for (String hidden : List.of("Sticks", "Planks", "Logs")) {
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
                        "Cherry", "Pale Oak", "Crimson", "Warped", "Bamboo", "Any wood",
                        "Stone", "Cobblestone", "Wool"),
                groups.stream().map(MaterialGroup::family).toList());
        assertEquals(List.of("Wool", "Carpets", "Beds", "Banners"), groups.getLast().items());
        assertEquals(List.of("Chests"), groups.get(12).items());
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
