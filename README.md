# MineBlock Converter

A web app that turns a Minecraft build's material list into **exactly what you need to gather**, counted in stacks.

Build tutorials often open with a materials page: *"236 oak stairs, 36 birch gates, 6 beds..."*. But they don't tell you how many logs that is, or how many stacks to bring. MineBlock Converter works that out, and its shopping list lets you plan a whole build at once.

**Try it live: <https://mineblockconverter-web.onrender.com/>**

*It runs on Render's free plan, so if no one has visited for a while, the first load can take up to a minute while the server starts.*

![The calculator working out 236 cherry stairs: 354 cherry planks (5 stacks + 34) and 89 cherry logs (1 stack + 25)](docs/screenshot1.png)

## Features

- **Recipes straight from Minecraft.** The recipes are read from the game's own data files (currently Minecraft 26.4.1), not typed in by hand, so the numbers match the game.
- **Uses the cheapest recipe.** When something can be made more than one way, the app picks the way that takes the fewest gathered items. For example, stone stairs come from the stonecutter (1 stone each) rather than the crafting table (6 stone for 4).
- **Works back through every recipe step.** Banners need sticks, sticks need planks, planks need logs. The app follows the chain all the way to what you gather.
- **Recipes with more than one ingredient.** For example, a bed takes 3 wool of its colour + 3 planks, and a fence takes planks + sticks.
- **A shopping list for a whole build.** Add items, edit quantities in place, and get combined totals.
- **Leftovers are shared across the list.** Totals are worked out for the whole list at once, so spare planks from one item count toward the next. For example, 4 oak stairs + 2 oak buttons need 2 oak logs together, not 3, and the list tells you what combining saved.
- **Stack counts** next to every total, e.g. `300 planks (4 stacks + 44)`.
- **Every wood type:** oak, spruce, birch, jungle, acacia, dark oak, mangrove, cherry, pale oak and poplar, plus crimson and warped (which grow as stems and have no boats) and bamboo (a block of bamboo makes only 2 planks, and its boat is a raft). Pick an item, then its wood type, and totals are kept separate for each wood. Each wood type has its own icon colour, so you can tell the totals apart at a glance.
- **Any-wood items:** sticks, chests and beds can use planks of any wood, so they're counted as `planks (any wood)`.
- **Every wool colour:** wool, carpets, beds and banners in all 16 colours, each with its own icon colour.
- **Dye my own wool:** coloured wool is normally counted as gathered, from dyed sheep. Tick this and it's counted as white wool + dye instead (1 of each per block, as in the crafting grid), for the result and the whole shopping list.
- **230 items** across wood, stone, cobblestone and wool, including building blocks like planks and logs.
- **Copy the list** as plain text to paste into chat or notes.
- **Saved between visits:** your list stays in the browser.
- **Dark mode:** light theme is enabled by default and the theme is remembered across visits.

### Example

```
Oak Stairs    ×24   →  36 oak planks · 9 oak logs
Stone Stairs  ×8    →  8 stone · 8 cobblestone
White Beds    ×2    →  6 white wool · 6 planks (any wood) · 2 logs (any wood)
──────────────────────────────────────────────────────────────────────
Total: 36 oak planks · 8 stone · 6 white wool · 6 planks (any wood) · 9 oak logs
       · 8 cobblestone · 2 logs (any wood)
```

The shopping list in the app, with a build's materials list turned into what to gather, kept separate for each wood type:

