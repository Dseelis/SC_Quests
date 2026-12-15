# Playing and editing

## Open the journal

Press **F8**, use the quest book, or click its inventory shortcut. Rebind the key in Minecraft Controls. A fresh installation opens with an empty book. On an existing server the journal opens the book published by its author.

Select a chapter on the left, then a quest on the map. Drag the panel dividers to resize them. Scroll to zoom and drag empty space to pan. **Ctrl+F** searches visible chapters and quests. The star pins a quest to the HUD for the current session. The quest card shows task progress and the conditions for unlocking it. Completion notifications also appear while the journal is closed.

Click an item in a collection or crafting task, or an item reward, to open its recipe. For tags, the displayed item determines the recipe. Select EMI, JEI or REI in journal settings or set `recipeViewer` in `config/sc_qeusts-client.toml`. Auto tries EMI, JEI, then REI. Closing the recipe returns to the selected quest. The inventory shortcut appears by the viewer search when available, with a sidebar or inventory shortcut as a fallback.

The journal gear has two map text settings. **Quest labels on the map** defaults to off and uses the existing zoom and spacing rules when enabled. **Quest name on hover** defaults to on. Turning it off keeps quest status in the hover tooltip.

Open **Now** in the journal toolbar to find rewards ready to claim, your pinned quest and unlocked quests in progress. Search the list and select a row to focus that quest on the chapter map. Secret objectives remain hidden until their reveal conditions are met. Click the chapter list heading to open the chapter overview with completion counts and cross-chapter prerequisites.

The journal gear also lets you choose a solid line, arrows or a flowing highlight for dependency links. Arrows and highlights travel from the prerequisite to its dependent quest. The flowing highlight is the default. This setting applies to the journal and editor.

## Play with a team

Open **Team**, enter a name and create the team. The owner can type part of an online player's name, select a suggestion by skin or nickname, then send an invitation. The recipient can accept in the team window. The owner is marked in the member list and can change the team color and item icon from the team window. A new team starts its own progression. Leaving restores the player's personal progression.

Crafts, kills and checkmarks advance the shared quest. Inventory tasks add up matching stacks held by online members. Each player claims their own rewards. Use the rewards icon at the top to claim everything eligible. Open quests with a reward choice individually. Repeatable team quests become available again after the cooldown and after current members have claimed their rewards. If the owner leaves, the longest-standing member takes ownership. The team dissolves when its last member leaves.

### Claim territory

Claims belong to your current team. The map labels connected claimed areas with their team name. Operators can select an existing claim and use **Transfer chunk** to choose a different team. Left-drag to select a rectangle of chunks. The claim button shows the number of free chunks. Confirm to claim the free chunks within the border in one operation. The server checks the team limit again before saving the claims.


Open **Team → Territory Map**. Left-click a chunk to select it, right-drag to pan and scroll to zoom. The map draws terrain received by the client in the current dimension. Gold marks a force-loaded chunk. The default allowance is **50 claimed chunks per team**, including up to **6 force-loaded chunks**, across all dimensions.

In **Journal settings → Advanced → Territory**, the **Enable team territories** switch controls the feature. On a dedicated server, set `territory.enabled` in `config/sc_qeusts-common.toml` on the server. When disabled, the team map button is locked, protection and force-loading pause, and existing claims are kept for re-enabling.

The owner can add trusted players from the team window. Trust grants access to claims while respecting server denials and operator locks. The owner sets visitor permissions for breaking and placing blocks, using blocks and opening containers. Operators can manage or transfer claims, exceed limits and lock individual permissions. In `config/sc_qeusts-common.toml`, the `territory` section controls claiming, team limits and the server-wide force-load limit. Under `territory.visitorAccess`, use `TEAM`, `ALLOW` or `DENY` for each permission. Lower limits apply to new allocations. Disabling force-loading suspends tickets until it is enabled again. Enable `territory.forceLoadOnlineOnly` to suspend a team’s tickets when its last player disconnects and restore them when a member returns. Releasing a claim or dissolving the team removes its tickets. With a compatible JourneyMap installation, `journeyMapTerritory` controls the claim overlay on the world map and minimap. Each connected group of displayed chunks is labeled with the owning team’s name.

## Publish your first chapter

1. As the single-player owner or an operator with permission level 2, open the editor from the journal toolbar. Open pack settings to set the book title and choose an item icon.
2. Create a chapter. Right-click empty map space to add a quest. Give it a title, then add an item task. Use the picker to search by localized name, ID or `@mod`. Choose `#minecraft:logs` to count any combination of logs.
3. Add a second quest. Select it, right-click the first and choose which quest requires the other. You can also edit the list in **Dependencies**. Hide incoming and outgoing lines independently. The requirements still apply when their lines are hidden.
4. Add a reward. Choose all items, player choice or a weighted draw. Reward groups let you reuse a list of items, counts and weights. Applying a group copies its entries into the quest. Reapply it to pick up later edits.
5. In the quest's general settings, set the chapter's starting quest to focus it when the chapter opens. **Save** publishes the draft to players.

Mark a chapter as a **Guide chapter** to list its unlocked entries under **Guides**. Use the quest description for the guide text, separate pages with `---`, and add item tasks to link players to recipes. The same guide pages also appear on the chapter map.

### Visibility and progression

