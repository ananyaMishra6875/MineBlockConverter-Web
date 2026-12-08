package com.ananya.mineblockconverter.model;

import java.util.List;

public class RecipeRepository {

    /**
     * A wood type and how it differs from oak, the usual case.
     *
     * @param name   e.g. "Dark Oak"
     * @param source what you gather, e.g. "Logs", or "Stems" for nether wood
     * @param boat   what its boat is called, or null if it has none
     */
    private record Wood(String name, String source, String boat) {
    }

    private static final List<Wood> WOODS = List.of(
            new Wood("Oak", "Logs", "Boats"),
            new Wood("Spruce", "Logs", "Boats"),
            new Wood("Birch", "Logs", "Boats"),
            new Wood("Jungle", "Logs", "Boats"),
            new Wood("Acacia", "Logs", "Boats"),
            new Wood("Dark Oak", "Logs", "Boats"),
            new Wood("Mangrove", "Logs", "Boats"),
            new Wood("Cherry", "Logs", "Boats"),
            new Wood("Pale Oak", "Logs", "Boats"),
            // Nether wood grows as stems and has no boats
            new Wood("Crimson", "Stems", null),
            new Wood("Warped", "Stems", null));

    /**
     * Every recipe, in the order the dropdown shows them: each family starts with its
     * building blocks, then the items made from them. See {@link RecipeBook} for what
     * item, block and ingredient mean.
     */
    public static RecipeBook load() {
        RecipeBook book = new RecipeBook();

        for (Wood wood : WOODS) {
            String logs = wood.name() + " " + wood.source();
            book.family(wood.name())
                    .block(logs)
                    .block(wood.name() + " Planks", 4, of(logs, 1));
            addWoodItems(book, wood.name(), wood.boat());
        }

        // Bamboo: 9 bamboo make a block of bamboo, which makes only 2 planks. Its boat is a raft.
        book.family("Bamboo")
                .block("Bamboo")
                .block("Blocks of Bamboo", 1, of("Bamboo", 9))
                .block("Bamboo Planks", 2, of("Blocks of Bamboo", 1));
        addWoodItems(book, "Bamboo", "Rafts");

        // Sticks, chests and beds can be made from any type of planks, so they use "any wood"
        // Planks and Logs. These can't be picked: to place planks you pick a wood type.
        book.family("Any wood")
                .ingredient("Logs")
                .ingredient("Planks", 4, of("Logs", 1))
                .ingredient("Sticks", 4, of("Planks", 2))
                .item("Chests", 1, of("Planks", 8));

        return book
                .family("Stone")  // stone is smelted from cobblestone
                .block("Stone", 1, of("Cobblestone", 1))
                .item("Stone Stairs", 4, of("Stone", 6))
                .item("Stone Slabs", 6, of("Stone", 3))
                .item("Stone Bricks", 4, of("Stone", 4))
                .item("Stone Buttons", 1, of("Stone", 1))
                .item("Stone Pressure Plates", 1, of("Stone", 2))

                .family("Cobblestone")
                .block("Cobblestone")
                .item("Cobblestone Stairs", 4, of("Cobblestone", 6))
                .item("Cobblestone Slabs", 6, of("Cobblestone", 3))
                .item("Cobblestone Walls", 6, of("Cobblestone", 6))
                .item("Furnaces", 1, of("Cobblestone", 8))

                .family("Wool")  // wool is sheared from sheep
                .block("Wool")
                .item("Carpets", 3, of("Wool", 2))
                .item("Beds", 1, of("Wool", 3), of("Planks", 3))
                .item("Banners", 1, of("Wool", 6), of("Sticks", 1));
    }

    /** The items every wood type has, made from its own planks, e.g. "Spruce Stairs". */
    private static void addWoodItems(RecipeBook book, String wood, String boat) {
        String planks = wood + " Planks";
        book.item(wood + " Stairs", 4, of(planks, 6))
                .item(wood + " Slabs", 6, of(planks, 3))
                .item(wood + " Trapdoors", 2, of(planks, 6))
                .item(wood + " Doors", 3, of(planks, 6))
                .item(wood + " Gates", 1, of(planks, 2), of("Sticks", 4))
                .item(wood + " Fence Posts", 3, of(planks, 4), of("Sticks", 2))
                .item(wood + " Signs", 3, of(planks, 6), of("Sticks", 1))
                .item(wood + " Buttons", 1, of(planks, 1))
                .item(wood + " Pressure Plates", 1, of(planks, 2));
        if (boat != null) {
            book.item(wood + " " + boat, 1, of(planks, 5));
        }
    }

    private static Ingredient of(String item, int amount) {
        return new Ingredient(item, amount);
    }
}
