# MCA: Reputation documentation

## For players

Read these roughly in order the first time; each page stands on its own afterwards.

| Page | What it covers |
|---|---|
| [Getting Started](GETTING_STARTED.md) | Installing on 1.20.1 Forge / 1.21.1 NeoForge / 26.2 Fabric, controls, Standing screen overview, and first 10 minutes |
| [Standing & Deeds](STANDING_AND_DEEDS.md) | Village tiers, titles, automatic deeds, witnesses, deterministic rumour spread, amends, decay, and pruning |
| [Profiles & Opinions](PROFILES_AND_OPINIONS.md) | Recognition ladder, social facets, repeat-credit anti-grind schedules, per-villager opinion, personality & family boundaries |
| [FAQ & Troubleshooting](FAQ.md) | Common gameplay, migration, capacity, compatibility, and cross-port troubleshooting answers plus bug-report checklist |

## For server owners and pack makers

| Page | What it covers |
|---|---|
| [Compatibility & Ports](COMPATIBILITY.md) | MCA Reborn multi-root binding, Quests / Conversations / Crime / Kingdoms / Corpses / Mob Compatibility / Runic Skills / Townstead 0.8.x bridges, and 1.21.1 / Fabric port notes |
| [Commands](COMMANDS.md) | Complete `/mcareputation` (`/mcarep`) syntax, permissions, and every `debug` command |
| [Configuration](CONFIGURATION.md) | Every option, default, range, and disabled behaviour in `mcareputation-common.toml` and `mcareputation-client.toml` |
| [Pack Authors & API](PACK_AUTHORS.md) | Datapack schemas with complete inline JSON examples, loot conditions, advancement triggers, world migration, and developer Java API summary |

## Technical reference

| File | What it covers |
|---|---|
| [Townstead Integration & Diagnostics](TOWNSTEAD.md) | Townstead 0.8.x contract, deed presentation, political standing formula, rebirth policy, and `/mcarep debug townstead` |
| [MCA add-on family matrix](FAMILY_COMPATIBILITY.md) | Family-wide load-order rules, probe fleet versions, and verified companion test tuples |
| [Java API Reference](../API.md) | Full server-authoritative Java API, Forge events, standing journal, and dedupe contracts |
| [Datapack Reference](../DATAPACK.md) | Full schema specifications and validation rules |
| [Config Reference](../CONFIG.md) | Repository root copy of config tables |
| [Migration Guide](../MIGRATION.md) | Format 1 → 2 → 3 → 4 upgrades, legacy Quests import, and rollback procedures |