A quest can be visible from the start, hidden until its prerequisites are met, or always hidden. An always-hidden quest can still advance dependent quests. Hide an entire chapter in chapter settings. Set the prerequisite threshold to zero to require every dependency, one for any dependency, or a specific count for an N-of-M gate.

| Task reveal rule | When the player sees the goal |
| --- | --- |
| Always visible | As soon as the quest is visible |
| When unlocked | When the quest prerequisites are met |
| After previous tasks | After earlier mandatory tasks are complete |
| On completion | When the server detects the goal, such as obtaining a diamond |

In **Quest settings → Tasks**, select a task and open **Task text** to set its player-facing label. For example, give a `#minecraft:planks` task the label **Any planks**. The editor supports Minecraft formatting and per-language labels. An empty default label uses the automatic task text where a translation is missing. The selected item or tag still controls progress and recipe lookup.

Before a reveal, players see the hidden-task count. Editors can inspect all goals. Use an earlier reveal rule for manual checks or item submissions so players know what to do. Optional tasks can be skipped. Sequential tasks advance in order. A repeat cooldown starts a new task cycle while preserving previously unlocked dependencies.

Right-click a published quest in the editor to mark it complete or reset quest or chapter progress for your current team or personal progression. Resetting clears claim flags and counters. Previously awarded items and XP stay with players. Inventory and location goals can immediately qualify again.

### Edit the map

| Action | Control |
| --- | --- |
| Move nodes | Drag selected quests, hold Shift to snap, or nudge with arrow keys |
| Select or duplicate | Ctrl+click for multiple nodes, Ctrl+A for the chapter, Ctrl+D to duplicate with connections |
| Copy quest ID | Ctrl+C |
| Undo or redo draft changes | Ctrl+Z, Ctrl+Y or Ctrl+Shift+Z |
| Copy or apply node styling | Ctrl+Shift+C / Ctrl+Shift+V |
| Edit overlapping decoration | Alt+right-click |
| Import or export a chapter | Ctrl+I |

Group chapters to build a collapsible contents list. Set a chapter icon, font scale and a grid, dot or plain background. Adjust the node frame and icon independently. An icon size of zero fits the frame. Choose a square, rounded square, circle, diamond or hexagon and preview its frame.

Right-click the background to add a quest link, text or an image. Links show the original quest's progress. Search loaded PNG resources by path or `@mod`. Position and lock decorations, select their layer, and choose colors with the palette or a hex value. Text uses the Minecraft font and wraps to the chosen width.

Select a language while editing titles and descriptions. The client uses its language when a translation exists and falls back to the base text. Use `&0`–`&f` for colors, `&k` for obfuscated text, `&l` for bold, `&m` for strikethrough, `&n` for underline, `&o` for italics and `&r` to reset. The section sign also works. Write `&&` for a literal ampersand or put `---` on its own line for a page break.

## Import a book

**Editor → Transfer** exports a chapter as clipboard SNBT. Importing it creates new IDs and reconnects internal dependencies. External links need matching quests in the destination book.

For an FTB book, select **Import from FTB Quests** and point the reader to a local copy of `config/ftbquests/quests`. Read the folder, review the report, import into the draft and save. The root group file supplies chapter grouping. A duplicate inside the chapters directory is skipped. You can copy the report or undo the draft before publishing.

The importer reads chapters, positions, dependencies, quest links, icons, translations from `lang`, supported tasks and simple reward tables. Look under **Reward Groups** for imported `reward_tables`. Reimporting skips existing IDs. Enable the appearance and tag update option to refresh matching titles, descriptions, icons, line visibility, inherited frames and tag tasks while retaining positions, IDs and progress. An unspecified quest icon falls back to its first task icon. Manual checkmark tasks use a checkmark when the author has not chosen an icon. Ordinary FTB item tasks match the item ID unless component matching is enabled in the source. Refresh previously imported quests to repair filters created from incidental item components. Modded item IDs resolve when the corresponding mod is installed.

Simple FTB item-tag filters become Minecraft tags. Unsupported tasks become manual checks. The report identifies missing tags, complex reward tables, command rewards and unsupported settings for review. Import transfers book definitions. FTB player history is stored separately.

To move teams, world progress, reward claims and territory, use the [FTB world migration commands](quest-data.md#migrate-ftb-world-data).

## Configure the book

The common settings `giveBookOnFirstJoin` and `giveBookAfterDeath` default to true and false respectively. Players who already have the book keep their existing copy. The client can hide the inventory shortcut independently.

Use the journal gear for quick settings and Cloth Config for the full interface. Choose the warm Gruvebox palette, blue Ocean or Custom. Set custom colors in `#RRGGBB` or `#AARRGGBB` format. Resource-pack PNGs can replace toolbar icons and quest frames. Frame textures live under `assets/sc_qeusts/textures/gui/quest_frames/`. An empty icon override restores the default.

```toml
[appearance]
theme = "CUSTOM"

[appearance.colors]
accent = "#D79921"
panel = "#FF3C3836"
link = "#AA938778"

[appearance.icons]
shortcut = "my_pack:textures/gui/quests/book.png"
save = "my_pack:textures/gui/quests/save.png"
```

[Storage and migration](quest-data.md) · [FTB Quests design reference](ftb-quests-reference.md)
