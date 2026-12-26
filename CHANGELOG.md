# Changelog

## Unreleased

### Fixes
- **Saved player data is safe**: a damaged player or weapon skill file no longer resets the player. The damaged
  file is kept in a `backups` folder next to it and the last good copy is used. Files are written in one step.
- **Menus** of the original skills are recognised by the menu itself and not by its title, so a renamed chest can
  no longer buy perks. Perk limits and requirements are checked on every click, and items cannot be dragged in.
- Mega Dig gives no experience or treasure for blocks placed by players.
- Placed blocks are remembered for worlds that load later or are unloaded for a while.
- Regrowing crops no longer replace a block that was placed there in the meantime.
- Tall crops check every block for being placed by a player, and a cactus gives only cactus experience.
- Shearing sheep counts for quests again.
- Play time is kept when a player rejoins quickly.
- Recalculating levels after a change of the experience curve no longer resets disabled skills.
- Mega Dig, Timber, Vein Miner, Leaf Blower and lighting TNT now respect every protection plugin that listens to
  block breaking, not only WorldGuard.
- Items kept by Better Resurrection survive a restart, and items that do not fit are dropped.
- Vein Miner no longer counts the experience of the first ore twice.
- A `config.yml`, `advancedConfig.yml` or `languages.yml` with a syntax error is kept in `backups` and reported.
- Refunding a skill tree by command needs the same global perk as the button in the menu.
- `/frpg confirmGUI global` no longer refunds Digging, files with other names in `PlayerDatabase` are ignored,
  and admin commands reject `NaN` and can no longer set an amount below zero.

### Moonfall (new dimension)
- **Moonfall**: a night dimension of floating islands, entered only through a portal: a frame of crying
  obsidian (same size rules as a Nether portal) lit with flint and steel or a fire charge. Settings are in
  the new `moonfall.yml`. Needs the bundled `FreeRPG-Moonfall` datapack, which the plugin copies to the main
  world's `datapacks` folder on first start (restart once after that). If the dimension is missing, Moonfall
  stays off and says why.
- Moonfall's 15 biomes each have their own terrain shape, rock layers, surface, custom trees (crystal trees,
  amber resin trees, red nether-wart trees, silver trees with glowing fruit, bone totems), plants, ores,
  lakes, hanging chains and landmarks such as spikes and floating boulders.
