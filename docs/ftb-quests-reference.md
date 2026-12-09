# FTB Quests design reference

This comparison uses the Minecraft 1.21.1 branch of FTB Quests as its reference. The SC Quests guide describes the features available in this project. [FTB Quests source](https://github.com/FTBTeam/FTB-Quests/tree/1.21.1/main) · [FTB author guide](https://github.com/FTBTeam/docs/tree/main/mod-docs/mods/suite/Quests)

## Book, chapters and appearance

FTB configures the book title, icon, task and reward defaults, progression, lock indicators, grid scale, death behavior, cooldown items and single-player pause. Chapter groups have an order and icon. Chapters can inherit quest shapes, sizes and panel widths, set a focus node and apply visibility, sequence and repeat rules. Nodes support a subtitle, description, icon scale and shapes including circles, diamonds, gears and hearts.

Chapter images support rotation, tint, opacity, layers, anchors, locking and editor-only visibility. Click actions can open a quest, guide, URL or recipe, run a command or emit an event. The theme defines widget textures, hover states, lock icons and animated dependency lines. Descriptions can contain pages, links and formatted text, with locale fallback and missing-translation indicators.

[BaseQuestFile.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/quest/BaseQuestFile.java) · [QuestObjectBase.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/quest/QuestObjectBase.java) · [ChapterGroup.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/quest/ChapterGroup.java) · [Chapter.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/quest/Chapter.java) · [Quest.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/quest/Quest.java) · [en_us.json](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/resources/assets/ftbquests/lang/en_us.json) · [ChapterImage.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/quest/ChapterImage.java) · [ImageClickAction.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/quest/ImageClickAction.java) · [ftb_quests_theme.txt](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/resources/assets/ftbquests/ftb_quests_theme.txt) · [ViewQuestPanel.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/client/gui/quests/ViewQuestPanel.java) · [LocaleConfig.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/client/config/LocaleConfig.java)

## Map and editor

FTB provides pan, zoom, a grid, navigation history and quest detail panels with prerequisites and dependents. Authors can create quests from the map, move multiple objects, snap, resize, rotate images, copy IDs and paste quests with or without dependencies. A quest link places the same quest in another chapter and shares its progress.

[QuestScreen.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/client/gui/quests/QuestScreen.java) · [ViewQuestPanel.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/client/gui/quests/ViewQuestPanel.java) · [QuestPanel.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/client/gui/quests/QuestPanel.java) · [QuestLink.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/quest/QuestLink.java)

## Progression and teams

The FTB reference covers prerequisite thresholds and ordering, visibility, optional tasks, repeat cycles and team progress. Pinning a quest surfaces its objectives on the HUD. Rewards can be tracked per player or per team, with automatic or manual claiming.

[DependencyRequirement.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/quest/DependencyRequirement.java) · [ProgressionMode.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/quest/ProgressionMode.java) · [Quest.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/quest/Quest.java) · [TeamData.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/quest/TeamData.java) · [FTBQuestsClientConfig.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/client/FTBQuestsClientConfig.java)

## Built-in FTB task types

The 1.21.1 registry includes item, checkmark, kill, advancement, XP, stat, dimension, biome, structure, location, observation, interaction, fluid, stage and custom tasks. Item tasks can check possession or submission and can count crafting. Kill goals can additionally match entity tags, names and NBT. Advancement tasks may require a criterion. Observation goals track time looking at a target. Stage and custom checks depend on their respective integrations. SC Quests records crafting as its own task type.

[TaskTypes.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/quest/task/TaskTypes.java) · [ItemTask.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/quest/task/ItemTask.java) · [index.md](https://github.com/FTBTeam/docs/blob/main/mod-docs/mods/suite/Quests/Developer/Quests/index.md)

## Built-in FTB reward types

FTB registers item, XP points, XP levels, choice, whole table, random, loot, advancement, notification, command, stage, currency and custom rewards. Tables configure weights, draw counts and empty outcomes and can supply loot crates. Individual rewards support automatic claiming, notification settings and bulk-claim exclusions. Currency is disabled by default in the reference registry.

[RewardTypes.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/quest/reward/RewardTypes.java) · [Reward.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/quest/reward/Reward.java) · [RewardTable.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/quest/loot/RewardTable.java)

## Blocks, commands and integrations

FTB includes task screens, progress detectors, quest and stage barriers, loot crates and configuration tools. Commands manage editing, book locking, completion, resets, reloads and team progress. Authors can generate chapters from inventories or item catalogs and transfer reward tables using a chest. FTB stores chapters, settings, groups and tables as SNBT. XMod Compat connects supported viewers, filters, stages and scripts.

[ModBlocks.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/registry/ModBlocks.java) · [ModItems.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/registry/ModItems.java) · [FTBQuestsCommands.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/command/FTBQuestsCommands.java) · [BaseQuestFile.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/quest/BaseQuestFile.java) · [QuestScreen.java](https://github.com/FTBTeam/FTB-Quests/blob/1.21.1/main/common/src/main/java/dev/ftb/mods/ftbquests/client/gui/quests/QuestScreen.java) · [FTB-XMod-Compat](https://github.com/FTBTeam/FTB-XMod-Compat)

## Available in SC Quests

SC Quests includes collapsible chapter groups, map decorations, quest links, hidden tasks, threshold dependencies, repeat cooldowns, HUD tracking, choice and weighted rewards, undo and redo, and SNBT chapter transfer. Start with a chapter and its prerequisites, test the reveal rules as a player, then add decoration and rewards. [Player and editor guide](README.md)