![A shopping list of 236 oak stairs, 36 birch gates, 6 beds and 36 stone slabs. What to gather: 89 oak logs, 18 birch logs, 23 logs of any wood, 18 wool and 18 cobblestone, plus the planks, sticks and stone they're crafted into](docs/screenshot2.png)

## How it works

Recipes form a small dependency graph. Items (Oak Stairs, Beds) are made from materials (Oak Planks, Wool), and those can be made from other materials (Oak Logs). Things with no recipe, like logs, cobblestone and wool, are gathered directly.

To work out a list, the server:

1. **Finds every material involved**, walking the recipe graph breadth-first from the items you picked.
2. **Processes materials in dependency order** using a topological sort (Kahn's algorithm). A material is only worked out once *every* recipe that uses it has added its share.
3. **Rounds up once per material**, on the combined amount. Because of step 2, rounding happens on the whole list's total rather than on each item separately.

### Where the recipes come from

Since Minecraft 1.13, the game keeps its recipes as small JSON data files. The oak stairs recipe draws the crafting grid as text:

```json
"pattern": ["#  ", "## ", "###"],
"key": { "#": "minecraft:oak_planks" },
"result": { "count": 4, "id": "minecraft:oak_stairs" }
```

[`RecipeImporter`](src/main/java/com/ananya/mineblockconverter/importer/RecipeImporter.java) reads these from the official `server.jar` and turns them into [`recipes.json`](src/main/resources/recipes.json) (6 oak planks → 4 oak stairs). It also keeps the game's English item names and its tags, the groups like "any planks" that recipes use. It only reads data files and never runs the game's code. The output has one recipe per line, so updating to a new Minecraft version shows up in `git diff` as a list of changed recipes.

### Picking one recipe per item

The game's recipes go in circles (iron ingots make iron blocks, which make iron ingots), and many items can be made more than one way. [`RecipeChooser`](src/main/java/com/ananya/mineblockconverter/model/RecipeChooser.java) gives every gathered item a cost of 1 and works out every other item's cost from its cheapest recipe, cheapest items first, in the style of Dijkstra's algorithm. Each item is only worked out from items that were already worked out, so the chosen recipes can never form a loop. When two recipes cost the same, it picks the one that makes fewer at a time, so there are fewer leftovers.

A short base list in [`RecipeRepository`](src/main/java/com/ananya/mineblockconverter/model/RecipeRepository.java) says where "what to gather" stops even though a recipe exists. Examples are ingots, gems, dyes, cobblestone and white wool, which can be crafted from string but is normally sheared.

## Tech stack

- **Backend:** Java 21, Spring Boot 4, Maven
- **Frontend:** HTML, CSS and plain JavaScript, with no framework
- **Tests:** JUnit 5

## Running it locally

You need **Java 21** or newer. Maven comes with the project, so you don't need to install it.

```bash
# macOS / Linux
./mvnw spring-boot:run

# Windows
mvnw.cmd spring-boot:run
```

Then open <http://localhost:8080>.

Run the tests with `./mvnw test` (or `mvnw.cmd test`).

### Updating the recipes for a new Minecraft version

Download the new `server.jar` (from minecraft.net, or the links in Mojang's [version list](https://piston-meta.mojang.com/mc/game/version_manifest_v2.json)), then run:

```bash
./mvnw compile exec:java -Dexec.mainClass=com.ananya.mineblockconverter.importer.RecipeImporter \
    -Dexec.args="path/to/server.jar src/main/resources/recipes.json"
```

It prints how many recipes it wrote and which kinds it skipped, such as smithing and dyeing armour.

## API

| Method | Endpoint | What it does |
|---|---|---|
| `GET` | `/materials` | Lists the items you can pick, in dropdown order |
| `GET` | `/materials/groups` | The same items, grouped by family (Oak, Spruce, ..., Stone, ...) |
| `GET` | `/materials/woods` | Each wood type and what its items are called, e.g. Crimson's logs are `Crimson Stems` |
| `GET` | `/convert?material=White%20Beds&quantity=2` | Works out one item |
| `POST` | `/convert/batch` | Works out a whole list. Body: `{"Oak Stairs": 24, "White Beds": 2}` |

Both `/convert` endpoints take `dyeWool=true` to count coloured wool as white wool + dye.

## Project structure

```
src/main/java/com/ananya/mineblockconverter/
├── controller/   REST endpoints and error handling
├── importer/     RecipeImporter: turns Minecraft's recipe files into recipes.json
├── model/        RecipeChooser (cheapest recipe per item), RecipeRepository (fills the
│                 RecipeBook), the recipe data format and result types
└── service/      ConverterService: the recipe-graph calculation
src/main/resources/
├── recipes.json  Minecraft's recipes, item names and tags
└── static/
    ├── index.html    The page
    ├── script.js     Calculator, shopping list, copy, dark mode
    └── styles.css
```

## Roadmap

- [x] Shopping list, saved between visits, with copy to clipboard
- [x] Dark mode
- [x] Stone, cobblestone and wool families
- [x] Recipes with more than one ingredient (beds, banners, fences, signs)
- [x] Building blocks like planks and logs can be picked directly
- [x] Group the item dropdown by family
- [x] Wood types (oak, spruce, dark oak, …) with totals for each type
- [x] Icon colours for each wood type
- [x] Recipes read from Minecraft's own data, using the cheapest recipe (stonecutter included)
- [ ] Every block in the game, with a searchable item picker
- [ ] Load a schematic file and turn it into a shopping list
- [ ] Download the list as a .txt or .csv file
- [ ] Saved, named lists you can reopen
