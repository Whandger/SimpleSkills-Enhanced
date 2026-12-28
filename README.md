# SimpleSkills Enhanced

**SimpleSkills Enhanced** is a community-developed fork of the original [SimpleSkills](https://modrinth.com/mod/simpleskills) Fabric mod, introducing additional RPG mechanics, profession bonuses, combat improvements, fishing mechanics, interface enhancements, and the endgame **Abyss** world-generation expansion.

> [!WARNING]
> **The Abyss — experimental compatibility**
>
> Compatibility adjustments have been added for **Tectonic** and **Terralith**, but this support is still experimental. Bugs, terrain-generation issues, or conflicts with other mods and datapacks may still occur.
>
> The Abyss requires the Overworld minimum height to reach **`-256`**. When Tectonic is installed, the mod attempts to update `config/tectonic.json` before Tectonic initializes by setting `global_terrain.min_y` to `-256`. If the Abyss does not generate or render at the expected height, check that this value was applied manually:
>
> ```json
> {
>   "global_terrain": {
>     "min_y": -256
>   }
> }
> ```
>
> Terralith compatibility should also be considered experimental and tested with the exact versions used by the modpack.


> [!IMPORTANT]
> **Original Mod Credits**
>
> SimpleSkills Enhanced is a **fork** of the official SimpleSkills mod. The entire foundation of the mod, including its skill system, leaderboards, Ironman mode, configuration, and original concept, belongs to its creator, **obyekt** (Discord: `obyekt`).
>
> All credit for the original work goes to its creator. This fork builds upon his work by introducing additional improvements.
>
> If you enjoy this project, please support the original author and check out the official mod:
>
> - [Modrinth — SimpleSkills](https://modrinth.com/mod/simpleskills)
> - [GitHub — obujekuto/simpleskills](https://github.com/obujekuto/simpleskills)
> - [Buy Me a Coffee — obujekuto](https://www.buymeacoffee.com/obujekuto)

## 🌌 The Abyss — Endgame Expansion (1.2.4)

The Abyss is a new endgame region generated **192 blocks below the original Overworld underground**. It remains part of the Overworld rather than adding a separate dimension.

### World Depth & Generation

The Overworld minimum height is extended to `Y = -256`. The new vertical layout is:

| Y Range | Region |
|:--|:--|
| `319` to `-64` | Standard Overworld and Deepslate |
| `-64` to `-80` | Geological transition between Deepslate and Abyssal Stone |
| `-80` to `-255` | The Abyss |
| `-256` | New bedrock floor |

The region features large irregular caverns, long vertical cave systems, monumental solid-stone formations, and fossilized trees. Natural lava aquifers are suppressed inside the Abyssal height range.

### Abyssal Resources

The current Abyss world-generation registration adds four ore types:

- **Diamond Ore**
- **Emerald Ore**
- **Rune Ore**
- **Transcendent Ore**

Transcendent Ore is a rare resource that drops one Transcendency Essence when mined. It cannot be multiplied by Fortune or skill-based loot duplication and is excluded from Vein Mining.

The region also introduces Abyssal Stone variants, frosted deposits, cracked stone, localized corruption, and monumental Abyssal pillars.

### Crimson Crystal Caverns

A crystal-focused underground region contains enormous crimson formations, hanging and wall-growing crystals, smaller crystal clusters, and branching crimson corruption. Its centerpiece is a colossal hollow crystal formation with an interior arena for the Crimson Colossus.

Crimson Crystal materials add endgame weapons, tools, and armor. The armor is designed to exceed Netherite and requires five additional Defense levels compared with the Netherite requirement. Crimson weapons can apply **Crimson Blight**, which slows affected targets, deals periodic damage, and displays crystal growths adapted to the entity's size.

The **Crimson Rune**, guaranteed by the Crimson Colossus, can be held in either hand to cast the currently selected Prayer ability and adds **+20 percentage points** to Prayer spell damage scaling.

### Abyssal Castle, Ruined Kingdom & Bridges

The Abyssal Castle is a multi-level fortress embedded in a massive geological foundation near the bedrock floor. Its architecture includes subterranean sewers, dungeons, a royal crypt, a throne hall, a cathedral, residential wings, towers, courtyards, and defensive structures.

A procedurally ruined kingdom surrounds the fortress, with ring avenues, radial roads, plazas, residential ruins, workshops, watchposts, and shrines. It contains **119+ clustered structures across seven architectural styles**. Abyssal bridges connect distant cavern areas and can generate with damaged spans, collapsed supports, and terrain-aware foundations.

### Boss Encounters

- **Abyssal Fallen King:** Awakens from his throne when a player approaches. His fight progresses through three health-based phases, adding stronger ranged spells and an Abyssal Dash. After 20 seconds without nearby players, he returns to his throne and resets. He always drops his sword and crown; each reward independently rolls a **30% Transcendent chance**, otherwise Mythic.
- **Abyssal Samurai:** Begins petrified and progressively reveals golden armor as its health decreases. Uses the katana combat animations and its Lankai technique. It always drops the Katana of the Last Oath and one randomly selected armor piece (chestplate, leggings, or boots); each reward independently has a **30% Transcendent chance**, otherwise Mythic.
- **Crimson Colossus:** A massive quadrupedal boss with a segmented health bar and five attacks: Crystal Laser, Seismic Slam, Crystal Barrage, Colossus Leap, and a close-range Swipe. Its attacks use dedicated animations, crimson VFX, and temporary lighting. It guarantees one Crimson Rune.

### Katana Combat & Animation Overhaul

The Katana of the Last Oath uses a shared animation rig for first- and third-person rendering, with 11 animation clips covering sheathed idle, drawing, combat stance, three chained attacks, walking, relaxed guard, sheathing, and the special technique.

The normal combo chains three attacks with input buffering. The **Corte do Último Juramento** is performed while the katana remains sheathed: it dashes toward and behind a valid target, briefly immobilizes it, and delivers six rapid cuts. The katana also requires an empty off-hand while equipped in the main hand.

### Functional Blocks & Exploration

- **Abyssal Chest:** 54 slots as a single chest and 108 slots as a double chest, shown in a dedicated expanded interface.
- **Abyssal Furnace:** Processes standard smelting recipes at **3× vanilla speed**.
- **Ore Grinder integration:** Abyssal Charred Timber can be processed into an Abyssal Wood Stick; solid and budding Crimson Crystal Blocks can yield a Crimson Crystal Shard.
- **Abyss Lore Chronicle:** An illustrated in-game book with unlockable entries and server-synchronized discovery progress.
- **Atmosphere:** Dedicated Abyss ambience, music transitions, and custom sounds for entities and combat abilities.

### The Abyss — Screenshots

The following gallery uses the new images added under `docs/images/`:

| The Abyss | Structures & exploration |
|:--|:--|
| <img src="docs/images/abysal-castle-farwaya.png" alt="A distant view of the Abyssal Castle" width="420"> | <img src="docs/images/abyssal-castle.png" alt="Abyssal Castle" width="420"> |
| <img src="docs/images/abyssal-castle-in.png" alt="Interior of the Abyssal Castle" width="420"> | <img src="docs/images/abyssal-bridge.png" alt="Abyssal Bridge" width="420"> |
| <img src="docs/images/abyssal-cristal.png" alt="Crimson crystal formations in the Abyss" width="420"> | <img src="docs/images/crimson-colossus.png" alt="Crimson Colossus boss" width="420"> |
| <img src="docs/images/abyssal-king.png" alt="Abyssal Fallen King" width="420"> | <img src="docs/images/abyssal-samurai.png" alt="Abyssal Samurai" width="420"> |
| <img src="docs/images/book-page-1.png" alt="A page from the Abyss Lore Chronicle" width="420"> | <img src="docs/images/new-itens-abbys.png" alt="New Abyssal items and equipment" width="420"> |

---

## 🏆 Rune Legacy Advancements

The mod adds its own **Rune Legacy** tab to Minecraft's Advancements screen, next to the vanilla tabs. It holds **59 advancements plus the root**, each with its own icon, translated into every language the mod ships.

| Branch | Advancements |
|:--|:--|
| Skills | Apprentice (level 10), Specialist (level 50), Jack of All Trades (5 skills at level 50), Master of the Craft (level 99), Reborn (first Prestige) |
| Runes, Enchanting & Imbuement | The Stone That Whispers, Runic Infusion, Perfect Stabilization, Shine with Style, The Engraver's Bench, Runeblade, Awakened Power, Flawless Etching, Elemental Resonance, Mythic Inscription, Fivefold Blade, Shattered Light (hidden) |
| Forge & Equipment | Forged by Fortune (Epic+), Legendary, Beyond Myth (Transcendent), Royal Shield, Netherite Majesty, Celestial Altar, Nothing Is Lost |
| Fishing | Hooked!, Sea Predator, Gentle Giant, Ichthyologist (all 15 species) |
| Combat | Perfect Parry, Return to Sender |
| Magic & Summoning | First Prayer, Crimson Power, Twin Aspects, Shadow Extracted, Sovereign Shadow, Boss Spoils |
| Excavating & Cooking | The Sand Has Secrets, Mythic Treasure, Perfect Flip, Chef's Satchel, It Burned! (hidden) |
| The Abyss | Below the Deepslate, Eyes in the Dark, Beneath the Stone, Abyssal Forge, Crimson Caverns, Beyond Netherite, Not All That Glitters, Castle Gates, The Fallen King, The Last Oath, Oath of Steel, Samurai's Resolve, Crystal Giant, Lord of the Abyss |
| Aetherial Sanctuary | Above the Clouds, Angelic Rune, Light Defeated, Angel Wings |

Advancements tied to the mod's own systems (skill levels, Rune Infusion, Runic Imbuement, crafting rarity, the fishing minigame, parries, spells, grimoire runes, shadows, boss loot bags, Sand Investigation, the Frying Pan and the Celestial Seraphim) are granted by the server at the moment the event is confirmed. Skill-level, Prestige, weapon-rarity, shadow, dual-rune Grimoire, engraved sword and Seraphim milestones reached before this update are granted automatically on the next login.

## 📖 Rune Legacy Compendium (In-Game Mod Guide)

Press **`K`** and click the **Book** button right below the **Settings** gear in the right-hand navigation column to open the **Rune Legacy Compendium** — an illustrated open leather tome that teaches the mod's craftable items from simplest early-game gear to Celestial endgame.

- **Two-Page Spreads:** Every spread shows the crafting recipe (3×3 Crafting Table grid, Smithing Table transform, or Ore Grinder diagram) plus a materials list on the **left page**, and what the crafted item does along with progression tips on the **right page**.
- **20 Spreads across 6 Chapters:**
  1. **I · Cooking & Camp** — Spatula, Frying Pan, Food Pouch
  2. **II · Forge & Shields** — Ore Grinder, Glowstone Shield, Diamond Glowstone Shield, Netherite Glowstone Shield
  3. **III · Magic & Runes** — Shadow Staff, Grimoire of the Abyssal Chronicles, Rune Table
  4. **IV · The Abyss** — Abyssal Chest, Abyssal Furnace, Abyssal Wood Stick, Abyssal Bow
  5. **V · Crimson Crystal** — Crimson Crystal Tools & Weapons (5 interactive piece tabs), Crimson Crystal Armor (4 interactive piece tabs)
  6. **VI · Celestial Endgame** — Celestial Catalyst, Celestial Altar, Seraphic Blade, Seraphic Angel Wings
- **Navigation:** Turn pages using the curled bottom corners, arrow keys / `A` / `D` / `Page Up` / `Page Down`, mouse wheel, or jump directly to any chapter with the Roman numeral tabs along the top. Fully localized in all **6 languages**.

## 🏆 Progression Philosophy

The perks in SimpleSkills exist to reward players for the time they invest in their professions.

Reaching level 99 requires significant dedication, so achieving the maximum level should feel worthwhile. Players who reach this milestone earn the full benefits of their profession, with bonuses intentionally tuned to become powerful at higher levels.

## ✨ What SimpleSkills Enhanced Adds

### ⛏️ Mining, 🪓 Woodcutting & 🥄 Excavating

#### Gathering Speed

- **+1% block-breaking speed per level**, reaching **+99% at level 99**.
- Bonuses respect the appropriate tool for each profession:
  - **Mining:** Pickaxe.
  - **Woodcutting:** Axe.
  - **Excavating:** Shovel.
- Bonuses multiply vanilla block-breaking speed instead of replacing the original calculation.
- **Tool Durability Protection:** +1 percentage point per level, up to **99% at level 99**.

#### Loot Duplication (Mining & Woodcutting)

- +5 percentage points of duplication chance every 10 levels.
- Maximum duplication chance: **45% at level 90**.

### ⛏️ Mining

#### Vein Mining

- Unlocked at level 15.
- Hold **Shift** to mine connected blocks of the same ore type.
- Every 15 levels adds 2 extra blocks.
- Reaches **12 additional blocks at level 90**.

![Vein Mining](docs/images/vein-miner.gif)

### 🪓 Woodcutting

#### Tree Feller

- Unlocked at level 5.
- Hold **Shift** and break a tree trunk with an axe to make the connected tree fall, including its branches and leaves.
- Fallen logs and leaves have animations.
- Leaves generate their normal drops when they land.

![Tree Feller](docs/images/tree-feller.gif)

### 🥄 Excavating

#### Sand Investigation

- Hold right-click with a shovel on Sand to investigate it and search for buried treasures.
- **Investigation Speed:** Decreases with skill level, from **3 seconds at level 1** to **1 second at level 99**.
- Investigation progress, completion, cancellation, loot generation, and XP rewards are controlled server-side.
- Investigations are canceled if the player:
  - Changes the target block.
  - Changes the shovel being held.
  - Changes the selected hotbar slot.
  - Changes dimension.
  - Moves too far away.
  - Stops holding the interaction.
- Only one player can investigate the same Sand block at a time.
- Canceled investigations do not grant XP or loot, consume no durability, and leave the original Sand block untouched.

![Sand Investigation](docs/images/excavation.gif)

#### Excavating Block XP

Updated Excavating block rewards to make gathering progression more rewarding:

| Block | Excavating XP |
|:--|--:|
| Dirt | 100 |
| Sand / Red Sand | 150 |
| Gravel | 150 |
| Clay | 250 |
| Soul Sand | 400 |

#### Ranks & Progression

- **10 unique ranks**, each with its own name and color.
- Progression unlocks access to increasingly valuable rewards.
- Rank-up notifications announce newly reached ranks.

| Rank | Level Range |
|:--|:--:|
| Novice Digger | 1–10 |
| Sand Seeker | 11–20 |
| Treasure Scout | 21–30 |
| Relic Hunter | 31–40 |
| Gold Prospector | 41–50 |
| Expert Excavator | 51–60 |
| Treasure Tracker | 61–70 |
| Master Prospector | 71–80 |
| Legendary Digger | 81–90 |
| Legendary Treasure Hunter | 91–99 |

#### Loot System

- **28 possible rewards** distributed across 7 rarity tiers:
  - Common
  - Uncommon
  - Rare
  - Very Rare
  - Epic
  - Legendary
  - Mythic
- Reward chances and rarity budgets scale with skill level.
- Rewards within each rarity share its budget according to their relative weights.
- The chance of finding Nothing is calculated dynamically based on available rarity budgets.
- The complete loot distribution, including Nothing, always totals **100%**.
- Each completed investigation performs a single loot roll.
- Enchanted Books are generated using valid loot enchantments, excluding curses.
- Pottery Sherds are selected from the vanilla pottery sherd tag.

#### XP Rewards

Every completed investigation grants **100 base XP**, even when Nothing is found. Additional XP depends on the rarity of the discovered reward.

| Discovery | Total XP |
|:--|--:|
| Nothing | 100 |
| Common | 200 |
| Uncommon | 275 |
| Rare | 350 |
| Very Rare | 550 |
| Epic | 850 |
| Legendary | 1,300 |
| Mythic | 2,100 |

Iron and Gold Nuggets also receive a proportional XP reward, based on one ninth of the corresponding Rare-tier bonus, keeping nugget rewards consistent with the 9:1 nugget-to-ingot crafting ratio.

#### Special Discoveries

- Very Rare and higher-tier discoveries trigger chat notifications.
- Legendary and Mythic discoveries also trigger special sound and particle effects.

#### Investigated Sand

- Completed investigations transform Sand into a special block: `simpleskills:investigated_sand`.
- Uses the vanilla Sand texture and matching block properties.
- Retains vanilla-like gravity, breaking behavior, drops, and placement.
- Investigated Sand cannot be investigated again.
- Integrated into relevant sand, glass, and shovel tags.
- Includes **18 additional recipes** for sandstone, TNT, and concrete powder.

#### Shared Gathering Bonuses

- Excavating uses the shared **Gathering Speed** and **Tool Durability Protection** bonuses.
- The appropriate tool for Excavating is the Shovel.

### 🎣 Fishing

#### Real-Time Fishing Minigame

- Replaces the vanilla random fishing-bite process with a minigame driven by real fish entities in the world.
- Supports **15 catchable fish species**, including the four original vanilla species and eleven additional species.
- The actual fish species determines the main fish item delivered after a successful catch.
- Fishing sessions progress through five stages:

  **Settling → Waiting → Approaching → Biting → Fighting**

- Fish swim toward the bait before biting.
- The player must right-click during the bite window to start the fight.
- During the fight, fish pull left, pull right, or pause.
- Players counter their movement by turning the camera in the opposite direction and reel using the use key.
- The HUD displays:
  - Line tension.
  - Fish fatigue.
  - Reeling progress.
  - Fish movement.
- Excessive line tension breaks the fishing line.
- Failed catches allow the fish to escape without rewards.
- Fish can react to nearby players through configurable hearing and vision behavior.
- Fish movement is controlled during an active fishing session and returns to normal AI when the session ends.

![Fishing Minigame](docs/images/fish-minigame.gif)

#### Individual Fish Attributes — Weight & Length

Every caught fish has its own individual physical characteristics.

- Each fish receives individual **weight and length attributes**.
- These attributes make catches more varied: two fish of the same species can have different sizes and weights.
- Fish attributes are associated with the individual fish rather than being fixed values for the entire species.
- Individual attributes are supported by all catchable fish species.
- Tropical Fish variants are also supported.

#### Size-Based Fishing Difficulty

A fish's physical characteristics directly influence how difficult it is to catch.

- Larger and heavier fish are generally stronger and more difficult to land.
- Fish weight and size influence the strength of the fish during the fighting stage.
- Stronger fish create a greater challenge when countering their movements and managing line tension.
- Smaller and lighter fish are generally easier to catch.
- The fishing fight therefore depends not only on the species, but also on the individual characteristics of the fish.

#### Size-Based Fishing XP

Fishing XP is calculated using the individual characteristics of the caught fish.

- The fish's weight and length influence the XP awarded after a successful catch.
- Larger and heavier catches can reward more Fishing XP.
- Smaller catches generally provide less XP.
- XP scaling uses a square-root-based size calculation.
- Size-based XP scaling is clamped between **0.6× and 2.0×**.
- The maximum reward is capped at **3× the base XP**, including the species XP multiplier.
- The final XP reward is calculated server-side and integrated into the normal Fishing skill progression.
- The actual XP awarded is displayed on the fishing catch results screen.

#### Fishing Catch Results Screen

After successfully catching a fish, a results screen displays information about the catch.

The screen includes:

- **The caught fish:** Displays the actual fish visually.
- **Weight:** Shows the individual weight of the fish.
- **Length:** Shows the individual length of the fish.
- **Fishing XP:** Displays the XP awarded for that catch.

The results screen makes each successful fishing session more rewarding by showing the characteristics of the fish and the experience gained.

![Fishing Catch Results](docs/images/fish-catch-hub.gif)

#### Supported Fish Species

Each species has its own fight characteristics, XP multiplier, habitat preferences, and default minimum Fishing level.

| Species | Pull Strength | Fatigue Factor | XP Multiplier | Default Minimum Level |
|:--|--:|--:|--:|--:|
| Cod | 1.00× | 1.00× | 1.00× | 1 |
| Salmon | 1.20× | 0.85× | 1.15× | 1 |
| Tropical Fish | 0.85× | 1.15× | 1.30× | 1 |
| Pufferfish | 1.10× | 0.90× | 1.50× | 25 |
| Trout | 1.05× | 1.00× | 1.05× | 1 |
| Largemouth Bass | 1.20× | 0.90× | 1.15× | 1 |
| Catfish | 1.35× | 0.75× | 1.35× | 5 |
| Northern Pike | 1.55× | 0.82× | 1.45× | 5 |
| Carp | 1.15× | 0.88× | 1.10× | 1 |
| Tuna | 1.65× | 0.72× | 1.80× | 15 |
| Swordfish | 1.95× | 0.68× | 2.10× | 15 |
| Mahi-mahi | 1.35× | 0.84× | 1.55× | 10 |
| Reef Shark | 2.00× | 0.62× | 2.30× | 20 |
| Great White Shark | 2.65× | 0.55× | 2.80× | 25 |
| Whale Shark | 2.80× | 0.50× | 3.00× | 25 |

![New Fish Species](https://media.forgecdn.net/attachments/2225/242/preview_all_species-png.png)

#### Marine Wildlife

The aquatic ecosystem also includes marine mammals that inhabit the oceans:

- **Humpback Whale:** A large marine mammal entity with its own model and texture.
- **Orca:** A marine mammal entity with its own model and texture.
- These animals are ambient wildlife and are **not catchable fish species**.

#### Fishing Ecosystem

- Validates fishing locations using connected water volume and water depth.
- Fish species have habitat preferences based on biome, water temperature, and habitat conditions.
- Natural spawning adds supported species to suitable biome spawn tables according to their habitat profiles and configured spawn weights.
- Species with depth requirements only spawn where the available water column is deep enough.
- Searches for eligible fish already present in the environment before replenishing the local population.
- Can discreetly spawn supported fish when the local population is below the configured target.
- Spawn positions are selected away from the bait and player, with preference for deeper water and locations outside the player's field of view.
- Small puddles, shallow water, and locations without sufficient connected water are rejected.
- The configured minimum fish count is a replenishment target, not a strict requirement.
- Fishing can proceed when at least one eligible fish is available.
- A configurable maximum population prevents unlimited spawning.

#### Fishing Progression

Fishing levels improve several aspects of the minigame:

- **Fish Attraction Speed:** Up to +150% at level 99, allowing fish to approach the bait up to 2.5× faster.
- **Fish Fatigue:** Up to +100% at level 99, making fish tire up to twice as fast.
- **Line Tension Control:** Reduces tension growth by up to 40% at level 99.
- **Line Recovery:** Increases recovery speed by up to 100% at level 99.

These bonuses can be individually configured.

The original fishing speed bonus can also be disabled independently through `fishing_speed_bonus_enabled`.

#### Fishing Rewards

- Successfully caught fish are delivered as their corresponding fish items.
- The additional fish species have their own raw and cooked food items.
- Each successful catch performs a single bonus-loot roll.
- Bonus loot can include junk and treasure.
- Fish-category rewards are excluded because the main fish is already delivered separately.
- The custom rank-based fishing loot table is used when available and enabled.
- Vanilla fishing loot can be used as a fallback when the custom loot table is unavailable or disabled.
- Successful catches grant Fishing XP based on configured catch XP, the caught species' XP multiplier, and the individual fish's size and weight.
- Successful catches consume 1 fishing rod durability point.
- Escaped fish grant no catch rewards or XP.
- When the fishing line breaks, the configured durability penalty is applied (default: 3).

#### Fishing Diagnostics & Configuration

Use the following command to toggle detailed fishing diagnostics for your player:

```text
/simpleskills fishing debug
```

Diagnostic messages help investigate:

- Fishing spot validation.
- Fish selection and rejection.
- Fish approach.
- Bite timing.
- Fight behavior.

Fishing configuration includes:

- Detection range, attraction speed, flee range, hearing, and vision.
- Fish fatigue, line tension, line recovery, and bite window.
- Fishing rod durability penalties.
- Minimum water volume and depth, fish population targets, and maximum population.
- Natural spawning settings and species-specific minimum Fishing levels.

### ⚔️ Slaying

- **Sword Damage:** +0.3% per level, up to **+29.7% at level 99**.
- **Critical Hit Chance:** +0.5 percentage points per level, up to **49.5% at level 99**.
- **Custom Critical Hits:** Deal **1.5× damage**.
- **Vanilla Critical Compatibility:** Vanilla critical hits triggered while falling or jumping remain fully functional. A vanilla critical and a SimpleSkills critical can trigger simultaneously on the same hit.
- **Life Steal I (Level 50):** 30% chance to recover half a heart.
- **Life Steal II (Level 99):** 60% chance to recover half a heart.
- Bonuses apply to **swords** when performing charged attacks.

### 🏹 Ranged

- **Projectile Damage:** +0.5% per level, up to **+49.5% at level 99**.
- **Double Shot (Levels 1–50):** +2 percentage points of duplication chance per level, reaching 100% at level 50.
- **Triple Shot (Levels 51–99):** Once Double Shot is guaranteed, a second extra projectile can be created. Its chance progressively increases from 0% at level 50 to 100% at level 99.
- **Maximum Projectiles:** Up to 3 projectiles per shot at level 99 (the original projectile plus 2 duplicates).
- **Eligible Weapons:** Bows and Crossbows.
- **Arrow Duplication:** Works with both Bows and Crossbows.
- **Firework Rocket Duplication:** Works exclusively with Crossbows.
- **Multishot Compatibility:** Each projectile has its own independent chance to trigger duplication.
- **Free Duplication:** Extra projectiles consume no additional ammunition and grant no additional skill XP.
- **Projectile Trajectory:** Duplicated projectiles follow the original shot direction and spawn at randomized positions around the original projectile.

![Triple Shot](docs/images/triple-shoot.gif)

### 🛡️ Defense

- **Damage Reduction:** +0.3 percentage points per level, up to **29.7% at level 99**.
- **Armor Durability Protection:** +1 percentage point per level, up to **99% at level 99**.
- **Knockback Resistance:** +0.5 percentage points per level, up to **49.5% at level 99**.
- **Shield Parry (level 10):** A fully blocked physical hit within 4 server ticks of raising a shield stuns its attacker for 2 seconds (1 second for the Ender Dragon and Wither), grants 2× shield-block XP, and triggers a message, a sharp parry sound, and a ring of sparks and enchantment particles around the shield, with an additional impact burst.
- **Projectile Reflection (level 30):** While blocking, reflect eligible arrows, spectral arrows, tridents, and vanilla ghast, blaze, wither, and dragon fireballs toward their original owner when available. Reflected projectiles become owned by the defender and cannot immediately hit the reflector again.
- **Parry window progression:** Starts at **4 ticks at Defense 10**, gains **2 ticks every 10 Defense levels**, and receives its final increase at level 99, reaching **22 ticks**. The window is 20 ticks at level 90 and 22 ticks at level 99.
- **Enhanced Parry (level 50):** Increases parry XP to 2.5× and improves the particle burst.
- **Counter Mastery (level 75):** A successful parry grants +20% damage for 5 seconds. It applies to melee attacks and player-owned arrows; another parry refreshes the duration.
- **Impenetrable Aegis (level 99):** Parry effects gain a larger particle ring and an exclusive sound. This final tier adds no passive damage bonus.
- Parry tier notifications appear at each tier in the table below. Projectile Reflection unlocks at level 30, and Counter Mastery unlocks at level 75. The TAB skill summary shows the current parry tier, its next tier, and Projectile Reflection separately.

![Defense parry stuns a slime](docs/images/parry-stun.gif)

![Defense parry reflects an arrow](docs/images/parry-arrow.gif)

| Defense Level | Parry Tier | Window |
|--:|:--|--:|
| 10 | Basic Parry | 4 ticks |
| 20 | Quick Reflex | 6 ticks |
| 30 | Firm Guard | 8 ticks |
| 40 | Synchronized Defense | 10 ticks |
| 50 | Enhanced Parry | 12 ticks |
| 60 | Absolute Block | 14 ticks |
| 70 | Relentless Counterattack | 16 ticks |
| 80 | Perfect Defense | 18 ticks |
| 90 | Protective Instinct | 20 ticks |
| 99 | Impenetrable Aegis | 22 ticks |

### 🏃 Agility

Agility grants a **+0.3% movement-speed bonus per level**, reaching **+29.7% at level 99**, and unlocks two server-validated movement abilities:

- **Dash (level 15):** Press the configurable Dash key (default `V`) to burst in the current movement direction. Dash strength starts at its baseline (**1.00×**) when unlocked and scales to **2.86× at level 99**. Its cooldown gets shorter as Agility increases, and it grants brief damage immunity.
- **Double Jump (level 10):** Press Space once while airborne to jump again. Its strength starts at **1.00×** when unlocked and rises to **2.00× at level 40**, remaining at maximum afterward. It adds upward and forward momentum, costs hunger, and clears accumulated fall distance.

The TAB skill summary shows each unlocked ability's current strength multiplier relative to its strength at unlock. Agility has ten ranks:

| Rank | Level Range |
|:--|:--:|
| Wanderer | 1–9 |
| Lightfoot | 10–19 |
| Jumper | 20–29 |
| Acrobat | 30–39 |
| Wind Runner | 40–49 |
| Wraith | 50–59 |
| Zephyr | 60–69 |
| Gale | 70–79 |
| Lightning | 80–89 |
| Untouchable Legend | 90–99 |

Rank names are progression titles; they do not grant separate wall-running, air-dash, slow-immunity, or fall-immunity mechanics.

Unlock levels, Dash cooldown and impulse, Dash immunity duration, exhaustion costs, and Double Jump strength are configurable in the `agility` section of `config/simpleskills/config.json`.

| `agility` setting | Default | Purpose |
|:--|--:|:--|
| `dash_unlocked_at` | 15 | Agility level required for Dash. |
| `dash_cooldown_ticks_base` | 100 | Base Dash cooldown in server ticks. |
| `dash_cooldown_reduction_per_level` | 0.5 | Ticks removed from the cooldown per Agility level. |
| `dash_impulse` | 1.2 | Base horizontal Dash impulse before level scaling. |
| `dash_vertical_impulse` | 0.35 | Minimum upward velocity during Dash. |
| `dash_iframe_ticks` | 4 | Damage immunity duration after Dash. |
| `dash_exhaustion` | 1.0 | Hunger exhaustion caused by Dash. |
| `double_jump_unlocked_at` | 10 | Agility level required for Double Jump. |
| `double_jump_vertical_velocity` | 0.9 | Maximum upward velocity applied by Double Jump; it scales with Agility up to level 40. |
| `double_jump_exhaustion` | 1.0 | Hunger exhaustion caused by Double Jump. |

### 🙏 Prayer — Divine Arts

Prayer has been reworked into three magic disciplines: **Divine**, **Unholy**, and **Elementalist**. The trees contain **35 spells** unlocked from levels 1 to 99. Each player follows one discipline at a time, and switching disciplines clears the eight-slot loadout.

#### Controls

These keys can be changed in Minecraft's Controls menu.

- **B — Magic Skillbook:** Choose a discipline, browse unlocked spells, and equip them into the active slot.
- **C — Magic Wheel:** Shows the eight loadout slots.
  - Left-click a slot to open the spell picker for that slot.
  - Right-click a slot to make it the active slot.
  - In the picker, click a spell to equip it into the slot.
- **R — Cast:** Casts the spell in the active slot.

#### Casting Rules

- Casting requires empty main-hand and off-hand slots.
- Targeted spells use the first living entity or block in your line of sight, up to 24 blocks away. Some spells affect you or nearby allies instead.
- Offensive spells do not affect other players.
- Every valid cast grants Prayer XP. The reward starts at 360 XP and grows with the spell's required level and your Prayer level.
- Each spell has its own cooldown. Cooldowns shorten as Prayer level increases, by up to about 35% at level 99, with a minimum of 20 ticks.
- Spell damage and healing scale slightly with Prayer level, reaching about +59% at level 99.

#### Timing & Feedback

- Each spell has a fixed impact moment. Damage, debuffs, and effects are applied on the same tick the visual effect and sound reach the target.
- Impacts shake the camera and flash the screen when they happen close to the player.
- The active spell's cooldown appears in a small HUD tile next to the Dash indicator.
- Every spell has its own sound cue and a procedurally generated 3D effect, so no particle spritesheets are used.

#### Changes in This Version

- The original candle-sacrifice buff mechanic has been removed.
- The Magic Wheel was rebuilt with separate left-click and right-click actions, a spell picker, and a larger layout.

### 🌾 Farming

SimpleSkills Enhanced expands Farming with additional harvesting bonuses, animal loot mechanics, and two unlockable farming perks.

#### Farming Bonuses

- **Harvest Bonus:** +1 percentage point of extra harvest drop chance per level, reaching **+99% at level 99**.
- **Animal Loot Bonus:** +1 percentage point of extra loot chance per level, reaching **+99% at level 99**.
- Animal Loot Bonus applies to extra drops when killing farm animals and to additional wool when shearing sheep.
- Both mechanics use the same Animal Loot Bonus chance.
- Tamable animals are excluded from the extra loot mechanic when killed.

#### Farming XP Improvements

- **Milking XP:** Successfully milking cows and mooshrooms grants Farming XP.
- Milking XP can be configured through the optional `milk_cow` action key in `farming_xp.json`.
- If `milk_cow` is omitted, the base Farming XP value is used.

#### Farming Perks

Both perks unlock at **Farming Level 5**.

##### Bone Meal Mastery

- Use any hoe and right-click a compatible crop to accelerate its growth without consuming Bone Meal.
- Hunger cost decreases as Farming level increases:

| Farming Level | Hunger Cost |
|:--|--:|
| 5–9 | 2 bars |
| 10–14 | 1.5 bars |
| 15–19 | 1 bar |
| 20+ | Free |

- Hunger is consumed only when the crop successfully grows.

![Bone Meal Mastery](docs/images/bone-meal.gif)

##### Auto Plant

- Use any hoe and left-click a fully grown crop on farmland to harvest and automatically replant it.
- Replanting uses matching seeds from the harvested crop's drops when available.
- If no matching seed is dropped, the crop is still replanted without consuming an item.
- Supports compatible crops, including modded crops where applicable.
- Only fully grown crops can be harvested using this perk.
- Stems and double-block crops are excluded from Auto Plant.

![Auto Plant](docs/images/auto-farm.gif)

### ✨ Enchanting

SimpleSkills Enhanced completely overhauls Minecraft's vanilla enchanting system, replacing the standard RNG-based table with an interactive, skill-based minigame.

#### ⛏️ Rune Ores

- Added **Rune Ore** and **Deepslate Rune Ore** to Overworld generation.
- Mining these ores drops **Runes**, required for the new Enchanting system.
- Grants significant Mining XP:
  - Rune Ore: **900 XP**
  - Deepslate Rune Ore: **1,100 XP**
- Each Rune Ore and Deepslate Rune Ore has a **5% chance** to also drop a **Rune Lore Ore**, used to change Glint Styles.

<p align="center">
  <img src="docs/images/mining_rune_ore_stone.gif" alt="Rune stone block" width="600">
  <br>
  <em>Mining Rune Ore</em>
</p>

<p align="center">
  <img src="docs/images/rune_ore.gif" alt="Rune ore" width="600">
  <br>
  <em>Rune Ore</em>
</p>

#### 🔮 Rune Infusion Minigame

Interacting with an Enchanting Table now opens the **Rune Infusion** menu.

- **No XP or Lapis Cost:** Enchanting exclusively consumes Runes (1 Rune per selected enchantment).
- **Multiple Enchantments:** Select up to **4 compatible enchantments** to apply to your equipment at once.

<p align="center">
  <img src="docs/images/select-enchant.jpg" alt="Rune Infusion Selection" width="600">
  <br>
  <em>Rune Infusion — Enchantment Selection</em>
</p>

- **Interactive Gameplay:** Stabilize magical energy by repairing cracks that appear directly on the equipment. Hold your click on each crack before it grows too large and damages the item's integrity.
- **Difficulty Scaling:** Crack speed and frequency depend on the combined levels of the selected enchantments, ranging from Calm to Chaotic.
- **Grading System:** Your performance is graded at the end of each infusion: Poor, Fair, Good, Excellent, or Perfect. Higher grades provide a chance to receive a **bonus enchantment level** for free.

<p align="center">
  <img src="docs/images/enchant-minigame.gif" alt="Rune Infusion Minigame" width="600">
  <br>
  <em>Rune Infusion — Magical Stabilization Minigame</em>
</p>

#### 🌈 Glint Styles

Give your enchanted gear a unique look. Glint Styles are a **cosmetic-only** system that changes how an item's enchantment glint and effects appear. They never change stats or enchantments.

- Open an Enchanting Table and switch to the **Glint Styles** tab in the Rune Infusion menu.
- Select an enchanted item, choose a style, and click **Apply Style**. The left panel previews the selected style on your item before you apply it.
- Items must have at least one enchantment to receive a style.
- **Six styles are available:**
  - **Arcane:** Violet runic circles, orbiting glyphs, and crystals.
  - **Inferno:** Rising embers and crackling heat sparks.
  - **Frost:** Drifting snowflakes and ice shards.
  - **Storm:** Electric arcs that flicker across the equipment.
  - **Divine:** Golden halos, angelic wings on chestplates, and star bursts.
  - **Shadow:** Dark smoke, void filaments, and violet embers.
- **Cost:** Each themed style costs **1 Rune Lore Ore**. Switching back to **Vanilla** is always free.
- Styles are saved on the item and stay with it when you move it, store it, or trade it.
- Styled armor shows effects on every worn piece, and styled tools and weapons show effects while held and on the dropped item.

#### 📈 Over-level Enchanting & Progression

- **Tier Unlocks:** Every 10 profession levels generally unlock the next enchantment tier (e.g., Level 10–19 unlocks Tier II, Level 90–99 unlocks Tier X).
- **Beyond Vanilla Limits:** Supported enchantments can exceed their normal maximum levels (e.g., Sharpness X), configurable through `enchantment_limits.json`.
- **Anvil Integration:** The Anvil respects your current Enchanting profession level and configured limits, allowing you to combine enchanted books up to your unlocked tiers.

#### 🏅 Ranks & Progression

Progress through **10 unique ranks** as you master the art of Rune Infusion.

| Rank | Level Range |
|:--|:--:|
| Rune Novice | 1–10 |
| Rune Initiate | 11–20 |
| Glyph Scribe | 21–30 |
| Sigil Adept | 31–40 |
| Spellweaver | 41–50 |
| Rune Binder | 51–60 |
| Arcane Infuser | 61–70 |
| Master Runesmith | 71–80 |
| Grand Runecaster | 81–90 |
| Archmage of Runes | 91–99 |

### ⚒️ Crafting & Equipment Progression

SimpleSkills Enhanced expands the Crafting profession with equipment rarities, randomized attributes, equipment-specific perks, and a new endgame progression path. Crafted equipment can receive one of seven rarity tiers, with results influenced by Crafting level and the materials used in the recipe.

#### Equipment Rarities

- ⚪ **Common**
- 🔵 **Rare**
- 🩵 **Unique**
- 🟣 **Epic**
- 🟡 **Legendary**
- 🔴 **Mythic**
- ✨ **Transcendent**

Rarity chances improve as the Crafting profession levels up. The following milestones show the baseline distribution for Diamond and Netherite recipes:

| Rarity | Level 1 | Level 50 | Level 99 |
|:--|--:|--:|--:|
| Common | 85.00% | 40.00% | 5.00% |
| Rare | 12.00% | 32.00% | 30.00% |
| Unique | 2.00% | 17.00% | 30.00% |
| Epic | 0.80% | 7.50% | 20.00% |
| Legendary | 0.15% | 2.70% | 10.00% |
| Mythic | 0.04% | 0.65% | 4.00% |
| Transcendent | 0.01% | 0.15% | 1.00% |
| **Total** | **100.00%** | **100.00%** | **100.00%** |

Values between these levels scale continuously with Crafting progression. Transcendent chances are also adjusted by the strongest recognized material in the recipe.

##### Material-Based Transcendent Chances

Maximum Transcendent chance at Crafting level 99:

| Recipe Material Tier | Transcendent Chance |
|:--|--:|
| Wood / Leather | 0.05% |
| Stone | 0.10% |
| Copper | 0.20% |
| Gold | 0.50% |
| Iron | 0.60% |
| Other / Modded | **0.60%** |
| Diamond | 1.00% |
| Netherite | 1.00% |

The strongest recognized material determines the tier. Unknown modded materials use the **Other / Modded** fallback. Any chance removed from the Transcendent tier is transferred to Common, keeping the total rarity distribution at 100%.

##### Randomized Attributes & Perks

Eligible equipment can roll attributes supported by its item category:

- Attack Damage and Critical Hit Chance.
- Durability.
- Attack Speed.
- Armor and Armor Toughness.
- Break Speed for pickaxes, axes, and shovels.
- **Excavation Time Reduction** for shovels, reducing the duration of Sand Investigations.

Break Speed is a standalone equipment attribute, not a perk slot, and stacks additively with the corresponding Mining, Woodcutting, or Excavating profession bonus. Excavation Time Reduction is also a standalone attribute and applies only to eligible shovels. Its effect is applied server-side, with a minimum investigation duration of 5 ticks. Each rarity has its own attribute ranges and roll chances. Epic and higher rarities always receive their applicable attributes.

Attribute tooltips show the rolled value and the possible range, for example `Break Speed: +29% [23% - 30%]`. Maximum rolls are highlighted in gold.

The Excavation Time Reduction ranges follow the same rarity progression as Break Speed:

| Rarity | Excavation Time Reduction |
|:--|--:|
| Common | 2% to 5% |
| Rare | 4% to 8% |
| Unique | 6% to 10% |
| Epic | 8% to 12% |
| Legendary | 12% to 17% |
| Mythic | 17% to 23% |
| Transcendent | 23% to 30% |

Higher rarities also guarantee more perks:

| Rarity | Perks |
|:--|:--:|
| Common | 0–1 |
| Rare | 1 |
| Unique | 1 exclusive perk |
| Epic | 2 |
| Legendary | 2–3 |
| Mythic | 3–4 |
| Transcendent | 5–6 total |

Transcendent equipment receives one signature ability in addition to its regular perks. Perk generation uses equipment-specific pools and prevents duplicate potion-effect perks on the same item.

##### Crafting XP & Reveal Interface

Crafting XP is multiplied according to the rarity of the result:

| Rarity | Crafting XP Multiplier |
|:--|--:|
| Common | 1.00× |
| Rare | 1.10× |
| Unique | 1.20× |
| Epic | 1.40× |
| Legendary | 1.70× |
| Mythic | 2.10× |
| Transcendent | 2.60× |

Unique and higher results use a dedicated Equipment Reveal screen with rarity-specific presentation, sounds, attributes, perks, and multi-item pagination. Common and Rare results do not trigger the reveal sequence.

![Crafting HUD](docs/images/crafting-hud.png)

#### Transcendent Equipment Abilities

Transcendent equipment can roll powerful signature abilities tied to its category, including:

- **Oracle's Vision:** Reveals hostile creatures and rare ores through walls using outlines.
- **Aegis of Purity:** Protects against harmful status effects and prevents hunger loss while the chestplate is equipped.
- **Phantom Stride:** Allows stepping up one block and ignores selected terrain movement penalties.
- **Celestial Wings:** Grants flight while the boots are equipped.
- **Divine Reflection:** Perfect Parries release a divine shockwave against nearby hostile creatures.
- **Astral Pursuit:** Arrows track selected hostile targets.
- **Singularity Bolt:** Crossbow projectiles create a gravitational vortex on impact.
- **Poseidon's Wrath:** Trident hits unleash a water-based area attack.
- **Celestial Range:** Increases melee attack reach.
- **Worldbreaker (Pickaxe):** Mines an eligible 3×3 area and previews affected blocks.
- **Buried Truth (Shovel):** Expands Excavating to a 3×3 area and improves rare reward weights.
- **Eden's Dominion (Hoe):** Harvests and replants a 3×3 crop area while doubling drops.
- **Midas' Touch (Axe):** When felling a tree while sneaking, logs become falling Gold Blocks and leaves become falling Raw Gold Blocks that turn into Gold Nuggets when they land. It also grants a Golden Apple, with a 20% chance for an Enchanted Golden Apple.
- **Abyssal Sovereign (Fishing Rod):** Catches fish and treasure without the fishing tension minigame, yielding 5–10 fish and possible bonus ocean loot.

The default **L** key toggles the area effects of Transcendent gathering tools. Pickaxe, shovel, and hoe toggles are independent and enabled by default. Vein Mining retains priority for eligible ores.

![Transcendent Sword](docs/images/transcendent-sword.png)

#### Crafting Titles & Achievements

Forging weapons of different rarities unlocks permanent rarity-based Crafting achievements and titles. These achievements are saved and integrated into the Profession Titles selection interface.

### 🌌 Transcendence & Celestial Altar

The Celestial Altar provides an endgame workstation for ascending equipment to Transcendent rarity, reforging existing Transcendent gear, improving individual attributes, rerolling individual perks, and salvaging equipment into Transcendency Essence.

#### Transcendency Essence

Transcendency Essence is the catalyst used by the Celestial Altar. It can be obtained from:

| Source | Chance / Requirement |
|:--|:--|
| Hostile mob drops | 0.1% chance, requiring direct player damage or player damage contribution within the last 200 ticks |
| Excavating level 1 | 0.02% chance |
| Excavating level 99 | 0.20% chance |
| Fishing level 1 | 0.15% chance |
| Fishing level 99 | 0.20% chance |
| Transcendent Salvage | 1 eligible item produces 1 Essence |

Excavating and Fishing chances scale with their respective profession levels. Environmental mob deaths and fully automatic grinders without recent player interaction do not qualify for the hostile-mob drop.

#### Celestial Altar Modes

##### Infusion — Ascension & Reforge

The Infusion mode uses one equipment slot and three Transcendency Essence slots. It requires one eligible crafted item and three Essences per operation.

- **Ascension:** Converts eligible non-Transcendent equipment into Transcendent rarity, rolling Transcendent attributes, regular perks, and the category's signature ability.
- **Reforge:** Rerolls the Transcendent attributes and perks of an existing Transcendent item. Signature abilities are rerolled only when the category has multiple available options.
- Both operations preserve enchantments, custom item names, and current durability.
- Successful operations reuse the Equipment Reveal interface and the existing rarity announcement and achievement/title progression.

![Celestial Altar — Infusion](docs/images/infusion-altar.png)

##### Enhance — Individual Attribute & Perk Upgrades

The Enhance mode places the equipment on the left, the selectable attributes and perks in the center, and the Rune input on the right. Each option is an individual action:

- Clicking an attribute spends **1 Rune** and increases that selected attribute by **+1 percentage point**.
- Attribute improvements stop at the maximum value allowed by that rarity's range.
- Clicking a rerollable perk spends **1 Rune** and rerolls only that selected perk. Other perks remain unchanged.
- A perk can be rerolled only when its equipment-specific pool has a valid alternative.
- Runes are consumed one at a time as each action is performed, and the updated value or perk is shown in the interface.

![Celestial Altar — Enhance](docs/images/infusion-enhance.png)

##### Salvage — Recover Transcendency Essence

The Salvage mode accepts exactly one eligible Transcendent equipment item and produces one Transcendency Essence. A double-click confirmation within 1.5 seconds helps prevent accidental destruction. The output must be collected before another salvage operation can be performed.

![Celestial Altar — Salvage](docs/images/infusion-salvage.png)

#### Celestial Altar Recipe & Block Behavior

The Celestial Altar uses the following shaped recipe:

| Material | Quantity |
|:--|--:|
| Obsidian | 4 |
| Rune | 2 |
| Gold Ingot | 2 |
| Nether Star | 1 |

![Celestial Altar Crafting Recipe](docs/images/celestial-altar-craft.png)

- Requires a Diamond-tier pickaxe or better to mine.
- Drops the Celestial Altar block when mined with a valid tool.
- Items stored in the altar's slots are dropped when the altar block is removed, rather than being lost.

### ♻️ Ore Grinder — Equipment Recycling

Added the **Ore Grinder**, a fuel-powered workstation that recycles unwanted crafted equipment and recovers part of its eligible mineral materials.

#### Processing & Interface

- Uses three slots: equipment input, fuel input, and recovered-material output.
- Processes one equipment item per **200 ticks (10 seconds)**.
- Accepts fuels supported by Minecraft's standard furnace fuel system.
- Includes a dedicated interface with processing progress, fuel status, and an animated grinding chamber.
- The equipment is also rendered physically on top of the block while it is being processed, with a synchronized grinding animation and visual effects.

![Ore Grinder Working](docs/images/ore-grinder-working.png)

#### Recoverable Equipment & Materials

The Ore Grinder accepts eligible crafted equipment with supported mineral recipe data, including:

- Swords, pickaxes, axes, shovels, and hoes.
- Helmets, chestplates, leggings, and boots.
- SimpleSkills Glowstone Shields and their upgraded variants.

Bows and crossbows are excluded. Non-mineral ingredients such as wood, sticks, and string are not recovered.

| Equipment | Mineral Recovery Rate |
|:--|--:|
| Swords using two mineral materials | 50% |
| Other supported equipment | 30% |

Fractional recovery is handled probabilistically, rather than always rounding up. The expected recovered amount therefore follows the configured rate, including for recipes that use only one or two eligible mineral materials.

#### Hopper Automation & Block Behavior

The Ore Grinder supports sided inventory automation:

- Hoppers above the block insert eligible equipment.
- Hoppers on the sides can supply fuel.
- Hoppers below the block extract recovered materials.

#### Ore Grinder Crafting Recipe

The shaped crafting recipe uses **6 Iron Ingots, 2 Grindstones, and 1 Furnace**.

![Ore Grinder Crafting Recipe](docs/images/ore-grinder-craft.png)

The block requires a pickaxe to mine. When broken, the Ore Grinder drops its own block and all stored equipment, remaining fuel, and recovered materials exactly once. Normal chunk unloading does not drop or clear its inventory.

### 🖥️ HUD & Interface

#### Skills HUD

- Refreshed visual appearance.
- Removed the original yellow border.

## 📊 Skill Overview

SimpleSkills Enhanced features a dedicated **Skill Overview GUI**, allowing players to inspect their character progression, skill levels, XP, ranks, and unlocked benefits through an interactive interface.

Press **K** (default keybind) to open the Skill Overview.

### ✨ Interface Features

- **Complete Skill Grid:** View all available skills in an organized three-column layout.
- **Individual Skill Progression:** Each skill displays its icon, current level, and XP progress.
- **Detailed Skill Information:** Select any skill to inspect its current bonuses, ranks, abilities, and unlock requirements.
- **Progression Tracking:** Monitor your progress toward the next level with visual XP bars.
- **Character Overview:** Displays total skill levels, Ironman status, and Prestige information.
- **Dynamic Skill Bonuses:** View bonuses and progression values based on your current skill level and server configuration.
- **Localization Support:** Automatically displays information using the client's selected language.

### 🎨 Interface Design

The Skill Overview features a redesigned interface inspired by the Rune Infusion system:

- Golden decorative borders and dark panels.
- Individual skill cards with item icons.
- Highlighted selection and hover states.
- Dedicated progression and XP panels.
- Rank colors consistent with the skill progression system.

### 🔧 Keybind

| Action | Default Key |
|---|---|
| Open Skill Overview | `K` |

The keybind can be customized through Minecraft's Controls menu.

**Note:** The previous skill information display in the multiplayer TAB list has been replaced by this dedicated interface.

![Skill hud](docs/images/skill_hud.png)

#### Profession Rank Titles

- Open the **Profession Titles** menu with **U** by default; the key can be changed in Minecraft's Controls menu.
- Browse professions and choose from ranks already unlocked through that profession's level progression.
- The selection is saved for the player and displayed after their name in chat (for example, `Whandger (Worldforger): Hello!`).
- Use the menu to change or remove the equipped title. A title can only be selected after its rank is unlocked.
- Profession names, rank titles, and menu labels follow the player's Minecraft language where a translation is available.

![Profession Rank Titles menu](docs/images/tittle_menu.png)

#### Languages

The mod reads the language selected in each player's Minecraft client and displays translated interface text where available. Included language files are:

- Arabic (`ar_sa`)
- English (`en_us`)
- Spanish (Spain, `es_es`)
- Spanish (Mexico, `es_mx`)
- French (`fr_fr`)
- Portuguese (Brazil, `pt_br`)

English (`en_us`) is the fallback when a translation is unavailable. For the TAB skill screen, regional variants use the matching language translation when possible (for example, other Portuguese variants use `pt_br` and other Spanish variants use `es_es`).

#### ⚖️ Rebalanced Gear Progression

During testing with a small group of 3–4 players, I noticed that the original equipment requirements were making progression feel too slow. Players were getting discouraged by how long it took to unlock Iron and Diamond equipment.

To address this, I rebalanced the equipment requirements to make progression more rewarding and accessible, while keeping skill levels meaningful and preserving a sense of advancement.

| Armor | Defense Level | Tool | Tool Level |
|:--|--:|:--|--:|
| Leather | 0 | Wood | 0 |
| Gold | 0 | Gold | 5 |
| Copper | 5 | Stone | 10 |
| Turtle Helmet | 15 | Copper | 15 |
| Chainmail | 15 | Iron | 25 |
| Iron | 20 | Diamond | 30 |
| Diamond | 25 | Netherite | 35 |
| Netherite | 30 | — | — |

#### Additional Equipment Requirements

- **Shields:** Defense level 5.
- **Weapons:**
  - Mace: Level 35.
  - Crossbow: Level 10.
  - Bow: Level 0.
  - Trident: Level 30.
- **Elytra:** Prayer level 25.
- Affected items display their requirements in their item lore (e.g., `Requires level 25 Defense`).
- All requirements can be customized through `tool_requirements.json` and `armor_requirements.json`.

#### Equipment from Other Mods

- Tools, swords, bows, crossbows, tridents, armor and shields added by other mods show up by themselves in the settings menu (gear icon in the K menu) under **Level → Other mods**, with their icon, type and skill.
- Each item gets a suggested level from its strength (durability, damage, attack speed, mining speed, armor, toughness), compared with the Minecraft tiers of the same kind and the levels set for them: a ruby pickaxe between Iron and Diamond lands between the Iron and Diamond tool levels, and follows them if they change.
- Operators can change any item's level, send it back to its suggested level (**auto**), filter by mod or type, or turn the requirements for other mods off. Changes are saved in `config.json` under `modded_equipment`.
- An item listed in `tool_requirements.json`, `weapon_requirements.json` or `armor_requirements.json` keeps the level written there as its suggestion.
- As with the rest of the mod, only swords get a Slaying requirement: other melee weapons from mods (spears, maces, hammers) are not listed.

---

## 📜 Original SimpleSkills Features

Everything described in this section belongs to the original **SimpleSkills** mod, created by **obyekt**.

SimpleSkills is a **server-side Fabric mod** that transforms Minecraft into an RPG experience with 15 skills, unlockable equipment, leaderboards, and progression up to level 99.

It works in multiplayer without requiring players to install the mod on their clients. For singleplayer, install it on the client.

### Default Controls

| Key | Function |
|:--|:--|
| `TAB` | Toggle the HUD. |
| `J` | Move the HUD. |

Keys can be rebound in Minecraft's Controls menu.

### ⭐ Main Features

- **15 Skills:** From Mining to Prayer, each with its own progression and benefits.
- **Gear Unlocks:** Diamond, Netherite, and other equipment unlocked according to skill levels.
- **Ironman Mode:** Lose items and XP upon death, with reduced HP (-50%) and 0.2× XP gain. Includes a red skull icon and server death announcement. Can be enforced for all players.
- **Leaderboards:** Top 5 rankings for individual skills or total levels, including an Ironman-exclusive leaderboard. XP continues to be tracked after level 99.
- **Prestige System:** Reach maximum level in all skills to reset progression and earn a Prestige counter next to your name.
- **Natural Economy:** High-level players can provide services such as enchanting, cooking, and crafting.
- **Fully Customizable:** JSON configuration with live reloading through `/simpleskills reload`, without restarting the server.
- **Vanilla+ Experience:** Simple, intuitive, and unobtrusive gameplay.

### 🛠️ The 15 Skills

| Skill | Description |
|:--|:--|
| Mining | Break stone and ores to unlock better tools. |
| Woodcutting | Chop trees. |
| Excavating | Dig dirt, sand, and gravel. |
| Farming | Till, compost, shear, milk, feed, breed animals, and harvest crops. |
| Fishing | Fish faster and unlock better loot. |
| Defense | Take armor hits to unlock better equipment. |
| Slaying | Improve melee combat progression. |
| Ranged | Use bows, crossbows, and tridents. |
| Enchanting | Unlock level-restricted enchantments at the anvil. |
| Alchemy | Brew potions with extended durations. |
| Smithing | Repair and upgrade equipment. |
| Cooking | Prepare meals that restore more hunger and saturation. |
| Crafting | Create more durable tools and armor, with a chance to recover materials. |
| Agility | Run, jump, and swim faster. |
| Prayer | Sacrifice rare items to obtain long-lasting buffs. |

### ⚒️ Original Skill Highlights

#### Mining, Excavating & Woodcutting

- XP is calculated based on block hardness and the required tool.
- Block XP overrides can be configured through `block_mappings.json`.
- Ores mined using Silk Touch grant no XP.

#### 🍖 Cooking

Hunger and saturation multipliers based on skill tier:

| Tier | Multiplier |
|:--|--:|
| Novice | 0.875× |
| Journeyman | 1× |
| Artisan | 1.125× |
| Expert | 1.25× |
| Grandmaster | 1.5× |

- Customizable XP tables encourage players to prepare a variety of foods, including Rabbit Stew, Golden Apple, Pumpkin Pie, and more.

#### 🧪 Alchemy

Potion duration multipliers:

| Tier | Multiplier |
|:--|--:|
| Novice | 1× |
| Journeyman | 1.25× |
| Artisan | 1.5× |
| Expert | 1.75× |
| Grandmaster | 3× |

#### 🧰 Crafting

Durability and ingredient recovery bonuses:

| Tier | Durability Bonus | Ingredient Recovery |
|:--|--:|--:|
| Novice | 0% | 0% |
| Journeyman | 5% | 2.5% |
| Artisan | 10% | 5% |
| Expert | 15% | 7.5% |
| Grandmaster | 25% | 15% |

- Crafted items are signed with the player's name and rank.

#### 🔨 Smithing

Repair bonuses per tier:

| Tier | Repair Bonus |
|:--|--:|
| Novice | 25% |
| Journeyman | 35% |
| Artisan | 45% |
| Expert | 55% |
| Grandmaster | 100% |

- Anvils no longer take damage when repairing items.

Diamond-to-Netherite upgrade durability bonuses:

| Tier | Durability Bonus |
|:--|--:|
| Novice | 0% |
| Journeyman | 5% |
| Artisan | 7.5% |
| Expert | 10% |
| Grandmaster | 20% |

- Smithing bonuses stack with Crafting bonuses.

---

## 💻 Commands

### Players

| Command | Description |
|:--|:--|
| `/simpleskills togglehud` | Toggle the skills HUD. |
| `/simpleskills ironman enable` | Enable Ironman mode. |
| `/simpleskills reset` | Reset your skills. |
| `/simpleskills leaderboard <skill\|total>` | View the regular leaderboard. |
| `/simpleskills leaderboardironman <skill\|total>` | View the Ironman leaderboard. |
| `/simpleskills query <username> <skill\|total>` | Query a player's skill progression. |
| `/simpleskills fishing debug` | Toggle detailed fishing minigame diagnostics for your player. |

### Administrators & Moderators

| Command | Description |
|:--|:--|
| `/simpleskills reload` | Reload configuration files. |
| `/simpleskills reset <username>` | Reset a player's progression. |
| `/simpleskills addxp <username> <skill> <amount>` | Add XP to a player's skill. |
| `/simpleskills setlevel <username> <skill> <level>` | Set a player's skill level. |
| `/simpleskills excavating odds <level>` | Display the exact Excavating loot distribution for a level from 1 to 99. |

---

## ⚙️ Configuration

Configuration files are located in:

```text
server_root/config/simpleskills
```

Customize XP progression, unlock requirements, loot tables, and Ironman difficulty.

### Ironman Configuration

Important Ironman configuration options:

```json
{
  "standard_xp_multiplier": "...",
  "ironman_xp_multiplier": "..."
}
```

---

## 🚀 Installation

1. Install **Fabric Loader** and **Fabric API** for the supported Minecraft version.
2. Download the SimpleSkills Enhanced JAR.
3. Place the JAR inside your server's `mods` folder.
4. For singleplayer, place the JAR inside your client's `mods` folder.
5. Customize the configuration files if desired.
6. Start Minecraft and enjoy your RPG progression!

### Development Environment

The current development environment uses:

| Component | Version |
|:--|:--|
| Minecraft | 26.3 |
| Java | 25.0.1 |
| Fabric Loader | 0.19.5 |
| Fabric API | 0.160.6+26.3 |
| Fabric Loom | 1.17.21 |
| SimpleSkills Enhanced | 1.3.3 |

---

## ❤️ Credits & Acknowledgements

### Original SimpleSkills

Created and maintained by **obyekt**.

All credit for the original concept, foundation, skill system, configuration, and original features belongs to the original author.

Please support his work:

- [Modrinth — SimpleSkills](https://modrinth.com/mod/simpleskills)
- [GitHub — obujekuto/simpleskills](https://github.com/obujekuto/simpleskills)
- [Buy Me a Coffee — obujekuto](https://www.buymeacoffee.com/obujekuto)

### SimpleSkills Enhanced

**Fork developed by Whandger.**

Responsible for the additional improvements introduced in this fork, including:

- Mining, Woodcutting, and Excavating gathering bonuses.
- Mining Vein Mining and Woodcutting Tree Feller mechanics.
- Excavating Sand Investigation, loot progression, ranks, and rewards.
- Fishing Minigame and Fishing Ecosystem.
- Individual fish weight and length attributes.
- Size- and weight-based fishing difficulty and XP rewards.
- Fishing catch results screen displaying the caught fish, its attributes, and awarded XP.
- Slaying combat improvements.
- Ranged projectile bonuses and duplication mechanics.
- Defense bonuses.
- Agility Dash and Double Jump action abilities, Agility ranks, and progressive ability strength.
- Prayer Divine Arts rework with three disciplines, 35 spells, a skillbook, an eight-slot magic wheel, custom spell icons, animated sigils, and individual spell sound cues.
- Farming bonuses, milking XP improvements, Bone Meal Mastery, and Auto Plant.
- Glint Styles with procedural armor and item effects, and Rune Lore Ore.
- Crafting equipment rarities, randomized attributes and perks, rarity-based Crafting XP, and the Equipment Reveal interface.
- Transcendent equipment signature abilities and their gathering, combat, farming, and fishing integrations.
- Celestial Altar ascension, reforging, individual attribute enhancements, perk rerolls, and Transcendency Essence salvage.
- Ore Grinder equipment recycling, mineral recovery, hopper automation, and animated processing.
- Excavating XP rebalance and the shovel-only Excavation Time Reduction attribute.
- HUD and TAB interface improvements.
- Rebalanced equipment progression based on player testing.
- The Abyss endgame expansion, including extended Overworld depth, custom caverns, Abyssal ores, the Crimson Crystal Caverns, the Abyssal Castle, the Ruined Kingdom, and bridges.
- Abyssal boss encounters, custom models and animations, Crimson Blight, endgame equipment, and the Crimson Rune.
- Katana global animation and combat system, Abyssal storage and smelting blocks, Ore Grinder integration, lore chronicle, and dedicated Abyss ambience/music.
- Experimental world-generation compatibility adjustments for Tectonic and Terralith, including the Tectonic minimum-height configuration patch.
- Supporting technical implementations and compatibility work.

---

## SimpleSkills Enhanced Team

**Original Creator:** obyekt

**Fork Developer:** Whandger

*Built upon the original SimpleSkills project with respect for its creator and the community.*