- **Daily modifier**: every Moonfall day has one rule twist (Low Gravity, Glass Cannon, Hungry Night, Glowing
  Mobs, Fog Surge, Exploding Loot, Swift Mobs, Double Trouble, Soul Storm, Titan Night, Eclipse, Gold Rush,
  Forge Fever, Scholar's Moon, Moonquake or Starfall), never the same twice in a row. It runs next to the
  Overworld world events, not in their slot.
- **Slowfall Drift** biome gives low gravity inside it. It never stacks with the Low Gravity modifier.
- **Moon Arenas & Landing Shrine**: Moon Arenas generate across open Moonfall biomes (Shattered Moon Plains,
  Ashen Shelf, Starshard Fields, Bonewash Dunes and Frostveil Heights) with a built-in altar and compass
  discovery (right-click a shard in the air inside Moonfall to sense the nearest arena), alongside the landing
  shrine with a protected return portal. Any arena can be replaced by a hand-built structure file via
  `/frpg moonfall structure export moonArena`.
- **The Moonwarden**: a multi-phase boss called at a Moon Arena altar with shards, featuring Lunar Shockwave,
  Shadow Leap, arena-safe Lunar Wither Bolts, Lunar Shade adds, a boss bar, and configurable vanilla + FreeRPG
  rewards (combat skill XP, Global Tokens, rare Enchanted Books) with a per-player cooldown.
- Arenas are only built where the land fits: at least three gates open onto walkable ground, with stairs where needed.
- Each of the five arena biomes has arenas in its own stone and colours, with a paler, better lit fighting floor.
- The land around arenas and ruins is shaped into a slope and trees that hide them are removed (never where a player
  built something). Ruins open towards the most level side. Arena gates above a deep drop get a railing.
- The landing shrine is built on open, walkable land near `landing.x`/`landing.z` instead of always at the same height,
  where it was often inside a mountain (`landing.findLand`). `/frpg moonfall landing find` moves an existing one.
- The return portal on the landing shrine is 3 wide in a frame of 5, so it stands in the middle. Existing shrines are
  changed when the server starts.
- The Moonwarden returns to its altar when it is lured away, answers ranged attacks from the first phase and
  warns longer before a shockwave. It cannot be called on Peaceful. **Empowered Moonwarden**: sneak and pay resin for
  a harder fight with double rewards.
- **Ruins** with a loot chest in the ten biomes without arenas; the loot list is in `moonfall.yml`.
- **Resin compass**: right-click resin to find an arena you have not visited.
- **Goals and leaderboard**: `/frpg moonfall progress` and `/frpg moonfall top`.
- Moonfall texts are in `languages.yml`, in every language.
- Twins and Lunar Shades no longer pick up items (gear of dead players could be deleted) and give no skill experience
  or souls. Slimes take part in the daily modifiers and drop shards.
- A party teleport into Moonfall is refused with a message and costs no cooldown.
- Old landing shrines stay protected and keep a working portal after `landing.x/y/z` is changed.
- Reduced healing, no beds, optional monster spawning around active players, extra elites and
  `/frpg moonfall` commands (including `/frpg moonfall reload`). Moonfall adds no quests of its own: kills
  there count for the normal quests.

### Other improvements & fixes
- **EasyME integration**: shows an optional wireless auto-restock status badge in the Building skill tree
  when EasyME is installed.
- **Gameplay hardening & polish**: comment-preserving config auto-updates, `perkConfig.yml` `enabled` flags
  respected for Building and Aeronautics, updated `/frpg help` and `/frpg info`, PlaceholderAPI empty
  leaderboard null-safety, and synced `custom` locale template in `languages.yml`.

## 2.0.0

FreeRPG Reborn is a fork of [FreeRPG 1.16 by AdvancedWipe](https://github.com/AdvancedWipe/Minecraft_FreeRPG_1.16),
which is itself a fork of the original FreeRPG by Jack Carlton. This is the first release of the Reborn fork.

**This is not the original FreeRPG.** It is a separate fork for Minecraft 26.3 only. For Minecraft 1.15 to 1.21
use the original [FreeRPG](https://modrinth.com/plugin/freerpg). Inside the server the plugin is still named
`FreeRPG`, so do not run both at once.

> **Upgrading from an older FreeRPG version?** Back up your `plugins/FreeRPG` folder first. Old config
> files are not updated automatically, so new settings fall back to built-in defaults.
> `perkConfig.yml` is copied to your plugin folder the first time the plugin starts (an existing file is
> never overwritten). A player's exp-bar and ability toggles may swap once after updating, because older
> versions saved them in each other's slot. They stay correct afterwards.

### Requirements
- Minecraft Java Edition 26.3 (Paper or Spigot)
- Java 25 or newer
- Optional: WorldGuard, PlaceholderAPI

### New features
- **Weapon Skills**: new Mace, Trident, Spear, Bow and Crossbow Mastery skills, each with its own skill
  tree and ability. Open them with `/frpg weapons` or a shortcut command such as `/mace`. Configured in
  `weaponSkills.yml`.
- **Building**: a new skill that levels by placing blocks and protects your own builds.
- **Aeronautics**: a new skill that levels by gliding with an elytra.
- **Daily, weekly and seasonal quests** with a reward wheel (`/quests`).
- **Parties** (`/party`): bonus XP sharing, an XP buff for nearby members, shared party quests, a party
  leaderboard and teleporting.
- **Elite mobs and the Blood Moon**: hostile mobs sometimes spawn as elites with random affixes, and some
  nights turn into a Blood Moon.
- **World events**: eleven server-wide events, one at a time, each with a title, sound and boss bar.
  Blood Moon, Bountiful Harvest, Gold Rush, Eclipse, Fishing Festival, Lumberjack's Day, Forge Fever,
  Scholar's Moon, Adventurer's Wind, Titan Night and Mutator Night (two random rule twists per night).
  Admins can control them with `/frpg event`, and everything is set in `worldevents.yml`.
- **Repair and Salvage Stations**.
- **Feedback effects**: more sounds, particles and messages across skills, quests and events.
- **Skill shortcut commands**: `/mining`, `/farming`, `/mace` and so on open the matching skill tree.
- **Dutch** added as a language, and every language now has a text for everything.

### Minecraft 26.3 support
- Ported to Minecraft 26.3 (new enchantment, potion, attribute and particle names) and Java 25.
- Exp for blocks added since 1.18: ore and storage blocks (including raw, gold and copper blocks), amethyst,
  deepslate, tuff, copper, mud, resin, mangrove, cherry, pale oak and bamboo wood, pitcher and torchflower
  crops, honey, pale moss and more.
- Kill exp for newer mobs such as the Warden, Breeze, Bogged, Creaking, Camel, Nautilus, Sniffer, Armadillo,
  Frog, Allay and Copper Golem, plus Camel taming, riding and breeding exp.
- Copper tools and armor are recognised by the combat and repair skills. The Mace and spears are recognised
  by the repair skill and the Weapon Skills.

### Fixes
- Wrong playtime display.
- Missing exp for deepslate and copper ores.
- Raw metals smelting into themselves.
- Luck and Turtle Master potions without an effect.
- An error when killing glow squids.
- Exp-bar and ability toggles swapping places every time stats were saved.
- A player standing exactly on a level's exp threshold being counted one level too low.
- `/frpg top playTime` and `/frpg setTokens` failing from the console.
- `/frpg skillTreeGUI` ignoring skill names typed with capitals (`Smelting`, `Global`).

### Internal
- The `/frpg` command code was split into one small class per command, with a single skill registry, so
  adding a skill no longer means editing a dozen hard-coded lists.
