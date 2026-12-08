package com.ananya.mineblockconverter.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Every recipe the app knows, and which things can be picked in the dropdown.
 *
 * There are three kinds of things:
 * <ul>
 *   <li><b>Items</b> you craft and place, like Stairs or Beds. They can be picked.</li>
 *   <li><b>Building blocks</b>, like Planks or Logs. They can be picked too, because builds
 *       use them directly. They also show up in "needs" and totals, since other items are
 *       made from them. Some are crafted (Planks from Logs), some gathered (Logs).</li>
 *   <li><b>Ingredients</b> you never place or can't pick, like Sticks, or the "any wood" Planks
 *       and Logs that sticks and chests are made from. They show up in "needs" and totals.</li>
 * </ul>
 * Anything without a recipe (Oak Logs, Cobblestone, Wool) is gathered directly.
 */
public class RecipeBook {
    private final Map<String, Recipe> recipes = new HashMap<>();
    private final List<String> selectable = new ArrayList<>();
    private final Set<String> materials = new HashSet<>();
    // Dropdown families in order, each with the names picked from it.
    private final Map<String, List<String>> families = new LinkedHashMap<>();
    private String currentFamily = "Other";
    // Wood type -> (kind of item -> its name in that wood), e.g. "Bamboo" -> ("Boats" -> "Bamboo Rafts")
    private final Map<String, Map<String, String>> woods = new LinkedHashMap<>();

    /** Starts a family: everything added after this, until the next family, belongs to it. */
    public RecipeBook family(String name) {
        if (families.containsKey(name)) {
            throw new IllegalStateException("The " + name + " family is in the recipe book twice.");
        }
        currentFamily = name;
        return this;
    }

    /** An item you craft and place, e.g. Stairs. */
    public RecipeBook item(String name, int output, Ingredient... inputs) {
        addRecipe(name, output, inputs);
        addSelectable(name);
        return this;
    }

    /** A building block that is crafted, e.g. Planks from Logs. */
    public RecipeBook block(String name, int output, Ingredient... inputs) {
        addRecipe(name, output, inputs);
        addSelectable(name);
        materials.add(name);
        return this;
    }

    /** A building block that is gathered directly, e.g. Logs. */
    public RecipeBook block(String name) {
        checkNew(name);
        addSelectable(name);
        materials.add(name);
        return this;
    }

    /** An ingredient you can't pick, e.g. Sticks. */
    public RecipeBook ingredient(String name, int output, Ingredient... inputs) {
        addRecipe(name, output, inputs);
        materials.add(name);
        return this;
    }

    /** An ingredient you can't pick that is gathered directly, e.g. Logs of any wood. */
    public RecipeBook ingredient(String name) {
        checkNew(name);
        materials.add(name);
        return this;
    }

    /**
     * Records that in a wood type, a kind of wood item has this name,
     * e.g. ("Crimson", "Logs", "Crimson Stems"). The name must already be in the book and pickable.
     */
    public RecipeBook woodItem(String wood, String kind, String name) {
        if (!selectable.contains(name)) {
            throw new IllegalStateException(name + " must be added before it's listed as a wood item.");
        }
        woods.computeIfAbsent(wood, type -> new LinkedHashMap<>()).put(kind, name);
        return this;
    }

    /** Every wood type, in order, with the name of each item it has. */
    public List<WoodType> woodTypes() {
        return woods.entrySet().stream()
                .map(wood -> new WoodType(wood.getKey(),
                        Collections.unmodifiableMap(new LinkedHashMap<>(wood.getValue()))))
                .toList();
    }

    /** The recipe for something, or null if it's gathered directly. */
    public Recipe recipe(String name) {
        return recipes.get(name);
    }

    /** What the dropdown offers, in order. */
    public List<String> selectableNames() {
        return List.copyOf(selectable);
    }

    /** The same names as {@link #selectableNames()}, split into families. */
    public List<MaterialGroup> groups() {
        return families.entrySet().stream()
                .map(family -> new MaterialGroup(family.getKey(), List.copyOf(family.getValue())))
                .toList();
    }

    public boolean isSelectable(String name) {
        return selectable.contains(name);
    }

    /** True for building blocks and ingredients: things that show up in "needs" and totals. */
    public boolean isMaterial(String name) {
        return materials.contains(name);
    }

    private void addSelectable(String name) {
        selectable.add(name);
        families.computeIfAbsent(currentFamily, family -> new ArrayList<>()).add(name);
    }

    private void addRecipe(String name, int output, Ingredient... inputs) {
        checkNew(name);
        recipes.put(name, new Recipe(name, output, List.of(inputs)));
    }

    private void checkNew(String name) {
        if (recipes.containsKey(name) || selectable.contains(name) || materials.contains(name)) {
            throw new IllegalStateException(name + " is in the recipe book twice.");
        }
    }
}
