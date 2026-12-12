# MineBlock Converter

A web app that turns a Minecraft build's material list into **exactly what you need to gather**, counted in stacks.

Build tutorials often open with a materials page: *"236 oak stairs, 36 birch gates, 6 beds..."*. But they don't tell you how many logs that is, or how many stacks to bring. MineBlock Converter works that out, and its shopping list lets you plan a whole build at once.

**Try it live: <https://mineblockconverter-web.onrender.com/>**

*It runs on Render's free plan, so if no one has visited for a while, the first load can take up to a minute while the server starts.*

![The calculator working out 236 cherry stairs: 354 cherry planks (5 stacks + 34) and 89 cherry logs (1 stack + 25)](docs/screenshot1.png)

## Features

- **Works back through every recipe step.** Banners need sticks, sticks need planks, planks need logs. The app follows the chain all the way to what you gather.
- **Recipes with more than one ingredient.** For example, a bed takes 3 wool + 3 planks, and a fence takes planks + sticks.
- **A shopping list for a whole build.** Add items, edit quantities in place, and get combined totals.
- **Leftovers are shared across the list.** Totals are worked out for the whole list at once, so spare planks from one item count toward the next. For example, 4 oak stairs + 2 oak buttons need 2 oak logs together, not 3, and the list tells you what combining saved.
- **Stack counts** next to every total, e.g. `300 planks (4 stacks + 44)`.
- **Every wood type:** oak, spruce, birch, jungle, acacia, dark oak, mangrove, cherry and pale oak, plus crimson and warped (which grow as stems and have no boats) and bamboo (a block of bamboo makes only 2 planks, and its boat is a raft). Pick an item, then its wood type, and totals are kept separate for each wood. Each wood type has its own icon colour, so you can tell the totals apart at a glance.
- **Any-wood items:** sticks, chests and beds can use planks of any wood, so they're counted as `planks (any wood)`.
- **158 items** across wood, stone, cobblestone and wool, including building blocks like planks and logs.
- **Copy the list** as plain text to paste into chat or notes.
- **Saved between visits:** your list stays in the browser.
- **Dark mode:** light theme is enabled by default and the theme is remembered across visits.

### Example

```
Oak Stairs    ×24   →  36 oak planks · 9 oak logs
Stone Stairs  ×8    →  12 stone · 12 cobblestone
Beds          ×2    →  6 wool · 6 planks (any wood) · 2 logs (any wood)
──────────────────────────────────────────────────────────────────────
Total: 36 oak planks · 12 stone · 6 wool · 6 planks (any wood) · 9 oak logs
       · 12 cobblestone · 2 logs (any wood)
```

The shopping list in the app, with a build's materials list turned into what to gather, kept separate for each wood type:

![A shopping list of 236 oak stairs, 36 birch gates, 6 beds and 36 stone slabs. What to gather: 89 oak logs, 18 birch logs, 23 logs of any wood, 18 wool and 18 cobblestone, plus the planks, sticks and stone they're crafted into](docs/screenshot2.png)

## How it works

Recipes form a small dependency graph. Items (Oak Stairs, Beds) are made from materials (Oak Planks, Wool), and those can be made from other materials (Oak Logs). Things with no recipe, like logs, cobblestone and wool, are gathered directly.

To work out a list, the server:

1. **Finds every material involved**, walking the recipe graph breadth-first from the items you picked.
2. **Processes materials in dependency order** using a topological sort (Kahn's algorithm). A material is only worked out once *every* recipe that uses it has added its share.
3. **Rounds up once per material**, on the combined amount. Because of step 2, rounding happens on the whole list's total rather than on each item separately.

New recipes are data. Adding a family means adding lines to [`RecipeRepository`](src/main/java/com/ananya/mineblockconverter/model/RecipeRepository.java):

```java
.ingredient("Planks", 4, of("Logs", 1))             // 1 log → 4 planks (any wood)
.ingredient("Sticks", 4, of("Planks", 2))           // 2 planks → 4 sticks
.item("Beds", 1, of("Wool", 3), of("Planks", 3))    // 3 wool + 3 planks → 1 bed
```

Wood types are generated: each one is a line like `new Wood("Crimson", "Stems", null)` (what it's gathered as, and its boat, if any), and every type gets the same stairs, slabs, doors, fences and so on.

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

## API

| Method | Endpoint | What it does |
|---|---|---|
| `GET` | `/materials` | Lists the items you can pick, in dropdown order |
| `GET` | `/materials/groups` | The same items, grouped by family (Oak, Spruce, ..., Stone, ...) |
| `GET` | `/materials/woods` | Each wood type and what its items are called, e.g. Crimson's logs are `Crimson Stems` |
| `GET` | `/convert?material=Beds&quantity=2` | Works out one item |
| `POST` | `/convert/batch` | Works out a whole list. Body: `{"Oak Stairs": 24, "Beds": 2}` |

## Project structure

```
src/main/java/com/ananya/mineblockconverter/
├── controller/   REST endpoints and error handling
├── model/        Recipe, RecipeBook, RecipeRepository (the recipe data) and result types
└── service/      ConverterService: the recipe-graph calculation
src/main/resources/static/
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
- [ ] Saved, named lists you can reopen
