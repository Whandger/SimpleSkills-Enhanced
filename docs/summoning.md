# Summoning — Shadow Extraction

Summoning replaces Alchemy in the profession list (same slot in the K grid, counts toward total level,
max level 99, same XP curve). Every number below lives in `config/simpleskills/summoning.json`
(`SummoningConfig`); every formula lives in `SummoningBalance`.

## Flow

1. A player (or their shadow) kills any `Mob` → the server rolls the **Aura Drop Chance**.
2. A **Shadow Aura** entity (silhouette of the creature over a rune circle) appears for 300 s
   (600 s from level 75). Only the killer can use it (`aura_owner_only`).
3. Right-click → **Extraction screen**: 3 attempts, each rolled on the server against the chance shown.
4. Success → absorption cinematic → "SHADOW EXTRACTED!" banner → the shadow is added to the
   **Shadow Grimoire**. A duplicate always raises the shadow's rank (max 10) and gives 35 % of the XP instead;
   when the copy is stronger (higher natural level, or the same level and higher Power) its health, attack, rarity
   and level replace the stored ones together. The extraction screen says beforehand which of the two happens.
5. Equip a shadow in the Grimoire and summon it with Z. Z again dismisses it, or, when the shadow is
   more than 8 blocks away (`recall_distance`), recalls it to you instead.

## Screens and keys

- **G** opens the Shadow Grimoire (its own key, not a tab of the K menu; the K menu only shows a hint
  with the bound key). Tabs: Collection, Upgrades (milestones), Summon Stats. The expand icon in the
  top-left corner enlarges the book up to 2x; the choice is kept until the game closes.
- Collection cards: rank star, shadow level, 3D creature, name and tier colour; the equipped card glows
  purple with an EQUIPPED badge. Uncollected creatures show "???" with their recommended level, in red
  while it is above your level. Double-click a card to equip it.
- The right panel previews the selected shadow on a magic circle (drag to rotate, arrows or ← → to
  browse), shows HP | DMG | SPD, the summon and equip buttons, and the five appearance styles.
- **Extraction screen**: chance with bar, attempts 1/3 with orbs, the creature on a rune pedestal,
  target data (health, attack, rarity, shadow level, extraction difficulty) and the parchment list of
  every chance modifier. Enter or Space extracts, Esc cancels.
- **HUD** (bottom-left): portrait, HP %, and the bound Z key; "Reforming: N s" during the cooldown; a
  moisture bar and "Drying out!" for a fish shadow on land.
- In the world, auras show "SHADOW AURA" and "Tier Shadow X (Level N)"; summons show "Owner: name"
  and "Shadow X [Lvl N]" under a crest.

## Shadow level and recommended level

```
shadow level      = clamp(mobLevel + rank, 1, 99)     // mobLevel = natural level of the creature (1 if none)
                                                      // rank = duplicates absorbed
creature level    = round(1.5 * sqrt(power)), shown for creatures without a natural level
recommended level = lowest Summoning level whose first-attempt chance >= 40 %
                    (`recommended_extraction_chance`; 99 if never reached)
```

## Mob Power Score

```
attack     = ATTACK_DAMAGE attribute (Enemy without one: 4; bosses at least 10)
power      = maxHealth * 1 + attack * 4 + (boss ? 150 : elite ? 50 : 0)
difficulty = power / (power + 100)                  // 0..1
elite      = #simpleskills:summoning/elites  or  maxHealth >= 150
boss       = #simpleskills:summoning/bosses (includes #c:bosses)
tier       = boss → BOSS, elite → ELITE, power >= 200 → ELITE, >= 80 → RARE, >= 30 → UNCOMMON, else COMMON
```

Natural variants (World Danger scaling) keep their rolled rarity and level instead: maxHealth and attack are
the scaled values the creature really has, and creatures without an attack attribute use the 4-point
fallback scaled the same way. The boss attack minimum only feeds the score.

Natural variant stats (applied once at spawn; projectile, explosion and sonic boom damage scale live):

```
health = base * (1 + (level - 1) * 0.02) * rarity size (Common 1, Uncommon 1.2, Rare 1.4, Elite 1.6, Boss 1.8)
damage = base * (1 + (level - 1) * 0.025) * rarity damage (Common 1, Uncommon 1.25, Rare 1.5, Elite 1.85, Boss 2.3)
         // level 99 Common x3.45, level 99 Boss x7.9; mobs saved with the old curve are migrated on load
```

## Aura Drop Chance

