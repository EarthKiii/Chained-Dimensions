# Chained Dimensions

**Every dimension mod you install becomes one step of a single journey.**

The Overworld, the Nether and the End stay exactly as they are. Beyond the End, every other dimension in your pack is lined up into one chain, and each world seed lines them up differently. To reach the next dimension, you craft its key from what the current one hides, then build a portal from one of its blocks.

Chained Dimensions has no list of supported mods. It reads each dimension's creatures, loot tables and terrain from the game itself, so it works with whatever you install.

## How it works

- **The chain.** After the End, the dimensions follow one another in an order drawn from the world seed. The same seed gives the same chain. The last dimension leads nowhere.
- **Keys.** Each key is crafted from two items of the current dimension's own mod: a creature drop (boss loot, or a mob drop of about 3% or less) and a rare chest item (found in about 3% of its chests). A dimension with no creatures (or no chests) makes its key from two items of the other kind. A dimension where no key can be made at all (fewer than two items, or no block to build a frame from) is left out of the chain, and its own ways in keep working. The key takes on the colours of both and is named after its dimension, like *End Key*. Its tooltip names the dimension it opens once you have been to the key's own dimension; until then it reads *???*, so a list of keys doesn't give the chain away.
- **Keys are swords too.** A key fights like a netherite sword, plus 1.5 attack damage and 0.2 attack speed for each step along the chain: the End's key is the weakest, the last one the strongest. It takes sword enchantments and survives lava, but it is fragile: like a golden sword it has 32 durability, and each hit, each portal lit and each chest opened uses 1. Netherite ingots repair it.
- **Master Key.** A creative-only key, with no recipe, for building and testing. It lights any of the chain's portals, in any dimension: in a frame, it opens the way whose frame block was used, preferring the portals that start or end in the current dimension. It opens every Dimensional Chest, fights like the End's key, and never wears out.
- **Portals.** Build a frame from the dimension's chosen block, the way you would a Nether portal, and use the key inside it. The portal shimmers in the key's two colours and works both ways. The portal on the other side matches yours in size, and stands on the nearest open ground under the sky (in a dimension with a roof, like the Nether, in the open space nearest to where you came from). If one side gets broken, going through the other side repairs and relights it where it stood.
- **Dimensional Chests.** Every chained dimension that has a key hides locked chests, about one per 8×8 chunks, on the surface or in caves, laid out differently in each dimension. They are structures, so `/locate structure chained_dimensions:dimensional_chest` finds them. Only that dimension's key opens them, and a chest can't be broken or blown up while locked. Opening it fills it with that dimension's best loot: 2 to 3 rare creature drops and 2 to 3 rare chest items, picked from the same candidates as the key's ingredients, but never the key's two ingredients themselves. Its trim and latch take the key's creature colour, the rest its loot colour. Chests appear only in chunks generated after the mod is installed. A datapack can change how many there are: the structure set `chained_dimensions:dimensional_chests` offers a candidate chunk in every 4×4, and the structure's `chance` (0.25) is the share of them each dimension keeps.
- **No shortcuts.** Other mods' portals into chained dimensions are sealed and won't light. Whatever you spend trying is given back.
- **The Dimensional Atlas.** Every player gets one on joining. It shows the chain, each key's recipe with drop chances and where to look, and each portal's frame. Dimensions are revealed as you reach them.
- **Advancements.** The *Dimensional Chain* tab follows your progress through your world's chain.
- **JEI and EMI.** When either is installed, it shows key recipes and portal info.

## Compatibility

- **Immersive Portals:** Chained Dimensions's own portals become see-through. You can look into the next dimension through the frame and walk across with no loading screen. Lighting a frame builds its twin on the other side right away, at the same size, so the view lines up. Breaking either frame turns the other one back into a normal portal, until the broken side is lit again or repaired. Its own see-through portals keep working everywhere outside the chain. Any of them leading into a chained dimension (made with commands, datapacks or Dimension Stack) won't let anything through, so Chained Dimensions's portals stay the only way in.

## Configuration

`config/chained_dimensions-common.toml`:

| Option | Default | What it does |
|---|---|---|
| `dimensionBlacklist` | empty | Dimensions left out of the chain. Their portals keep working. |
| `revealChain` | false | Show the whole chain from the start: in the Atlas, the advancements, and every key's name. |
| `lightAnywhere` | false | Let a key light its portal in any dimension. |
| `sealForeignPortals` | true | Seal other mods' portals into chained dimensions. |
| `extraSealedPortals` | empty | More portal blocks or entities to seal. |
| `rareChance` | 0.03 | How rare an item must be to count as rare loot or a rare drop. |
| `fixedMaterials` | false | Always use the first candidate instead of a seeded draw. |
| `seeThroughPortals` | true | With Immersive Portals installed, make chain portals see-through. |
| `creativeBypass` | true | Let players in creative or spectator mode enter chained dimensions with commands (`/tp`, `/execute in`). |
| `giveGuideOnJoin` | true | Give each player an Atlas on their first join. |

The candidate materials of each dimension are written to `config/chained_dimensions/dimensions.json` the first time it is detected. Edit that file to change them, or remove a dimension's entry to detect it again. When a mod adds several dimensions (like Ad Astra's planets), each one gets the chest loot and blocks named after it, so they don't all share the same candidates.

## Commands

All commands need operator permission (level 2).

- `/chained_dimensions chain`: show this world's chain and materials, and the dimensions left out of it.
- `/chained_dimensions reload`: reload the candidates from `dimensions.json`.
- `/chained_dimensions reroll`: draw this world's materials again.
- `/chained_dimensions key <dimension>`: give the key that leads out of a dimension.
- `/chained_dimensions chest`: place a locked Dimensional Chest where you stand.

## Requirements

Minecraft 1.21.1 and NeoForge 21.1.268 or later. Install it on both the server and the clients.

## Building

```
gradlew build              # jar in build/libs
gradlew runGameTestServer  # in-game tests
```

## Releasing

1. Set `mod_version` in `gradle.properties` (for example `0.2.0`) and commit.
2. Tag that commit with the same version and push the tag:

   ```
   git tag v0.2.0
   git push origin v0.2.0
   ```

GitHub Actions builds the jar, runs the game tests and publishes a release with the jar attached. A tag with a suffix, like `v0.2.0-beta.1`, makes a pre-release.

## License

Chained Dimensions is licensed under the [GNU Lesser General Public License v3.0](COPYING.LESSER), which builds on the [GNU General Public License v3.0](COPYING). You can use it in modpacks, build mods on top of it, and redistribute it. If you publish a modified version of Chained Dimensions itself, keep it under the LGPL, publish its source, and credit the original.
