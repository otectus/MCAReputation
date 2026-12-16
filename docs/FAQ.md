# FAQ & Troubleshooting

## Gameplay & Mechanics

**Why didn't attacking or killing a villager change my standing?**
Either no living MCA villager witnessed it (within `witnessRadius` `24` with unobstructed line of sight), or the damage fell below `minimumIncidentDamage` (`1.0`). Remember that in a murder (`villager_killed`), the dead victim does not count as a witness — a killing with no living bystander stays hidden with `0` penalty. Also check `/mcareputation debug authorities`: if **MCA: Crime** is installed, Crime may own villager harm detection.

**Why don't trades, gifts, chatting, or marrying a villager increase standing?**
By design. Trading, gifts, marriage, and conversation clicks belong to MCA Reborn's personal **hearts** system and are trivial to farm. Civic standing moves only through rescues, cures, raid victories, quests, village projects, situations, promises, amends, and authored datapack deeds.

**How do I see my standing when talking to a Townstead villager?**
Townstead replaces MCA's villager interaction screen with its own dialogue UI, which does not host the **Standing** button. Close the dialogue and press your **Open Standing** keybind (bind it in Controls), or run `/mcareputation get here`.

**Where is the Standing button on MCA's interaction screen? Something covers it.**
Since `0.6.3`, the button defaults to `BOTTOM_LEFT` so MCA's top-left villager info does not cover it. If you upgraded from an older config or another UI element overlaps it, edit `reputationButtonCorner` (`TOP_LEFT`, `TOP_RIGHT`, `BOTTOM_LEFT`, `BOTTOM_RIGHT`) in `config/mcareputation-client.toml`.

**Why does a villager say they've never heard of me when the village loves me?**
Each villager's personal opinion and profile view is filtered strictly by what *that* villager saw, experienced, or has heard through village rumour (`6,000`–`48,000` ticks after a witnessed deed). A newly spawned villager, a recent arrival, or someone across town who hasn't heard the rumour yet answers honestly that they have heard nothing.

**Why did saving a villager or curing a zombie villager give fewer profile points the third time?**
Public profiles apply datapack repeat-credit schedules over a 14-day (`336,000`-tick) window per village and per beneficiary so farming rescues or cures cannot inflate traits indefinitely. Run `/mcareputation debug credit <player> <community>` to inspect active schedules and windows. Negative deeds are never discounted.

**Why does the Standing screen say "Recognition history is incomplete"?**
Your world was upgraded from `0.5.x` or earlier (`PARTIAL_LEGACY` coverage). Pre-0.6.0 saves never recorded full social profile evidence, so MCA: Reputation honestly marks historical gaps instead of pretending *"nobody knows you"*. New deeds record complete evidence going forward.

**Can I remove MCA: Reputation from an existing world safely?**
Yes. `<world>/data/mcareputation.dat` (or `mcareputation/reputation.dat` on Fabric) stays safely untouched on disk. MCA: Quests falls back to its mirrored v2 standing store, and MCA: Conversations treats standing biases as `0`.

---

## Server, Admin & Modpack Troubleshooting

**My MCA: Quests standing reset or two players suddenly have different scores after installing MCA: Reputation.**
- Old MCA: Quests stored one shared village score for the whole server. Reputation migrates that score once per player as a non-decaying baseline — players must pass login eligibility (prior quest history, active quest, Quests stats/titles, or singleplayer) so brand-new players don't inherit someone else's fame. Run `/mcareputation migrate status <player>` or `/mcareputation migrate run <player>` (or `@a`) as an operator.
- Because standing is now per-player, two players' scores naturally diverge from there.

**A deed didn't record and nothing looks broken (`CAPACITY` refusal).**
Run `/mcareputation debug receipts <player> <community>`. Each village ledger holds up to `64` incidents (`maxIncidentsPerCommunity`), and the mod **never evicts** active contributing deeds, pinned deeds, live profile evidence, or recent negative deeds inside `receiptRetentionTicks`. Wait for older deeds to decay/age past the retention window, unpin non-essential deeds, or ensure `maxIncidentsPerCommunity` is at `64`.

