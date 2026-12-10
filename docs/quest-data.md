# Storage and migration

The book belongs to the Minecraft instance or dedicated server. Each world keeps its own progression.

| Path | Contents |
| --- | --- |
| `config/sc_quests/catalog/pack.snbt` | Book title, icon, translations and quest order |
| `config/sc_quests/catalog/chapters/*.snbt` | One chapter per file, including its appearance and quests |
| `config/sc_quests/catalog/reward_groups/*.snbt` | One reusable reward group per file |
| `<world>/data/sc_qeusts_progress.dat` | Personal and team progression |
| `<world>/data/sc_qeusts_territory.dat` | Team territories |

Copy the entire catalog directory to move a book. Restart the game or server, or run `/reload`. On first load without a split catalog, the mod checks the legacy `config/sc_quests/quests.snbt`, then `<world>/sc_quests/quests.snbt`. The original file is retained. JSON datapacks under `data/<namespace>/sc_quests/` can supply an initial book. Saving the editor makes the SNBT catalog authoritative, including for an empty book.

## Chapter format

Clipboard SNBT contains a `pack` object and `chapters` and `quests` lists. A chapter has an `id`, `title`, `order` and `look` settings for the group, icons, starting quest, background and decorations. The chapter's `hidden` flag hides it from players.

Quest fields include `id`, `chapter`, `title`, `description`, `icon`, `x`, `y`, `requires`, `tasks`, `rewards` and `xp`. Each entry in `requires` identifies a prerequisite quest. Keep quest and task IDs stable when editing text or coordinates because saved progress refers to these IDs. Under `texts`, the `titles` and `descriptions` maps use Minecraft locale codes such as `en_us`. Icons retain the item ID and any specified stack components.

## Task targets

Each task has an `id`, `type` and `count`. Use a count of one for location, advancement and manual-check goals.

| Type | Target and counting rule |
| --- | --- |
| `ITEM` | Item ID or tag such as `#minecraft:logs`. Counts matching items held by online team members. |
| `CRAFT` | Item ID. Counts items crafted after unlocking the quest. |
| `KILL` | Entity ID or entity tag. Counts kills after unlock. |
| `ADVANCEMENT` | Advancement ID or `ID#criterion`. Earlier achievements qualify. |
| `BIOME`, `STRUCTURE`, `DIMENSION` | Registry ID. Checks the player's current location. |
| `AREA` | Sphere, e.g. `minecraft:overworld@120,64,-80,16` for a radius of 16 blocks. |
| `BOX` | `dimension@x,y,z,width,height,depth`. Use `*` to match any dimension. |
| `XP`, `LEVEL` | Experience points or levels. Supports possession or manual submission. |
| `STAT` | Minecraft statistic ID such as `minecraft:jump`. |
| `CHECK` | Manual checkmark. The target can be omitted. |

Task reveal modes are `VISIBLE`, `WHEN_UNLOCKED`, `AFTER_PREVIOUS` and `ON_COMPLETION`. Use `optional` for a bonus objective and `consume` for manual item or experience submissions. Partial submissions persist.

For a specific item, `ITEM` and `CRAFT` can match selected `components`, for example `[minecraft:damage=5]`. Unspecified components are unrestricted. On a compatible server with FTB Filter System, an expression such as `ftb:item(minecraft:iron_ingot)` delegates matching to the filter while the configured item supplies the icon. The original integration targets FTB Filter System 21.1.4+ on Minecraft 1.21.1. [Filter syntax](https://github.com/FTBTeam/FTB-Filter-System/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbfiltersystem/api/filter/SmartFilter.java)

## Quest rules and rewards

`rules.visibility` accepts `VISIBLE`, `UNTIL_UNLOCKED` and `ALWAYS_HIDDEN`. Legacy `rules.hidden` migrates to `UNTIL_UNLOCKED` when enabled. Rules also control task order, minimum prerequisites, repeats and frame appearance. Use `shape` for the outline and `frameStyle` for `THEME`, `CLASSIC` or `STEAM_CORE`. Older quests default to `THEME`.

Item rewards have `item`, `count` and optional stack `components`. Set `rewardMode` to `ALL`, `CHOICE` or `WEIGHTED`. Individual entries can carry a `weight`. In all-items mode, an entry with a stable `id` can use `autoClaim`. Set `rules.autoClaim` for automatic quest rewards or `rules.excludeFromBulk` to skip a quest during bulk claims. Player choice requires a manual claim. Experience points and levels are granted with the main reward.


## Migrate FTB world data

1. Import and publish the FTB quest book first. Keep the original chapter files in `config/ftbquests/quests/chapters/` so reward IDs can be matched.
2. Copy the source world's `ftbteams/`, `ftbquests/` and `ftbchunks/` folders into the target world directory if you are migrating between worlds. The importer reads the FTB 1.21.1 SNBT format.
3. As a game master, run `/scquests import-ftb preview`. Review the number of teams, progress records, reward claims, chunks and skipped entries.
4. Run `/scquests import-ftb apply` to write the migration to SC Quests. The original FTB files remain available. Name and membership conflicts, existing quest records and existing claims are preserved. Claims and force-load flags follow the target server's limits.

Party owners keep ownership. Other members become regular teammates. Personal FTB land creates a one-player team when there is no membership conflict. The importer carries over matching completed quests, task counts and fully claimed rewards. Partial rewards, repeatable cycles and mismatched IDs require manual review. FTB ranks and FTB-specific protection rules are outside the migration.