```
chance = (0.06 + level * 0.001 - difficulty * 0.08 * difficultyMultiplier) * auraChanceMultiplier
chance *= max(0.05, 1 - (mobLevel - 1) * 0.004 * difficultyMultiplier)      // natural mob level
chance *= rarity: Common 1, Uncommon 0.85, Rare 0.70, Elite 0.55, Boss 0.40
chance *= 0.5   if the killer was a shadow
chance *= 0.25  if the victim came from a spawner / trial spawner
clamp to [0.005, 0.35]; bosses never below 0.15
```

## Extraction Chance (per attempt)

```
chance = 0.50 + level * 0.0045
       - difficulty * 0.55 * difficultyMultiplier
       - (mobLevel - 1) * 0.001 * difficultyMultiplier
       - rarity (Uncommon 0.02, Rare 0.05, Elite 0.10, Boss 0.15) * difficultyMultiplier
       - failedAttempts * (level >= 45 ? 0.08 : 0.05)
clamp to [0.03, 0.95]  (hard cap 0.99), rounded to 0.1 % — the rounded value is both shown and rolled
```

## XP

```
absorption  = 150 + 25 * power   (x2 for bosses)
duplicate   = 35 % of absorption
shadow hit  = 20 per point of health a shadow's hit actually removes (melee and Shadow Bolt),
              at most 1.5 x the victim's max health per creature (no farming healers)
shadow kill = max(4, 6 * victimPower) when the shadow lands the killing blow
both        = only for hostile (Enemy) victims or creatures fighting you or your shadow,
              x0.25 from spawners, decay after 3 kills of the same type in 120 s (-12 % per kill, floor 10 %)
```

Checked in game: a level 7 Shadow Wolf killing a 20 HP zombie gave +140, +141 and +99 for its three hits
and +192 for the kill (Mob Power 32 x 6).

## Summon stats

```
scale  = (1 + 0.03 * rank) * (level >= 99 ? 1.20 : 1)
health = h * scale     // h = max health of the creature that was killed (natural level and rarity included)
damage = a * scale * (level >= 85 ? 1.15 : 1)
         // a = its attack damage; creatures without one use 2, scaled by their natural level and rarity
speed  = max(0.28, originalSpeed * 1.15); armor = 0.1 * level
cooldown after death = max(15, 60 - 0.4 * level) s, halved from level 70; 2 s after a dismiss
follow: teleports to the owner beyond 20 blocks or when stuck for 3 s; Z recalls it beyond 8 blocks
```

## Aquatic shadows

Water creatures (spawn categories water creature, water ambient and underground water: fish, squid,
dolphins, glow squid...) plus anything in `#simpleskills:summoning/aquatic` (guardians, tadpoles...) swim
in water with their own movement and render in their swimming pose; axolotls are amphibious. On land they flop on their side and lose moisture:
15 s for fish (300 s for amphibious creatures such as axolotls), shown as a blue bar on the HUD. When it
runs out the shadow takes 10 % of its max health per second (at least 1) until it is back in water, so a
fish shadow left on land dies of dehydration and its normal cooldown starts.

## Milestones (all configurable)

| Level | Unlock |
|---|---|
| 1 | Shadow Extraction, Void appearance |
| 10 | Spectral appearance |
| 20 | Shadow regeneration (2 % max HP / s) |
| 25 | Crimson appearance |
| 30 | Shadow Bolt (ranged mobs, 75 % damage, 14 blocks) |
| 40 | Galactic appearance |
| 45 | Resonant Ritual (+8 % per failed attempt) |
| 50 | Soul Drain (10 % lifesteal) |
| 60 | Astral appearance |
| 70 | Swift Return (half cooldown) |
| 75 | Lingering Aura (auras last twice as long) |
| 85 | Sovereign Command (+15 % shadow damage) |
| 99 | Shadow Monarch (+20 % all shadow stats) |

## Anti-exploit rules

- Shadows never drop loot, XP or auras, and are never saved to the world (re-summon after relog).
- Shadows never target players, other shadows or the owner's pets; the owner cannot hurt their shadow.
- Rolls, rewards and the 3-attempt limit are server-side; a resolved aura is removed and not saved.
- Spawner-origin mobs get reduced aura chance and combat XP.

## Data tags

`data/simpleskills/tags/entity_type/summoning/`: `bosses`, `elites`, `flying`, `ranged`, `aquatic`, `excluded`.
Modded creatures work automatically; packs can add them to these tags to tune their class.

## Migration

Existing worlds get a `SUMMONING` row (level 1) per player and a `player_shadows` table. Old `ALCHEMY` rows are
kept in the database untouched (not converted, not deleted) and are ignored by totals and leaderboards.
An older `base_xp.json` without `SUMMONING` gets the default entry added and saved on the next start.