**Why did my scoreboard objective not update?**
Both scoreboard and tab-list displays are **off by default**. Enable `enableScoreboardObjective = true` in `config/mcareputation-common.toml` and set a vanilla display slot (e.g., `/scoreboard objectives setdisplay sidebar mcareputation`). If another mod or operator already created an objective named `mcareputation` without this mod's marker, Reputation refuses to overwrite it and logs a warning once — change `scoreboardObjectiveName` to an unused name.

**Why do the MCA: Quests Journal and the Standing screen show different tier names when my score is negative?**
MCA: Quests' Journal currently derives tier labels from its legacy `mcaquests:default` ladder (which only defines rungs at `0+`), whereas the Standing screen uses Reputation's full 9-tier ladder (`-300` to `+300`). The underlying numeric score is identical.

**Why did standing revert after downgrading the mod?**
If you open a save created by format `4` (`0.6.1+`) with an older version (`0.6.0` or `0.5.x`), the store detects the newer format and latches **read-only** so it does not corrupt your file. Always restore a backup taken before upgrading when downgrading across save formats. Check `/mcareputation debug quarantine` for `loadedVersion` and `readOnly`.

**Why does my log say `Configuration file ... is not correct. Correcting` once on startup, or why did Jupiter mention a missing enum entry?**
- When upgrading from an older config missing newer keys (such as `coreAuthorityUndeclaredKinds` or `reputationButtonCorner`) or carrying an invalid type, Forge/NeoForge's TOML loader logs a normal one-time `"is not correct. Correcting"` notice while inserting missing defaults and keeping valid existing choices intact.
- Since **`0.6.6`**, `McaReputationConfig.canonicalizeEnumValues` (via `ReputationConfigLifecycle.canonicalizeEnums` on `ModConfigEvent.Loading`/`Reloading`) converts enum values in `[integration] coreAuthorityUndeclaredKinds` and `[display] reputationButtonCorner` to exact uppercase constant strings (e.g., `"ASSAULT_KILL_ONLY"`, `"TOP_RIGHT"`, `"BOTTOM_LEFT"`), eliminating **Jupiter** `"missing entry"` warnings on enum/case-variant settings.

**Why doesn't Townstead 0.8.x work on 1.21.1 NeoForge, or why are profiles missing on 26.2 Fabric?**
- **1.21.1 NeoForge:** Townstead `0.8.x` (`0.8.0`/`0.8.1`) is currently published for Forge 1.20.1 only; NeoForge's published Townstead `0.7.6` has no `api.v1`, so Reputation's Townstead adapter reports unsupported and remains inactive.
- **26.2 Fabric:** The Fabric `26.2` port is currently on the `0.5.0` feature baseline (core standing, deeds, witnesses, rumour, commands, datapacks, Quests/Conversations support) and does not yet ship `0.6.0` public profiles, `0.6.1` standing journal, `0.6.2` Townstead adapter, or `0.6.3` button corner config.

---

## Bug Report Checklist

When reporting an issue, please include:

1. Your **Minecraft version**, **loader & version** (Forge / NeoForge / Fabric), **MCA: Reputation version**, and **MCA Reborn version**.
2. Your `logs/latest.log` (especially the startup `[MCA: Reputation]` line showing which MCA package root and version were detected, and whether Townstead or companion bridges bound).
3. If standing or deeds look wrong in a world, run and paste the output of:
   - `/mcareputation debug standing <player> <community>`
   - `/mcareputation debug authorities` (if MCA: Crime is installed)
   - `/mcareputation debug townstead` (if Townstead is installed)
   - `/mcareputation debug quarantine` (if data failed to load or save)
   - `/mcareputation debug profile <player> <community>` (for trait/recognition issues)
