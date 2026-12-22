package com.ananya.mineblockconverter.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Picks one recipe for every item in Minecraft's recipe data: the cheapest, counted in
 * gathered items. Stone stairs, for example, come from the stonecutter (1 stone each)
 * rather than the crafting table (6 stone for 4).
 *
 * Items are worked out cheapest first, and each one only from items already worked out.
 * So the chosen recipes can never go in a circle, even though the game's recipes do
 * (iron ingots make iron blocks, which make iron ingots).
 *
 * Ids are the game's, e.g. "oak_stairs". An "any" item, like any planks, has its tag's id
 * with a "#", e.g. "#planks".
 */
public class RecipeChooser {

    /** Each crafting step adds this to an item's cost, so shorter routes win otherwise-equal ones. */
    private static final double STEP = 1e-6;
    // Costs closer than this are equal
    private static final double SAME = 1e-9;
    // On a tie, the crafting table is preferred
    private static final List<String> METHOD_ORDER = List.of("crafting", "stonecutter", "furnace", "axe");

    /** One ingredient of a chosen recipe, e.g. 6 × oak_planks. */
    public record Part(String item, int count) {
    }

    /**
     * How an item is made: {@code output} of it from {@code inputs}, or gathered directly if
     * {@code inputs} is empty.
     *
     * @param recipe the id of the game recipe used, or null if gathered
     * @param cost   how many gathered items one of it takes (roughly: more steps cost a tiny bit more)
     */
    public record Choice(String item, String recipe, String method, int output, List<Part> inputs, double cost) {
        public boolean gathered() {
            return inputs.isEmpty();
        }
    }

    private final Map<String, List<String>> tags;
    private final Set<String> anyTags;
    private final List<RecipeData.Entry> recipes = new ArrayList<>();
    private final Map<String, List<RecipeData.Entry>> usedBy = new HashMap<>();
    private final Map<String, Choice> chosen = new LinkedHashMap<>();
    // Each recipe's inputs as the game wrote them, to work out "any" items afterwards
    private final Map<String, RecipeData.Entry> recipesById = new HashMap<>();

    /**
     * @param data      the game's recipes
     * @param baseItems items where "what to gather" stops even though they have a recipe,
     *                  e.g. "iron_ingot"
     * @param anyTags   tags that stand for "any of these" in totals, e.g. "planks" for planks of
     *                  any wood. Other tags are replaced by their cheapest item.
     */
    public RecipeChooser(RecipeData data, Set<String> baseItems, Set<String> anyTags) {
        this(data, baseItems, anyTags, Set.of());
    }

    /**
     * @param recolouring recolouring recipes to use anyway, e.g. "dye_magenta_wool" (1 magenta
     *                    dye + 1 wool of another colour → 1 magenta wool). Other recolouring
     *                    recipes are left out.
     */
    public RecipeChooser(RecipeData data, Set<String> baseItems, Set<String> anyTags, Set<String> recolouring) {
        this.tags = data.tags();
        this.anyTags = Set.copyOf(anyTags);
        for (String tag : anyTags) {
            if (!tags.containsKey(tag)) {
                throw new IllegalArgumentException("No recipe uses the tag " + tag + ".");
            }
        }

        for (RecipeData.Entry recipe : data.recipes()) {
            // Recolouring (white dye + a bed of any colour → white bed) is left out unless asked for
            boolean unwantedRecolouring = recipe.id().startsWith("dye_") && !recolouring.contains(recipe.id());
            if (unwantedRecolouring || baseItems.contains(recipe.result())) continue;
            recipes.add(recipe);
        }
        recipes.addAll(strippingRecipes(data.names().keySet()));
        recipes.forEach(recipe -> recipesById.put(recipe.id(), recipe));

        Set<String> made = new LinkedHashSet<>();
        Set<String> everything = new LinkedHashSet<>(data.names().keySet());
        for (RecipeData.Entry recipe : recipes) {
            made.add(recipe.result());
            everything.add(recipe.result());
            for (RecipeData.Input input : recipe.inputs()) {
                for (String option : input.options()) {
                    for (String item : itemsOf(option)) {
                        everything.add(item);
                        usedBy.computeIfAbsent(item, key -> new ArrayList<>()).add(recipe);
                    }
                }
            }
        }
        for (String base : baseItems) {
            if (!everything.contains(base)) {
                throw new IllegalArgumentException("The base item " + base + " isn't in the game.");
            }
        }

        choose(everything.stream().filter(item -> !made.contains(item)).toList());
        anyTags.forEach(this::chooseAny);
    }

    /** How an item is made, if it can be made or gathered at all. */
    public Optional<Choice> choice(String item) {
        return Optional.ofNullable(chosen.get(item));
    }

    /** Every item that was worked out, cheapest first. */
    public Map<String, Choice> choices() {
        return Collections.unmodifiableMap(chosen);
    }

    // Stripping a log with an axe isn't a recipe in the game's data, but it's how you get stripped logs
    private static List<RecipeData.Entry> strippingRecipes(Set<String> names) {
        return names.stream()
                .filter(name -> name.startsWith("stripped_") && names.contains(name.substring("stripped_".length())))
                .map(name -> new RecipeData.Entry("axe_" + name, "axe", name, 1,
                        List.of(new RecipeData.Input(List.of(name.substring("stripped_".length())), 1))))
                .toList();
    }

