# SimpleSkills Enhanced

A community-developed fork of [SimpleSkills](https://modrinth.com/mod/simpleskills), a Fabric RPG mod for Minecraft, featuring skill progression, equipment unlocks, and profession-based gameplay — expanded with new mechanics, improvements, and features.

**💬 Feedback & Contact**

Questions, suggestions, or bug reports? Contact me on Discord: **whandger**.

**❤️ Original Mod & Credits**

Created by **obyekt** (Discord: obyekt). This fork builds upon the original project while preserving its core concept and giving credit to its creator.

*   [Modrinth — SimpleSkills](https://modrinth.com/mod/simpleskills)
*   [GitHub — Original Source](https://github.com/obujekuto/simpleskills)

**⚠️ Compatibility & World Generation**

Some features modify mechanics also used by other mods, including mining, woodcutting, farming, and fishing. Mods that alter these systems may cause conflicts or unexpected behavior.

The Abyss changes the Overworld's vertical generation range and includes experimental compatibility adjustments for **Tectonic** and **Terralith**. Conflicts with other world-generation mods or datapacks may still occur.

- **Required Overworld minimum height:** `-256`.
- When Tectonic is installed, SimpleSkills Enhanced attempts to update `config/tectonic.json` before Tectonic initializes. The required setting is:

```json
{
  "global_terrain": {
    "min_y": -256
  }
}
```

- Back up existing worlds before updating. Previously generated chunks are not retroactively converted; a new world is recommended for the most consistent Abyss generation.

**Optional visual integration — [ColorLight](https://modrinth.com/project/colorlight):** Install ColorLight on the client to see colored lighting from the Crimson Crystals and the Abyssal Brazier. This is an optional visual enhancement, not a required dependency and is not needed on the server.

**🔧 Contribute**

Explore the source code or contribute on the [SimpleSkills Enhanced GitHub repository](https://github.com/Whandger/SimpleSkills-Enhanced).

***

## 🏆 Progression Philosophy

Every level represents dedication, every milestone brings meaningful growth, and every skill mastered should make the journey worthwhile. Reaching level 99 is no small feat — it is the ultimate proof of commitment. Players who reach the pinnacle of a skill deserve rewards that feel extraordinary: powerful bonuses, meaningful advantages, and a true sense of mastery. **The greater the effort, the greater the reward.**

## ✨ What the Fork Adds

### 🌌 The Abyss — Endgame Expansion

Descend beneath the Overworld into **The Abyss**, a large endgame underground region filled with monumental caverns, ruined architecture, rare resources, crimson crystal formations, and powerful boss encounters. The Abyss is part of the Overworld, not a separate dimension.

The Overworld extends down to **Y = -256**, opening the Abyss between **Y = -80 and Y = -255**. The expansion introduces new underground geology and cavern systems, an enormous ruined kingdom, the Abyssal Castle, new equipment, functional blocks, exploration lore, and three major boss encounters.

#### 🪨 A Deeper Underground

- A new geological transition connects Deepslate to Abyssal Stone between **Y = -64 and Y = -80**.
- Large irregular caverns and long vertical cave systems create a much larger underground space.
- Regular, monumental, and colossal solid-stone formations give the caves a distinct silhouette.
- Fossilized dead trees and ancient trees appear throughout suitable cavern areas.
- Natural lava aquifers are suppressed inside the Abyss.
- Abyssal Stone variants, cracked and frosted deposits, localized corruption, and monumental Abyssal pillars add variety to the underground environment.

#### 💎 Abyssal Resources

Four ore types are registered for Abyss world generation:

- Diamond Ore
- Emerald Ore
- Rune Ore
- Transcendent Ore

**Transcendent Ore** is a rare endgame resource that drops one Transcendency Essence. Its drops cannot be multiplied by Fortune or skill-based loot duplication, and the ore is excluded from Vein Mining.

#### 🏰 The Abyssal Castle & The Ruined Kingdom

Deep below the Overworld stands the **Abyssal Castle**, a multi-level fortress built into a massive geological foundation near the new bedrock floor.

Its architecture includes underground sewers, dungeons, a royal crypt, a throne hall, a cathedral, residential wings, towers, courtyards, and defensive structures.

The fortress is surrounded by a procedurally ruined kingdom featuring ring avenues, radial roads, plazas, residential ruins, workshops, watchposts, and shrines. The settlement contains **119+ clustered structures across seven architectural styles**.

Abyssal bridges connect distant cavern areas. Their generation supports damaged spans, collapsed supports, terrain-aware foundations, and deterministic structural damage.

<p>
  <img src="https://media.forgecdn.net/attachments/2300/700/abysal-castle-farwaya-jpg.jpg" alt="A distant view of the Abyssal Castle" width="48%">
  <img src="https://media.forgecdn.net/attachments/2300/702/abyssal-castle-jpg.jpg" alt="The Abyssal Castle" width="48%">
</p>
<p>
  <img src="https://media.forgecdn.net/attachments/2300/703/abyssal-castle-in-jpg.jpg" alt="Inside the Abyssal Castle" width="48%">
  <img src="https://media.forgecdn.net/attachments/2300/701/abyssal-bridge-jpg.jpg" alt="An Abyssal Bridge" width="48%">
</p>

#### 🔴 Crimson Crystal Caverns

A crystal-focused region brings enormous crimson formations to the Abyss.

- Giant crystals grow from cavern floors, ceilings, and walls.
- Smaller crystal clusters and buds form around larger deposits.
- Branching Crimson Corruption spreads through localized areas instead of covering the entire Abyss.
- A colossal hollow crystal formation contains a dedicated arena for the Crimson Colossus.

#### 🎨 Colored Lighting — ColorLight Integration

SimpleSkills Enhanced includes colored-light definitions for its Crimson Crystal blocks, budding crystals, clusters, and buds. With [ColorLight](https://modrinth.com/project/colorlight) installed on the client, these formations emit red-toned light, while the Abyssal Brazier produces a warm golden glow. This helps the crystal caverns feel more immersive and gives the brazier lighting that matches its appearance.

**ColorLight is optional and client-side.** It is not required to play SimpleSkills Enhanced and does not need to be installed on the server. Without ColorLight, the blocks remain available with their normal Minecraft lighting, but the custom colored-light effect will not be visible.

<p>
  <img src="https://media.forgecdn.net/attachments/2300/704/abyssal-cristal-jpg.jpg" alt="The Crimson Crystal Caverns" width="48%">
  <img src="https://media.forgecdn.net/attachments/2300/691/crimson-colossus-png.png" alt="The Crimson Colossus" width="48%">
</p>

#### 🛡️ Crimson Equipment & Crimson Blight

Crimson Crystal materials introduce new endgame weapons, tools, and armor. The armor is designed to surpass Netherite and requires five additional Defense levels compared with the Netherite requirement.

Crimson weapons can inflict **Crimson Blight**, which:

- Slows affected targets.
- Deals periodic damage.
- Displays crimson crystal growths adapted to the affected entity's size.

The **Crimson Rune**, guaranteed by the Crimson Colossus, can be held in either hand to cast the currently selected Prayer ability and adds **+20 percentage points** to Prayer spell damage scaling.

#### 👑 Three Major Boss Encounters

##### Abyssal Fallen King

The Fallen King waits on his throne inside the Abyssal Castle. He awakens when a player approaches and enters a multi-phase encounter.

- Dedicated 3D model, emissive rendering, and custom animations for sitting, awakening, combat, movement, attacks, and death.
- Three health-based phases introduce stronger ranged magic and the Abyssal Dash.
- Arena cracks, prison visuals, and dedicated death effects improve the encounter presentation.
- After 20 seconds without nearby players, he returns to his throne and resets.
- Always drops his **sword and crown**. Each reward independently has a **30% chance** to be Transcendent; otherwise, it is Mythic.

<p>
  <img src="https://media.forgecdn.net/attachments/2300/688/abyssal-king-png.png" alt="The Abyssal Fallen King" width="70%">
</p>

##### Abyssal Samurai

The Abyssal Samurai begins as a petrified guardian and awakens when approached.

- Custom 3D model with a stone-shell layer and progressively revealed golden armor.
- Dedicated awakening animation, emissive details, and katana rendering.
- Custom armor geometry, including a 3D chestplate model for the player.
- Uses the katana combat animations and its special Lankai technique.
- Always drops the **Katana of the Last Oath** and one randomly selected armor piece: chestplate, leggings, or boots. Each reward independently has a **30% chance** to be Transcendent; otherwise, it is Mythic.

<p>
  <img src="https://media.forgecdn.net/attachments/2300/689/abyssal-samurai-png.png" alt="The Abyssal Samurai" width="70%">
</p>

##### Crimson Colossus

A massive quadrupedal stone-and-crystal boss guards the colossal crystal arena.

- Custom model with articulated limbs, dorsal crystals, emissive eyes, fissures, and crystals.
- Dedicated segmented boss health bar.
- Five attacks: **Crystal Laser, Seismic Slam, Crystal Barrage, Colossus Leap, and Swipe**.
- Custom attack animations, crimson visual effects, shockwaves, crystal formations, and temporary lighting.
- Guarantees one **Crimson Rune** when defeated.

#### ⚔️ Katana of the Last Oath — Combat & Animation Overhaul

The Katana of the Last Oath uses a shared animation rig for first- and third-person rendering. Its animation library contains **11 clips**, covering sheathed idle, drawing, combat stance, three chained attacks, walking, relaxed guard, sheathing, and the special technique.

**New combat flow:**

- Draw the katana before entering the normal combat stance.
- Chain three attacks: horizontal, rising diagonal, and overhead finisher.
- Combo input buffering allows attacks to chain smoothly.
- After a period without attacking, the player transitions into a relaxed guard and eventually sheathes the katana.
- The vanilla attack cooldown indicator and vanilla attack handling are disabled while the katana is active.

**Special technique — Corte do Último Juramento:**

The special technique is performed **while the katana remains sheathed**:

- Dashes toward and behind a valid target, with collision checks to prevent passing through walls.
- Briefly immobilizes the target for one second.
- Delivers six rapid cuts.
- Deals total damage equivalent to **2× the player's `ATTACK_DAMAGE`**, distributed across the six hits.

The katana requires both hands. The off-hand slot is blocked while it is held in the main hand; existing off-hand items are moved into the inventory or dropped if there is not enough room.

<p>
  <img src="https://media.forgecdn.net/attachments/2300/692/new-itens-abbys-png.png" alt="New Abyssal items and equipment" width="70%">
</p>

#### 🧱 New Blocks, Storage & Exploration

**Abyssal Chest**

- **54 slots** as a single chest.
- **108 slots** as a double chest.
- Adjacent chests combine into one expanded interface with an 18 × 6 layout.

**Abyssal Furnace**

A dedicated furnace that processes standard Minecraft smelting recipes at **3× vanilla speed**.

**Ore Grinder integration**

New Abyssal materials can be processed by the Ore Grinder:

- Abyssal Charred Timber can be processed into an Abyssal Wood Stick.
- Solid and budding Crimson Crystal Blocks can yield Crimson Crystal Shards.

**Abyss Lore Chronicle**

Explore the history of the lost kingdom through an illustrated in-game book.

- Unlockable story entries.
- Server-synchronized discovery progress.
- Dedicated page navigation and page-turn presentation.
- Lore about Abyssal structures and boss encounters.
- A coordinate presentation for discovering the Colossus region.

<p>
  <img src="https://media.forgecdn.net/attachments/2300/690/book-page-1-png.png" alt="A page from the Abyss Lore Chronicle" width="70%">
</p>

**New ambience & music**

The Abyss has dedicated environmental ambience, calm and epic music transitions, and custom sounds for entities, combat abilities, and environmental interactions.

#### 🛠️ World-Generation & Technical Improvements

- Added broader protection against vanilla and third-party structures intersecting the Abyss. The Abyssal Castle remains explicitly allowed.
- Strongholds are rejected when their completed room and corridor layout intersects the Abyss.
- Preserved filters for mineshafts, Ancient Cities, Ruined Portals, Monster Rooms, sculk features, lava aquifers, spawners, and natural vanilla mob spawns.
- Extended structure references to **18 chunks** so the Abyssal Castle, its foundation, and the surrounding Ruined Kingdom can generate across their full footprint.
- Fixed a Minecraft 26.3 startup crash caused by an outdated structure-reference mixin. The implementation now hooks into the chunk dependency pipeline used by this Minecraft version.
- Added Tectonic minimum-height configuration handling for the Abyss.

**World-generation note:** the extended structure-reference range increases world-generation work and memory usage. It can be controlled with `abyss_city_extended_structure_references` in `config/simpleskills/config.json`. Keep it enabled for the full castle and outer settlement generation.

**World-generation reminder:** existing chunks are not regenerated or converted automatically. New world-generation behavior applies to newly generated chunks. A new world is recommended when exploring the Abyss for the first time. Tectonic and Terralith support should be treated as experimental.

### ⛏️ Mining, 🪓 Woodcutting & 🥄 Excavating

#### Gathering Bonuses

*   **Gathering Speed:** +1% block-breaking speed per level, up to **+99% at level 99**.
*   Bonuses require the appropriate tool:
    *   Mining: Pickaxe.
    *   Woodcutting: Axe.
    *   Excavating: Shovel.
*   The bonus multiplies vanilla block-breaking speed rather than replacing its calculation.
*   **Tool Durability Protection:** +1 percentage point per level, up to **99% at level 99**.

### ⛏️ Mining

*   **Loot Duplication:** +5 percentage points of duplication chance every 10 levels, up to **45% at level 90**.
*   **Vein Mining:** Unlocked at level 15. Hold Shift while mining an ore to break connected blocks of the same ore type.
*   Every 15 levels adds 2 extra blocks, up to **12 additional blocks at level 90**.

![Vein Mining](https://media.forgecdn.net/attachments/2172/487/vein-miner-gif.gif)

### 🪓 Woodcutting

*   **Loot Duplication:** +5 percentage points of duplication chance every 10 levels, up to **45% at level 90**.
*   **Tree Feller:** Unlocked at level 5. Hold Shift and break a tree trunk with an axe to make the connected tree fall, including its branches and leaves.
*   Fallen logs and leaves have animations. Leaves produce their normal drops when they land.

![Tree Feller](https://media.forgecdn.net/attachments/2172/468/tree-feller-gif.gif)

### 🥄 Excavating

#### Sand Investigation

Use a shovel to investigate Sand and search for buried treasures.

*   **Investigation Time:** Decreases from 3 seconds at level 1 to 1 second at level 99.
*   Investigations are processed server-side.
*   Only one player can investigate a specific Sand block at a time.
*   Changing the target, tool, selected slot, or dimension, moving too far away, or releasing the interaction cancels the investigation.
*   Canceled investigations leave the Sand block untouched and consume no durability or XP.

![Sand Investigation](https://media.forgecdn.net/attachments/2172/513/excavation-gif.gif)

#### Ranks & Rewards

*   **10 unique ranks**, each with its own name and color.
*   Higher ranks unlock increasingly valuable rewards.
*   **28 possible rewards** across seven rarity tiers:
    *   Common
    *   Uncommon
    *   Rare
    *   Very Rare
    *   Epic
    *   Legendary
    *   Mythic

Reward chances and rarity budgets scale with Excavating level. The distribution adjusts to available rewards and always totals **100%**, including the chance of finding Nothing.

#### 📊 Excavating Loot Odds

The following table shows the rarity distribution at selected Excavating levels. **Nothing** represents an investigation that produces no reward.

| Rarity                 | Level 1               | Level 30              | Level 60              | Level 99              |
| ---------------------- | --------------------- | --------------------- | --------------------- | --------------------- |
| Common                 | 70%                   | 35%                   | 15%                   | 5%                    |
| Uncommon               | 10%                   | 25%                   | 25%                   | 15%                   |
| Rare                   | 5%                    | 20%                   | 25%                   | 25%                   |
| Very Rare              | 0%                    | 0%                    | 8%                    | 20%                   |
| Epic                   | 5%                    | 7%                    | 15%                   | 15%                   |
| Legendary              | 0%                    | 0%                    | 3%                    | 12%                   |
| Mythic                 | 0%                    | 0%                    | 0%                    | 8%                    |
| Nothing                | 10%                   | 13%                   | 9%                    | 0%                    |
| <strong>Total</strong> | <strong>100%</strong> | <strong>100%</strong> | <strong>100%</strong> | <strong>100%</strong> |

_These percentages represent rarity distribution, not individual item drop chances. Each reward's probability depends on the available rewards and the player's Excavating level._

#### XP Rewards

Every completed investigation grants XP based on the discovery:

| Discovery | Total XP |
| --------- | -------- |
| Nothing   | 100      |
| Common    | 200      |
| Uncommon  | 275      |
| Rare      | 350      |
| Very Rare | 550      |
| Epic      | 850      |
| Legendary | 1300     |
| Mythic    | 2100     |

Additional mechanics:

*   Very Rare and higher discoveries trigger chat notifications.
*   Legendary and Mythic discoveries also trigger special sounds and particle effects.
*   Investigated Sand becomes `simpleskills:investigated_sand`, a special block that cannot be investigated again.
*   The block retains vanilla Sand textures and properties, including gravity, breaking, drops, and placement behavior.
*   Includes **18 additional recipes** for sandstone, TNT, and concrete powder.
*   Excavating benefits from the shared Gathering Speed and Tool Durability Protection bonuses.

***

### 🎣 Fishing

Fishing becomes an interactive experience where players must react to real fish, manage line tension, and fight to land their catch.

#### Real-Time Fishing Minigame

The fishing process has five stages:

**Settling → Waiting → Approaching → Biting → Fighting**

*   **Real Fish Entities:** Uses real fish entities in the world, including vanilla and newly added species.
*   **Fish Approach:** Fish swim toward the bait before biting.
*   **Bite Timing:** Right-click during the bite window to start the fight.
*   **Directional Fights:** Fish pull left, right, or pause. Counter their movement by looking in the opposite direction while reeling.
*   **Dynamic HUD:** Displays line tension, fish fatigue, catch progress, and fish movement.
*   **Line Tension:** Excessive tension breaks the fishing line.
*   **Fish AI:** Fish behavior is controlled during an active session and restored when it ends.
*   **Fish Awareness:** Fish can react to nearby players through configurable hearing and vision systems.

![Fishing Minigame](https://media.forgecdn.net/attachments/2172/431/ezgif-81ba8e1b218f3059-gif.gif)

#### 🐟 Individual Fish Attributes

Each fish has individual **weight and length** attributes, making every catch different.

*   Attributes are generated individually, not fixed for an entire species.
*   Fish of the same species can have different sizes and weights.
*   Tropical Fish variants are supported.
*   Individual attributes influence the fish's strength and fight difficulty.

#### 💪 Size-Based Fishing Difficulty

Larger fish are generally harder to catch.

*   Weight and length influence fish strength during the fight.
*   Stronger fish create a greater challenge when countering movements and managing line tension.
*   Smaller and lighter fish are generally easier to land.

This makes every encounter different, even when catching the same species.

#### 📈 Size-Based Fishing XP

Fishing XP is calculated using the individual fish's characteristics.

*   Both weight and length influence the XP awarded.
*   Larger fish can grant more XP, while smaller catches generally grant less.
*   Size-based scaling uses a square-root calculation, with a multiplier between **0.6× and 2.0×**.
*   The final reward is capped at **3× base XP**, including the species multiplier.
*   XP is calculated server-side and awarded through the normal Fishing progression system.

#### 🎣 Fishing Catch Results

![Fishing Catch Results](https://media.forgecdn.net/attachments/2172/442/fish-catch-hub-gif.gif)

#### 🐠 Supported Fish Species

Each species has its own fight characteristics, XP multiplier, habitat preferences, and minimum Fishing level.

| Species           | Pull Strength | Fatigue Factor | XP Multiplier | Minimum Level |
| ----------------- | ------------- | -------------- | ------------- | ------------- |
| Cod               | 1.00×         | 1.00×          | 1.00×         | 1             |
| Salmon            | 1.20×         | 0.85×          | 1.15×         | 1             |
| Tropical Fish     | 0.85×         | 1.15×          | 1.30×         | 1             |
| Pufferfish        | 1.10×         | 0.90×          | 1.50×         | 25            |
| Trout             | 1.05×         | 1.00×          | 1.05×         | 1             |
| Largemouth Bass   | 1.20×         | 0.90×          | 1.15×         | 1             |
| Catfish           | 1.35×         | 0.75×          | 1.35×         | 5             |
| Northern Pike     | 1.55×         | 0.82×          | 1.45×         | 5             |
| Carp              | 1.15×         | 0.88×          | 1.10×         | 1             |
| Tuna              | 1.65×         | 0.72×          | 1.80×         | 15            |
| Swordfish         | 1.95×         | 0.68×          | 2.10×         | 15            |
| Mahi-mahi         | 1.35×         | 0.84×          | 1.55×         | 10            |
| Reef Shark        | 2.00×         | 0.62×          | 2.30×         | 20            |
| Great White Shark | 2.65×         | 0.55×          | 2.80×         | 25            |
| Whale Shark       | 2.80×         | 0.50×          | 3.00×         | 25            |

**New fish variants:**

![New Fish Species](https://media.forgecdn.net/attachments/2225/242/preview_all_species-png.png)

#### 🐋 Marine Wildlife

The aquatic ecosystem also includes marine mammals that inhabit the oceans:

*   **Humpback Whale:** A large marine mammal entity with its own model and texture.
*   **Orca:** A marine mammal entity with its own model and texture.

These animals are ambient wildlife and are **not catchable fish species**.

#### 🌊 Fishing Ecosystem

The ecosystem manages fish populations and checks whether a location is suitable for fishing.

*   **Water Validation:** Checks connected water volume and depth.
*   **Habitat Preferences:** Fish species have preferred biomes, water temperatures, and habitat conditions.
*   **Minimum Requirements:** Configurable water volume and depth determine eligible locations.
*   **Natural Spawning:** Fish species can spawn naturally in suitable biomes according to their habitat profiles and configured spawn weights.
*   **Population Management:** Tracks eligible fish and replenishes the local population when needed.
*   **Discreet Spawning:** New fish spawn away from the player and bait, preferring deeper water and locations outside the player's view.
*   **Population Limits:** A configurable maximum prevents unlimited spawning.
*   **Flexible Requirements:** The minimum fish count is a replenishment target, not a strict requirement. At least one eligible fish is enough to fish.

#### 📈 Fishing Skill Progression

Fishing levels improve several aspects of the minigame:

*   **Fish Attraction Speed:** Up to +150% at level 99 (2.5× base speed).
*   **Fish Fatigue:** Up to +100% at level 99, making fish tire faster.
*   **Line Tension:** Up to 40% less tension growth at level 99.
*   **Line Recovery:** Up to +100% at level 99.

These bonuses can be configured individually.

The original fishing speed bonus can also be disabled independently through `fishing_speed_bonus_enabled`.

#### 🎁 Fishing Rewards & Durability

*   **Main Catch:** The fish item matches the species caught.
*   **Fish Items:** New fish species have their own raw and cooked food items.
*   **Bonus Loot:** A separate loot roll can award additional junk and treasure.
*   **No Duplicate Fish Category:** Bonus loot excludes fish because the main catch is already awarded.
*   **Loot Fallback:** Vanilla fishing loot is used when the custom rank-based table is unavailable or disabled.
*   **XP Rewards:** Based on configured catch XP, the species multiplier, and the individual fish's size and weight.
*   **Durability:** A successful catch consumes 1 fishing rod durability point.
*   **Escaped Fish:** Escaped fish grant no XP or rewards.
*   **Broken Line:** Applies a configurable durability penalty (default: 3).

#### 🛠 Fishing Debug & Configuration

*   **Debug Command:** `/simpleskills fishing debug` toggles detailed fishing diagnostics.
*   **Fishing Mechanics:** Configure detection range, attraction speed, flee range, hearing, vision, fatigue, line tension, recovery, bite window, and durability penalties.
*   **Ecosystem:** Configure minimum water volume and depth, fish population targets, maximum population, and spawning.
*   **Species Requirements:** Set minimum Fishing levels for individual species.

***

### ⚔️ Slaying

*   **Sword Damage:** +0.3% per level, up to **+29.7% at level 99**.
*   **Critical Hit Chance:** +0.5 percentage points per level, up to **49.5% at level 99**.
*   **Custom Critical Hits:** Deal 1.5× damage.
*   **Vanilla Compatibility:** Vanilla critical hits remain functional. A vanilla critical and a SimpleSkills critical can trigger on the same hit.
*   **Life Steal I (Level 50):** 30% chance to recover half a heart.
*   **Life Steal II (Level 99):** 60% chance to recover half a heart.
*   Bonuses apply to swords during charged attacks.

### 🏹 Ranged

*   **Projectile Damage:** +0.5% per level, up to **+49.5% at level 99**.
*   **Double Shot (Levels 1–50):** +2 percentage points of duplication chance per level, reaching 100% at level 50.
*   **Triple Shot (Levels 51–99):** The chance of firing a second extra projectile increases from 0% at level 50 to 100% at level 99.
*   **Maximum Projectiles:** Up to 3 projectiles per shot.
*   **Weapons:** Bows and Crossbows.
*   **Arrow Duplication:** Works with both weapons.
*   **Firework Duplication:** Works with Crossbows only.
*   **Multishot:** Each projectile has an independent duplication chance.
*   **Free Duplication:** Extra projectiles consume no additional ammunition and grant no extra skill XP.
*   **Trajectory:** Duplicated projectiles follow the original direction and spawn at randomized positions.

![Triple Shot](https://media.forgecdn.net/attachments/2172/852/triple-shoot-gif.gif)

### 🛡️ Defense

**Passive Bonuses:**

*   **Damage Reduction:** +0.3 percentage points per level, up to **29.7% at level 99**.
*   **Armor Durability Protection:** +1 percentage point per level, up to **99% at level 99**.
*   **Knockback Resistance:** +0.5 percentage points per level, up to **49.5% at level 99**.

**⚔️ Active Combat Mechanics — Parry System:**

**\[Level 10\] Perfect Parry:** Successfully blocking a physical attack within the precise timing window after raising your shield stuns the attacker for **2 seconds (1 second against bosses)** and grants **2x Defense XP**.

![Perfect Parry Stun](https://media.forgecdn.net/attachments/2188/113/parry-stun-gif.gif)

**\[Level 30\] Projectile Reflection:** Perfectly timed shield blocks deflect incoming arrows, tridents, Shulker bullets, and fireballs back toward their original owners, including projectiles from Ghasts, Blazes, the Wither, and the Ender Dragon.

![Projectile Reflection](https://media.forgecdn.net/attachments/2188/114/parry-arrow-gif.gif)

**\[Level 50\] Enhanced Parry:** Increases Perfect Parry XP rewards from **2x to 2.5x** and enhances the visual impact with more intense particle bursts.

**\[Level 75\] Counterattack Mastery:** Successfully performing a Perfect Parry grants **+20% melee and ranged damage for 5 seconds**.

**\[Level 99\] Impenetrable Aegis:** Unlocks the maximum **22-tick Parry Window**, an exclusive legendary parry sound, and a spectacular Totem of Undying-inspired particle aura.

**⏱️ Parry Window Progression:**

*   Starts at **4 ticks at level 10**.
*   Increases by **2 ticks every 10 Defense levels**.
*   Reaches a maximum of **22 ticks at level 99**.

**⚔️ Shield Improvements:**

*   **Instant Shield Activation:** Removes the vanilla 0.25-second shield activation delay.
*   **Expanded Shield Coverage:** Increases the blocking angle from **90° to 120°**.
*   **Enemy Stun:** Stunned enemies temporarily lose their AI and movement capabilities, and cannot inflict contact damage while the effect lasts.

### 🏃 Agility

Agility improves movement speed and unlocks two movement abilities that grow stronger as the skill levels up.

*   **Movement Speed:** +0.3% per level, up to **+29.7% at level 99**.
*   **Double Jump (Level 10):** Press Space while airborne to jump again. It starts at **1× strength at level 10**, scales with Agility, and reaches **2× at level 40**.

![Double jump max level](https://media.forgecdn.net/attachments/2190/699/double-jump-maxlvl-gif.gif)

*   **Dash (Level 15):** Press the configurable Dash key (default: `V`) to burst in your movement direction. It starts at **1× strength at level 15** and scales up to **2.86× at level 99**. Its cooldown decreases with Agility, and it briefly protects the player from damage.

![Dash max level](https://media.forgecdn.net/attachments/2190/700/dash-gif.gif)

*   Ability strength multipliers are displayed in the TAB skill summary.

| Rank               | Level Range |
| ------------------ | ----------- |
| Wanderer           | 1–9         |
| Lightfoot          | 10–19       |
| Jumper             | 20–29       |
| Acrobat            | 30–39       |
| Wind Runner        | 40–49       |
| Wraith             | 50–59       |
| Zephyr             | 60–69       |
| Gale               | 70–79       |
| Lightning          | 80–89       |
| Untouchable Legend | 90–99       |

### 🙏 Prayer — Divine Arts

Prayer has been reworked into three magic disciplines: **Divine**, **Unholy**, and **Elementalist**. The trees contain **35 spells** unlocked from levels 1 to 99. Each player follows one discipline at a time, and switching disciplines clears the eight-slot loadout.

#### Progression & Buff Scaling

*   **Elemental Spell Unlocks:** Elemental spells unlock at levels **1, 10, 20, 30, and 40**, with one spell from each element becoming available at each milestone. The Magic Skillbook displays spells in their level-based unlock order.
*   **Buff Duration:** Light Orb, Divine Protection, and Dark Pact gain **+2.31% duration per Prayer level**.
*   **Buff Strength:** Effect strength increases by 1 every 20 Prayer levels. Divine Protection is capped at **Resistance IV**.
*   **Sacred Healing:** Holy Light, the level 60 healing spell, has been renamed to **Sacred Healing**. Related identifiers, its VFX class, sound event, icon, and translations have been updated. Existing saved loadouts using `holy_light` are automatically converted to `sacred_healing`.

#### Controls

These keys can be changed in Minecraft's Controls menu.

*   **B — Magic Skillbook:** Choose a discipline, browse unlocked spells, and equip them into the active slot.
*   **C — Magic Wheel:** Shows the eight loadout slots.
    *   Left-click a slot to open the spell picker for that slot.
    *   Right-click a slot to make it the active slot.
    *   In the picker, click a spell to equip it into the slot.
*   **R — Cast:** Casts the spell in the active slot.

#### Casting Rules

*   Casting requires an empty main-hand slot. Items can be held in the offhand.
*   Casting is blocked while the player is actively blocking with a shield.
*   Targeted spells use the first living entity or block in your line of sight, up to 24 blocks away. Some spells affect you or nearby allies instead.
*   Offensive spells do not affect other players.
*   **Spell XP:** Starting at Prayer level 20, offensive spells and spells with a cooldown of 600 ticks or more receive an additional **+0.15x XP multiplier per level**. Other spells grant **0.5x their base XP**.
*   Each spell has its own cooldown. Cooldowns shorten as Prayer level increases, by up to about 35% at level 99, with a minimum of 20 ticks.
*   Spell damage and healing scale with Prayer level, reaching about +59% at level 99.

#### Timing, Damage & Feedback

*   **Synchronized Impacts:** Damage, debuffs, visual effects, sound cues, and impact feedback use shared impact timings, keeping each hit aligned across the server and client.
*   **Multi-Hit Spells:** Abilities such as Holy Bolt, Thunderstorm, Celestial Wrath, Apocalypse, Inferno, Burning Ground, Unholy Ground, and Blizzard can trigger multiple individual impacts during one cast.
*   **Holy Bolt:** Each of its seven beams deals **1/7 of the total damage** on the tick it pierces the target. Target invulnerability frames are reset before each beam so all seven hits can register.
*   **Damage Attribution:** Damage-dealing spells attribute hits to the player, allowing mobs to retaliate and damage-display mods to identify the player as the source. Dark Pact's self-damage remains unattributed to an attacker.
*   **Native Knockback:** Knockback uses Minecraft's native mechanics, with the player as its source.
*   **Dynamic Spell Lighting:** Temporary light sources illuminate the actual world, including nearby terrain and walls. Light follows projectile spells, remains around impact locations, and gradually fades after the effect ends.
*   **Lighting Management:** Spell lighting uses temporary Light Blocks, restores the original block state when removed, and is limited to eight simultaneous active light sources. Cosmetic visual connections do not create additional lights.
*   **Impact Feedback:** Camera shake and screen flash run independently. Weaker impacts no longer interrupt stronger camera shakes, and impact cues without a flash do not cancel an existing screen flash.
*   The active spell's cooldown appears in a small HUD tile next to the Dash indicator.
*   Every spell has its own sound cue and a procedurally generated 3D effect, so no particle spritesheets are used. Sound cues for multi-hit abilities are synchronized with their individual impacts.
*   Existing area-spell beams have been preserved.

#### K Menu

The Prayer section of the K menu displays:

*   Damage and healing values.
*   Cooldown reduction.
*   XP earned per spell.
*   Buff strength.
*   Unlocked spells.

The next-unlock section and individual per-skill buff lines have been removed.

The original candle-sacrifice buff mechanic has been removed in this fork.

![Big scale magic](https://media.forgecdn.net/attachments/2222/526/big-scale-magic-gif.gif)

![Small scale magic](https://media.forgecdn.net/attachments/2222/527/small-scale-magic-gif.gif)

### 🌾 Farming

Farming now offers additional perks that reward players for developing their agricultural skills.

#### Farming Bonuses

*   **Harvest Bonus:** +1 percentage point of extra harvest drop chance per level, up to **99% at level 99**.
*   **Animal Loot Bonus:** +1 percentage point of extra loot chance per level, up to **99% at level 99**.
    *   Applies to drops from killed farm animals.
    *   Also provides a chance to obtain extra wool when shearing sheep.
    *   Both mechanics share the same bonus chance.

#### 🔓 Farming Perks

Both perks unlock at **Farming Level 5**.

**Bone Meal Mastery:** Use any hoe and right-click a compatible crop to apply bone meal without consuming bone meal items.

*   Levels 5–9: Costs 2 hunger bars.
*   Levels 10–14: Costs 1.5 hunger bars.
*   Levels 15–19: Costs 1 hunger bar.
*   Level 20+: Free.

![Bone Meal Mastery](https://media.forgecdn.net/attachments/2172/750/bone-meal-gif.gif)

**Auto Plant:** Use any hoe and left-click a mature crop planted on farmland to harvest and automatically replant it.

*   Uses seeds obtained from the harvested crop's own drops.
*   Supports compatible crops, including modded crops where applicable.
*   Only mature crops can be harvested this way.

![Auto Plant](https://media.forgecdn.net/attachments/2172/753/auto-farm-gif.gif)

### ✨ Enchanting

SimpleSkills Enhanced completely overhauls Minecraft's vanilla enchanting system, replacing the standard RNG-based table with an interactive, skill-based minigame.

#### ⛏️ Rune Ores

*   Added **Rune Ore** and **Deepslate Rune Ore** to Overworld generation.
*   Mining these ores drops **Runes**, required for the new Enchanting system.
*   Each Rune Ore and Deepslate Rune Ore has a **5% chance** to also drop a **Rune Lore Ore**, used to change Glint Styles.
*   Grants significant Mining XP:
    *   Rune Ore: **900 XP**
    *   Deepslate Rune Ore: **1,100 XP**

![Mining Rune Ore](https://media.forgecdn.net/attachments/2184/766/mining_rune_ore_stone-gif.gif)

_Mining Rune Ore — Stone Variant_

![Rune Ore](https://media.forgecdn.net/attachments/2184/822/rune_ore-gif.gif)

_Rune Ore — with animation_

#### 🔮 Rune Infusion Minigame

Interacting with an Enchanting Table now opens the **Rune Infusion** menu.

*   **No XP or Lapis Cost:** Enchanting exclusively consumes Runes (1 Rune per selected enchantment).
*   **Multiple Enchantments:** Select up to **4 compatible enchantments** to apply to your equipment at once.

![Rune Infusion Selection](https://media.forgecdn.net/attachments/2181/188/select-enchant-jpg.jpg)

_Rune Infusion — Enchantment Selection_

*   **Interactive Gameplay:** Stabilize magical energy by repairing cracks that appear directly on the equipment. Hold your click on each crack before it grows too large and damages the item's integrity.
*   **Difficulty Scaling:** Crack speed and frequency depend on the combined levels of the selected enchantments, ranging from Calm to Chaotic.
*   **Grading System:** Your performance is graded at the end of each infusion: Poor, Fair, Good, Excellent, or Perfect. Higher grades provide a chance to receive a **bonus enchantment level** for free.

![Rune Infusion Minigame](https://media.forgecdn.net/attachments/2182/175/enchant-minigame-gif.gif)

_Rune Infusion — Magical Stabilization Minigame_

#### 🌈 Glint Styles

Give your enchanted gear a unique look. Glint Styles are a **cosmetic-only** system that changes how an item's enchantment glint and effects appear. They never change stats or enchantments.

*   Open an Enchanting Table and switch to the **Glint Styles** tab in the Rune Infusion menu.
*   Select an enchanted item, choose a style, and click **Apply Style**. The left panel previews the selected style on your item before you apply it.
*   Items must have at least one enchantment to receive a style.
*   **Six styles are available:**
    *   **Arcane:** Violet runic circles, orbiting glyphs, and crystals.
    *   **Inferno:** Rising embers and crackling heat sparks.
    *   **Frost:** Drifting snowflakes and ice shards.
    *   **Storm:** Electric arcs that flicker across the equipment.
    *   **Divine:** Golden halos, angelic wings on chestplates, and star bursts.
    *   **Shadow:** Dark smoke, void filaments, and violet embers.
*   **Cost:** Each themed style costs **1 Rune Lore Ore**. Switching back to **Vanilla** is always free.
*   Styles are saved on the item and stay with it when you move it, store it, or trade it.
*   Styled armor shows effects on every worn piece. Styled tools and weapons show effects while held and on the dropped item.

![Skills HUD](https://media.forgecdn.net/attachments/2236/153/enchant-effects-tools-gif.gif)

#### 📈 Over-level Enchanting & Progression

*   **Tier Unlocks:** Every 10 profession levels generally unlock the next enchantment tier (e.g., Level 10–19 unlocks Tier II, Level 90–99 unlocks Tier X).
*   **Beyond Vanilla Limits:** Supported enchantments can exceed their normal maximum levels (e.g., Sharpness X), configurable through `enchantment_limits.json`.
*   **Anvil Integration:** The Anvil respects your current Enchanting profession level and configured limits, allowing you to combine enchanted books up to your unlocked tiers.

#### 🧰 Crafting

##### ⚒️ Equipment Rarities

Every eligible durable crafting result rolls one of seven rarities: ⚪ Common, 🔵 Rare, 🩵 Unique, 🟣 Epic, 🟡 Legendary, 🔴 Mythic and ✨ Transcendent. Higher Crafting levels make rarer results more accessible:

| Rarity         | Level 1 | Level 50 | Level 99 |
| -------------- | ------- | -------- | -------- |
| ⚪ Common       | 85.00%  | 40.00%   | 5.00%    |
| 🔵 Rare        | 12.00%  | 32.00%   | 30.00%   |
| 🩵 Unique      | 2.00%   | 17.00%   | 30.00%   |
| 🟣 Epic        | 0.80%   | 7.50%    | 20.00%   |
| 🟡 Legendary   | 0.15%   | 2.70%    | 10.00%   |
| 🔴 Mythic      | 0.04%   | 0.65%    | 4.00%    |
| ✨ Transcendent | 0.01%   | 0.15%    | 1.00%    |

*   **Material matters:** The strongest material in the recipe sets the Transcendent ceiling. At level 99, Wood/Leather tops out at 0.05%, Iron at 0.60%, and Diamond and Netherite keep the full 1%.
*   **Randomized attributes:** Rarer equipment can roll Damage, Break Speed, Attack Speed, Armor, Toughness, Durability, Attack Reach, Armor Penetration, Combat Frenzy, First Strike, Rhythmic Discharge, Tenacity, Mobility, Elemental Resistance and Excavation Time Reduction. Each attribute only appears on equipment categories that support it.
*   **Max Roll display:** Attributes show their roll and the possible range for their rarity, for example `Break Speed: +29% [23% - 30%]`. Maximum rolls are highlighted in gold, in the tooltip and in the reveal screen.
*   **Perks:** Higher rarities guarantee more perks, from 0–1 on Common up to 5–6 on Transcendent, drawn from equipment-specific pools. Transcendent items also get a signature ability.
*   **Crafting XP:** Rarer results grant more Crafting XP, from 1.00× on Common up to 2.60× on Transcendent.
*   **Server announcements:** Legendary, Mythic and Transcendent results are announced to the whole server.

##### ✨ Equipment Reveal

Unique and higher results open a full-screen reveal with rarity-themed visuals, custom sounds, detailed attribute and perk inspection, and pagination for batches of crafted items.

![Equipment Reveal](https://media.forgecdn.net/attachments/2264/872/crafting-hud-png.png)

##### 🌟 Transcendent Abilities

Transcendent equipment carries a signature ability that changes how you play with it. Highlights include:

*   **Oracle's Vision:** Reveals hostile creatures and rare ores (Diamond, Ancient Debris, Rune Ore) through walls.
*   **Aegis of Purity:** Immunity to harmful status effects and no hunger loss while wearing the chestplate.
*   **Celestial Wings:** Flight while wearing the boots.
*   **Divine Reflection:** Perfect Parries release a shockwave that damages, slows and knocks back nearby hostiles.
*   **Astral Pursuit, Singularity Bolt, Poseidon's Wrath:** Homing arrows, gravitational crossbow bolts and water-based trident attacks.
*   **Worldbreaker (Pickaxe), Buried Truth (Shovel), Eden's Dominion (Hoe):** 3x3 area effects for mining, excavating and farming.
*   **Midas' Touch (Axe):** Sneak-felling a tree turns logs and leaves into falling gold.
*   **Abyssal Sovereign (Fishing Rod):** Instant catches with bonus ocean loot.

The 3x3 area effects can be toggled with the **L** key, and each tool can be set independently.

![Transcendent Sword](https://media.forgecdn.net/attachments/2264/876/transcendent-sword-png.png)

##### 🌌 Transcendency & the Celestial Altar

**Transcendency Essence** is a rare crafting catalyst (stacks to 64). You can get it from hostile mob drops, Excavating and Fishing rolls, and by salvaging Transcendent equipment, which gives exactly one Essence per item.

The **Celestial Altar** has three modes:

*   **Infusion:** Ascend eligible equipment to Transcendent, or reforge existing Transcendent gear for a fresh roll. Enchantments, custom names and durability are kept.
*   **Salvage:** Sacrifice a Transcendent item for one Essence. A double-click confirmation prevents accidents.
*   **Enhance:** Spend Runes to add +1.00 percentage point to a chosen attribute, or to reroll one attribute or perk in place. Attribute and perk order is preserved.

Each operation plays a server-confirmed ritual animation, from a 2.4-second Transcendence Ritual to a Salvage that breaks the item into Essence.

![Celestial Altar – Infusion](https://media.forgecdn.net/attachments/2264/873/infusion-altar-png.png)

![Celestial Altar – Salvage](https://media.forgecdn.net/attachments/2264/875/infusion-salvage-png.png)

![Celestial Altar – Enhance](https://media.forgecdn.net/attachments/2264/874/infusion-enhance-png.png)

**Celestial Altar Recipe:** 4 Obsidian, 2 Rune, 2 Gold Ingot and 1 Nether Star. Requires a Diamond-tier pickaxe to mine.

![Celestial Altar Crafting Recipe](https://media.forgecdn.net/attachments/2264/888/celestial-altar-craft-png.png)

##### ♻️ Ore Grinder

The **Ore Grinder** recycles unwanted equipment back into minerals. It runs on any standard furnace fuel and processes one item every 10 seconds.

*   Recovers **50% of the primary mineral ingredients** (Iron, Gold, Copper or Diamond) of the recipe. Fractional amounts are resolved probabilistically, so the long-term average is exactly 50%.
*   Works on any supported durable equipment, whether or not it has a SimpleSkills rarity. Bows are not supported.
*   Netherite-upgraded items return their Diamond base material.
*   Fully automatable with hoppers: top for equipment, side for fuel, bottom for output.
*   The processed item is physically rendered and ground on top of the machine.

**Ore Grinder Recipe:** 6 Iron Ingot, 2 Grindstone and 1 Furnace.

![Ore Grinder Crafting Recipe](https://media.forgecdn.net/attachments/2269/724/ore-grinder-craft-png.png)

![Ore Grinder in Action](https://media.forgecdn.net/attachments/2269/725/ore-grinder-working-png.png)

##### 🔧 Crafting Commands

*   `/simpleskills rarity <rarity>`: Forces a rarity roll onto the held durable item (moderators).
*   `/simpleskills crafting odds <level>`: Shows the rarity distribution and Transcendent chance per material tier for a Crafting level (moderators).
*   `/simpleskill`: Short alias for `/simpleskills`.

##### 🛡️ Glowstone Shields

Three new shields with progressively improved durability and light emission:

| Shield                     | Durability | Light Level |
| -------------------------- | ---------- | ----------- |
| Glowstone Shield           | 504        | 13          |
| Diamond Glowstone Shield   | 672        | 14          |
| Netherite Glowstone Shield | 1,008      | 15          |

**✨ Portable Lighting**

*   Shields emit light while held in either hand.
*   Each player receives a single temporary light source.
*   The original block state is restored when the shield is no longer held, when the player disconnects, or when the server stops.
*   Higher-tier shields provide stronger illumination.

**⚒️ Crafting & Progression**

*   **Glowstone Shield:** Crafted using Iron Ingots, Glowstone Dust, and Glowstone.
*   **Diamond Glowstone Shield:** Crafted using Diamonds, Glowstone Dust, and Glowstone.
*   **Netherite Glowstone Shield:** Upgraded from a Diamond Glowstone Shield using a Netherite Upgrade Smithing Template and a Netherite Ingot.
*   Crafting the base Glowstone Shield requires Crafting Level 15.
*   Reaching Crafting Level 15 triggers an unlock notification explaining how to obtain the shields.
*   Trying to take the base Glowstone Shield below Crafting Level 15 shows the required level on the action bar.
*   The crafting restriction also applies to the standard crafting table and the 2×2 inventory crafting grid.
*   The Crafting section of the K menu shows the Glowstone Shield unlock status.

##### 👑 Custom 3D Shield Designs

Introduced custom shield models with a detailed royal-inspired appearance:

*   Reinforced metallic frames and decorative borders.
*   Gold and lapis lazuli ornamental details.
*   Crown-shaped upper decoration and lower reinforcement.
*   Gemstone settings and corner mounts.
*   Extruded Glowstone crystals with full-bright rendering.
*   Support for banner patterns and enchantment glint.
*   Native shield positioning and blocking transformations.

#### 🧰 Crafting — Level Progression

Durability and material recovery now scale linearly with every Crafting level, up to the configured `level_99` values.

*   The previous fixed progression tiers at levels 25, 50, and 75 are no longer used.

Crafted items are signed with the player's name and rank.

#### 🏅 Ranks & Progression

Progress through **10 unique ranks** as you master the art of Rune Infusion.

| Rank              | Level Range |
| ----------------- | ----------- |
| Rune Novice       | 1–10        |
| Rune Initiate     | 11–20       |
| Glyph Scribe      | 21–30       |
| Sigil Adept       | 31–40       |
| Spellweaver       | 41–50       |
| Rune Binder       | 51–60       |
| Arcane Infuser    | 61–70       |
| Master Runesmith  | 71–80       |
| Grand Runecaster  | 81–90       |
| Archmage of Runes | 91–99       |

### 🖥️ HUD & Interface

*   **Skills HUD:** Refreshed appearance with a cleaner design and the original yellow border removed.
*   **New Skill Overview GUI:**
    *   Replaces the previous skill information display in the multiplayer TAB list.
    *   Open the dedicated interface using the **K key** by default.
    *   Displays all professions in an organized, interactive three-column layout.
    *   Shows individual skill levels, XP progress bars, and progression ranks.
    *   Select any skill to explore its detailed benefits, bonuses, abilities, and unlock requirements.
    *   Displays character progression information, including total skill levels, Ironman status, and Prestige.
    *   Automatically adapts to the player's selected language.
*   **Improved Visual Design:**
    *   Redesigned interface featuring dark panels and elegant golden borders.
    *   Individual skill cards with icons and progression indicators.
    *   Clear visual distinction between unlocked abilities and upcoming rewards.
    *   Consistent rank colors across all professions.
    *   Better organization of skill information for easier navigation.

![Skills HUD](https://media.forgecdn.net/attachments/2235/515/skill_hud-png.png)

#### 🏅 Profession Rank Titles

Choose an unlocked profession rank to display after your name in chat.

*   Open the **Profession Titles** menu with **U** by default. The key can be changed in Minecraft's Controls menu.
*   Browse professions and select any rank you have unlocked through that profession.
*   Your selection is saved. You can change or remove the title from the menu.
*   Profession names, rank titles, and menu labels are translated when a supported language is available.

![Profession Rank Titles menu](https://media.forgecdn.net/attachments/2190/569/tittle_menu-png.png)

#### ⚙️ Controls & Creative Tab

*   Added a dedicated SimpleSkills category in Minecraft's Controls menu for the mod's keybindings. They previously appeared under Misc.
*   Added a dedicated SimpleSkills creative tab containing Glowstone Shields, Rune items, and Rune Ore.
*   Rune Ore, Deepslate Rune Ore, Rune, and Rune Lore Ore are now listed only in the SimpleSkills creative tab, instead of the vanilla Natural Blocks and Ingredients tabs.

### ⚖️ Rebalanced Equipment Progression

The original equipment level requirements were adjusted to make progression more accessible and rewarding.

During playtesting with a small group of 3–4 players, I noticed that the original requirements made progression feel too slow, especially when unlocking Iron and Diamond equipment. This could discourage players before they reached the higher skill levels.

To address this, equipment requirements were rebalanced to provide a smoother progression curve while keeping skill levels meaningful.

#### Tool Requirements

Each tool is unlocked through its corresponding skill:

| Material  | Required Skill Level |
| --------- | -------------------- |
| Wood      | 0                    |
| Gold      | 5                    |
| Stone     | 10                   |
| Copper    | 15                   |
| Iron      | 25                   |
| Diamond   | 30                   |
| Netherite | 35                   |

*   Pickaxes use Mining.
*   Axes use Woodcutting.
*   Shovels use Excavating.
*   Hoes use Farming.

#### Armor Requirements

| Armor         | Required Defense Level |
| ------------- | ---------------------- |
| Leather       | 0                      |
| Gold          | 0                      |
| Copper        | 5                      |
| Turtle Helmet | 15                     |
| Chainmail     | 15                     |
| Iron          | 20                     |
| Diamond       | 25                     |
| Netherite     | 30                     |

#### Additional Equipment Requirements

| Equipment | Required Skill | Level |
| --------- | -------------- | ----- |
| Shield    | Defense        | 5     |
| Mace      | Slaying        | 35    |
| Crossbow  | Ranged         | 10    |
| Bow       | Ranged         | 0     |
| Trident   | Ranged         | 30    |
| Elytra    | Prayer         | 25    |

*   Requirements are displayed in item lore.
*   Equipment requirements can be customized in the `tool_requirements.json` and `armor_requirements.json` files inside the SimpleSkills configuration folder.
*   You can change these values to match your server's preferred progression balance.

***

#### 🌐 Languages

The mod uses each player's Minecraft language for translated interface text. Available translations include:

*   Arabic (`ar_sa`)
*   English (`en_us`)
*   Spanish (Spain, `es_es`)
*   Spanish (Mexico, `es_mx`)
*   French (`fr_fr`)
*   Portuguese (Brazil, `pt_br`)

English (`en_us`) is used when a translation is unavailable. The TAB skill screen and Profession Titles menu use the player's language where possible.

## 📜 Features from the Original SimpleSkills Mod

_The features in this section belong to the original SimpleSkills project. Full credit goes to its creator, obyekt._

SimpleSkills is a **server-side Fabric mod** that turns Minecraft into an RPG with 15 skills, equipment unlocks, leaderboards, and progression up to level 99.

In multiplayer, players do not need to install the mod on their clients. For singleplayer, install it on the client.

### ⭐ Original Features

*   **15 Skills:** Each with its own progression and benefits.
*   **Gear Unlocks:** Equipment such as Diamond and Netherite is restricted by skill level.
*   **Ironman Mode:** Players lose items and XP on death, have 50% reduced HP, and receive only 0.2× XP. Includes a red skull icon and server death announcement. Can be enforced for all players.
*   **Leaderboards:** Top 5 rankings for individual skills or total levels, including an Ironman-exclusive leaderboard. XP continues to be tracked after level 99.
*   **Prestige System:** Reach maximum level in all skills to reset progression and earn a Prestige counter next to your name.
*   **Natural Economy:** High-level players can offer services such as enchanting, cooking, and crafting.
*   **JSON Configuration:** Customize gameplay and reload changes using `/simpleskills reload`, without restarting the server.
*   **Vanilla+ Experience:** Simple, intuitive, and unobtrusive gameplay.

### 🛠️ The 15 Skills

| Skill       | Description                                                                                                       |
| ----------- | ----------------------------------------------------------------------------------------------------------------- |
| Mining      | Break stone and ores to unlock better tools.                                                                      |
| Woodcutting | Chop trees.                                                                                                       |
| Excavating  | Dig dirt, sand, and gravel.                                                                                       |
| Farming     | Till, compost, shear, feed, breed animals, and harvest crops.                                                     |
| Fishing     | Fish faster and unlock better loot.                                                                               |
| Defense     | Take armor hits to unlock better equipment.                                                                       |
| Slaying     | Improve melee combat progression.                                                                                 |
| Ranged      | Use bows, crossbows, and tridents.                                                                                |
| Enchanting  | Unlock level-restricted enchantments at the anvil.                                                                |
| Alchemy     | Brew potions with extended durations.                                                                             |
| Smithing    | Repair and upgrade equipment.                                                                                     |
| Cooking     | Prepare meals that restore more hunger and saturation.                                                            |
| Crafting    | Create more durable tools and armor, with a chance to recover materials.                                          |
| Agility     | Run, jump, and swim faster.                                                                                       |
| Prayer      | Master Divine, Unholy, and Elementalist magic through an active spellcasting system with 35 unlockable abilities. |

### ⚒️ Original Skill Highlights

#### Mining, Excavating & Woodcutting

*   XP is calculated based on block hardness and the required tool.
*   Block XP overrides are configured through `block_mappings.json`.
*   Ores mined with Silk Touch grant no XP.

#### 🍖 Cooking

Hunger and saturation multipliers by tier:

| Tier        | Multiplier |
| ----------- | ---------- |
| Novice      | 0.875×     |
| Journeyman  | 1×         |
| Artisan     | 1.125×     |
| Expert      | 1.25×      |
| Grandmaster | 1.5×       |

Customizable XP tables encourage players to prepare a variety of foods, including Rabbit Stew, Golden Apple, and Pumpkin Pie.

#### 🧪 Alchemy

Potion duration multipliers:

| Tier        | Multiplier |
| ----------- | ---------- |
| Novice      | 1×         |
| Journeyman  | 1.25×      |
| Artisan     | 1.5×       |
| Expert      | 1.75×      |
| Grandmaster | 3×         |

The K menu now displays the current potion duration bonus and the next progression milestone. Existing Alchemy progression milestones at levels **25, 50, 75, and 99** remain unchanged.

#### 🔨 Smithing

Repair bonuses by tier:

| Tier        | Repair Bonus |
| ----------- | ------------ |
| Novice      | 25%          |
| Journeyman  | 35%          |
| Artisan     | 45%          |
| Expert      | 55%          |
| Grandmaster | 100%         |

*   Anvils do not take damage when repairing items.
*   Diamond-to-Netherite upgrades grant additional durability bonuses: 0%, 5%, 7.5%, 10%, and 20% by tier.
*   Smithing bonuses stack with Crafting bonuses.

***

## 💻 Commands

### Players

| Command                                                                                                                                                     | Description                                                   |
| ----------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------- |
| <code>/simpleskills togglehud</code>                                                                                                                        | Toggle the skills HUD.                                        |
| <code>/simpleskills ironman enable</code>                                                                                                                   | Enable Ironman mode.                                          |
| <code>/simpleskills reset</code>                                                                                                                            | Reset your skills.                                            |
| <code>/simpleskills leaderboard &amp;amp;amp;amp;amp;lt;skill\\\\\\|total&amp;amp;amp;amp;amp;gt;</code>                                                    | View the regular leaderboard.                                 |
| <code>/simpleskills leaderboardironman &amp;amp;amp;amp;amp;lt;skill\\\\\\|total&amp;amp;amp;amp;amp;gt;</code>                                             | View the Ironman leaderboard.                                 |
| <code>/simpleskills query &amp;amp;amp;amp;amp;lt;username&amp;amp;amp;amp;amp;gt; &amp;amp;amp;amp;amp;lt;skill\\\\\\|total&amp;amp;amp;amp;amp;gt;</code> | Query a player's skill progression.                           |
| <code>/simpleskills fishing debug</code>                                                                                                                    | Toggle detailed fishing minigame diagnostics for your player. |

### Administrators

| Command                                                                                                                                                                                                  | Description                   |
| -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------- |
| <code>/simpleskills reload</code>                                                                                                                                                                        | Reload configuration files.   |
| <code>/simpleskills reset &amp;amp;amp;amp;amp;lt;username&amp;amp;amp;amp;amp;gt;</code>                                                                                                                | Reset a player's progression. |
| <code>/simpleskills addxp &amp;amp;amp;amp;amp;lt;username&amp;amp;amp;amp;amp;gt; &amp;amp;amp;amp;amp;lt;skill&amp;amp;amp;amp;amp;gt; &amp;amp;amp;amp;amp;lt;amount&amp;amp;amp;amp;amp;gt;</code>   | Add XP to a player's skill.   |
| <code>/simpleskills setlevel &amp;amp;amp;amp;amp;lt;username&amp;amp;amp;amp;amp;gt; &amp;amp;amp;amp;amp;lt;skill&amp;amp;amp;amp;amp;gt; &amp;amp;amp;amp;amp;lt;level&amp;amp;amp;amp;amp;gt;</code> | Set a player's skill level.   |

***

## ⚙️ Configuration

Configuration files are located in:

```
server_root/config/simpleskills
```

Customize XP progression, unlock requirements, loot tables, Prayer abilities and progression, and Ironman difficulty.

Apply configuration changes without restarting the server:

```
/simpleskills reload
```

***

## 🚀 Installation

1.  Install **Fabric Loader** and **Fabric API** for the supported Minecraft version.
2.  Download the SimpleSkills Enhanced JAR.
3.  Place the JAR in your server's `mods` folder.
4.  For singleplayer, place the JAR in your client's `mods` folder.
5.  **Optional:** Install [ColorLight](https://modrinth.com/project/colorlight) in the client `mods` folder to enable colored lighting for the Crimson Crystals and Abyssal Brazier.
6.  Customize the configuration files if desired.
7.  Start Minecraft and enjoy your RPG progression!

### Development Environment

| Component     | Version      |
| ------------- | ------------ |
| Minecraft     | 26.3         |
| Java          | 25.0.1       |
| Fabric Loader | 0.20.1       |
| Fabric API    | 0.165.2+26.3 |
| Fabric Loom   | 1.17.21      |

***

## ❤️ Credits

### Original SimpleSkills

Created and maintained by **obyekt**.

The original concept, codebase, skill system, and original features belong to the original author.

*   [Modrinth — SimpleSkills](https://modrinth.com/mod/simpleskills)
*   [GitHub — Original SimpleSkills](https://github.com/obujekuto/simpleskills)
*   [Buy Me a Coffee — obujekuto](https://www.buymeacoffee.com/obujekuto)

### SimpleSkills Enhanced

**Fork developed by Whandger.**

This fork introduces additional features and improvements, including:

*   Mining, Woodcutting, and Excavating gathering bonuses.
*   Vein Mining and Tree Feller.
*   Sand Investigation, Excavating ranks, and loot progression.
*   Real-Time Fishing Minigame and Fishing Ecosystem.
*   Individual fish weight and length attributes.
*   Size- and weight-based fishing difficulty and XP.
*   Slaying, Ranged, and Defense improvements.
*   Farming perks: Harvest Bonus, Animal Loot Bonus, Bone Meal Mastery, and Auto Plant.
*   Glint Styles and Rune Lore Ore.
*   Glowstone Shields, custom 3D shield models, and shield Glint Styles.
*   Crafting Overhaul: equipment rarities, Transcendent abilities, Celestial Altar, and Ore Grinder.
*   Rebalanced equipment progression.
*   HUD and TAB interface enhancements.
*   Supporting technical implementations and compatibility improvements.

_Built upon the original SimpleSkills project with respect for its creator and the community._