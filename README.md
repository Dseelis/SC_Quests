# SC Quests

![An illustrated quest journal and a branching chapter map](docs/quest-journal.svg)

**Minecraft 26.1.2 · NeoForge · Java 25**

SC Quests gives modpack authors an empty journal and an in-game editor. Build a trail of discoveries across chapters, reveal a hidden objective when a player finds its target, and let a party work toward the same reward together.

This branch is a development port. An in-game launch has yet to be verified.

## Start playing

Install the NeoForge build of SC Quests on the client and server. Open the journal with **F8**, the inventory shortcut or the quest book. Choose a quest to inspect its objectives, click an ingredient to look up its recipe with a compatible viewer, and claim earned rewards from the top toolbar.

## Build a quest line

Create a chapter in the editor, place two quests on the map and connect them with the right-click menu. A first quest might ask for any log using `#minecraft:logs`; the next could reveal a crafting goal and offer a choice of rewards. Save the chapter to publish it. The journal supports localized titles, item icons, custom frames and layered text or artwork.

| For players | For pack authors |
| --- | --- |
| Share objectives with a team and claim individual rewards | Set dependencies, optional tasks, hidden goals and repeat cooldowns |
| Pin a quest on the HUD and open recipes in EMI, JEI or REI | Reuse reward groups or import chapters and tables from FTB Quests |
| Claim team territory and manage visitor access | Store each chapter and reward group in its own SNBT file |

## Documentation

- [Player and editor guide](docs/README.md) — controls, teams, rewards, themes and the FTB importer.
- [Storage and migration](docs/quest-data.md) — catalog paths, task targets and world progress.
- [FTB Quests design reference](docs/ftb-quests-reference.md) — feature comparison for pack authors.

## Build from source

Use JDK 25 and the Gradle wrapper from this branch. Run `./gradlew build` to produce the mod in `build/libs/`. Use `./gradlew runClient` or `./gradlew runServer` for a development launch.