    /** Gathered items cost 1 each; everything else is worked out from them, cheapest first. */
    private void choose(List<String> gathered) {
        PriorityQueue<Choice> queue = new PriorityQueue<>(RecipeChooser::compare);
        gathered.forEach(item -> queue.add(new Choice(item, null, null, 1, List.of(), 1)));

        while (!queue.isEmpty()) {
            Choice next = queue.poll();
            if (chosen.containsKey(next.item())) continue;  // a cheaper way was found first
            chosen.put(next.item(), next);
            for (RecipeData.Entry recipe : usedBy.getOrDefault(next.item(), List.of())) {
                if (!chosen.containsKey(recipe.result())) {
                    price(recipe).ifPresent(queue::add);
                }
            }
        }
    }

    // What a recipe costs, using the cheapest option for each input; empty if an input can't be had yet
    private Optional<Choice> price(RecipeData.Entry recipe) {
        Map<String, Integer> parts = new LinkedHashMap<>();
        double cost = 0;
        for (RecipeData.Input input : recipe.inputs()) {
            String bestItem = null;
            double bestCost = Double.MAX_VALUE;
            for (String option : input.options()) {
                String item = option;
                double optionCost = Double.MAX_VALUE;
                for (String member : itemsOf(option)) {
                    Choice choice = chosen.get(member);
                    if (choice == null || choice.cost() >= optionCost - SAME) continue;
                    optionCost = choice.cost();
                    // "Any planks" stays as it is; any other tag becomes its cheapest item
                    if (!isAnyTag(option)) item = member;
                }
                if (optionCost < bestCost - SAME) {
                    bestItem = item;
                    bestCost = optionCost;
                }
            }
            if (bestItem == null) return Optional.empty();
            parts.merge(bestItem, input.count(), Integer::sum);
            cost += bestCost * input.count();
        }
        List<Part> inputs = parts.entrySet().stream().map(part -> new Part(part.getKey(), part.getValue())).toList();
        return Optional.of(new Choice(recipe.result(), recipe.id(), recipe.method(), recipe.count(), inputs,
                cost / recipe.count() + STEP));
    }

    /**
     * Works out an "any" item, e.g. any planks, the way its cheapest member is made. Oak
     * planks come from oak logs, so any planks come from any logs (the "logs" tag holds
     * every oak log).
     */
    private void chooseAny(String tag) {
        String anyItem = "#" + tag;
        if (chosen.containsKey(anyItem)) return;
        Choice cheapest = tags.get(tag).stream()
                .map(chosen::get)
                .filter(Objects::nonNull)
                .min(Comparator.comparingDouble(Choice::cost))
                .orElseThrow(() -> new IllegalStateException("Nothing in the tag " + tag + " can be made."));
        if (cheapest.gathered()) {
            chosen.put(anyItem, new Choice(anyItem, null, null, 1, List.of(), cheapest.cost()));
            return;
        }

        RecipeData.Entry recipe = recipesById.get(cheapest.recipe());
        List<Part> inputs = new ArrayList<>();
        for (int i = 0; i < recipe.inputs().size(); i++) {
            RecipeData.Input input = recipe.inputs().get(i);
            Set<String> items = new LinkedHashSet<>();
            input.options().forEach(option -> items.addAll(itemsOf(option)));
            String wider = anyTags.stream()
                    .filter(other -> !other.equals(tag) && Set.copyOf(tags.get(other)).containsAll(items))
                    .findFirst().orElse(null);
            if (wider != null) {
                chooseAny(wider);
                inputs.add(new Part("#" + wider, input.count()));
            } else {
                inputs.add(cheapest.inputs().get(i));
            }
        }
        chosen.put(anyItem, new Choice(anyItem, cheapest.recipe(), cheapest.method(), cheapest.output(),
                inputs, cheapest.cost()));
    }

    private boolean isAnyTag(String option) {
        return option.startsWith("#") && anyTags.contains(option.substring(1));
    }

    // "#planks" → every kind of planks; "oak_planks" → just that
    private List<String> itemsOf(String option) {
        if (!option.startsWith("#")) return List.of(option);
        List<String> items = tags.get(option.substring(1));
        if (items == null) {
            throw new IllegalArgumentException("Unknown tag " + option + ".");
        }
        return items;
    }

    /**
     * Cheaper first. On a tie: the recipe that makes fewer at a time (fewer leftovers, so a
     * stonecutter's 1 wall beats the crafting table's 6), then the crafting table, then by id.
     */
    private static int compare(Choice a, Choice b) {
        if (Math.abs(a.cost() - b.cost()) > SAME) return Double.compare(a.cost(), b.cost());
        if (a.output() != b.output()) return Integer.compare(a.output(), b.output());
        int byMethod = Integer.compare(methodRank(a), methodRank(b));
        if (byMethod != 0) return byMethod;
        return String.valueOf(a.recipe()).compareTo(String.valueOf(b.recipe()));
    }

    private static int methodRank(Choice choice) {
        return choice.method() == null ? -1 : METHOD_ORDER.indexOf(choice.method());
    }
}
