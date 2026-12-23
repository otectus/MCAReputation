# Getting Started

**MCA: Reputation** (`mcareputation`) adds per-player, per-village civic memory to [Minecraft Comes Alive: Reborn](https://modrinth.com/mod/minecraft-comes-alive-reborn). While MCA hearts measure how one villager personally feels about you, standing tracks what the **village** remembers you doing, who saw or heard about it, and what you are known for.

Everything is server-authoritative with zero per-tick world scans, no AI text generation, and no external network calls.

---

## Requirements

Drop the mod jar into `mods/` alongside **MCA Reborn** on both the client and the server. No extra setup, world preset, or datapack is required.

| Version | Loader | Mod Version | Java | Required Dependencies | Client / Server |
|---|---|---|---|---|---|
| **1.20.1** | Forge `47.4.10+` (`[47,)`) | `0.7.3` | Java 17 | MCA Reborn `7.6 – 7.7` (`[7.6,8)`) | Required on both |
| **1.21.1** | NeoForge `21.1.249+` (`[21.1.249,21.2)`) | `0.7.3` | Java 21 | MCA Reborn `7.7 – 7.8` (`[7.7,8)`) | Required on both |
| **26.2** *(in-repo Fabric port)* | Fabric Loader `>=0.19.5` | `0.5.0` | Java 25 | Fabric API, Forge Config API Port `>=26.2.1`, MCA Reborn `>=8.1.11` | Required on both |

- **Architectury API is not required by MCA: Reputation** on 1.20.1 Forge or 1.21.1 NeoForge. Only install Architectury if your chosen MCA Reborn 7.6 build asks for it; MCA 7.7+ does not.
- **Languages included:** English (`en_us`), Spanish (`es_es`), and Simplified Chinese (`zh_cn`).
- **One jar across MCA 7.6 and 7.7+ (1.20.1):** MCA renamed its Java package from `net.mca` to `net.conczin.mca` in 7.7.1. MCA: Reputation resolves MCA by name at startup so the same jar supports both generations.
- **Port differences at a glance:** 1.21.1 NeoForge matches 1.20.1 Forge feature-for-feature (including public profiles, the standing journal, and the Townstead 0.8.x adapter). Fabric 26.2 carries the 0.5.0 core feature set without profiles, the standing journal, or Townstead support yet. See [Compatibility & Ports](COMPATIBILITY.md) for the full port breakdown.

### Optional companion mods

| Mod | Side | What installing it adds |
|---|---|---|
| **MCA: Quests** | Both | Quests, village projects, and situations record named deeds; the Quest Journal links directly to the Standing screen; restitution quests can settle past wrongs |
| **MCA: Conversations** | Both | Villagers gossip about your deeds in their own personality's voice, standing tints trust and respect checks (`±8`), and you can ask villagers what people think of you or apologise publicly |
| **MCA: Crime** | Both | Coordinates villager-harm detection so the same punch is never charged twice, and supports lawful-combat exemptions |
| **MCA: Kingdoms** | Both | Synchronises local village standing changes with faction standing through the durable standing journal (1.20.1 Forge) |
| **MCA: Corpses** | Both | Records `mcacorpses:corpse_looted` and `mcacorpses:villager_revived` deeds with conditional fallback social profiles (`0.6.5+`) |
| **MCA: Mob Compatibility** | Both | Excludes hostile `mcamobcompat_hostile` raiders and resolves `mcamobcompat:proxy` guard/recruit links for rescue deeds (`0.6.5+`) |
| **Runic Skills** | Both | Optional load ordering (`BEFORE`) and pinned `CommunityResolver` / tier-event API contracts (`0.6.5+`) |
| **Townstead** (`[0.7.5,0.9)`) | Both | Townstead 0.8.x submits building, upgrade, and village-spirit deeds rendered as readable sentences; Townstead Chronicles narrates Reputation incidents (1.20.1 Forge) |

---

## Controls & Interface

### Opening the Standing screen

- **Standing button on MCA villagers:** Right-click any MCA villager to open MCA's interaction screen, then click the **Standing** button.
  - By default (since `0.6.3`), the button sits in the **bottom-left** corner (`BOTTOM_LEFT`) so MCA's top-left villager info does not cover it.
  - Change `reputationButtonCorner` (`TOP_LEFT`, `TOP_RIGHT`, `BOTTOM_LEFT`, `BOTTOM_RIGHT`) or toggle `showReputationButton` in `config/mcareputation-client.toml`.
- **Open Standing keybind:** Registered under **Controls → Key Binds → MCA: Reputation** as **Open Standing**. It starts **unbound by default** to avoid key conflicts in modpacks; bind any key if you want to check your standing away from a villager.
- **MCA: Quests Journal:** Click **[View Deeds]** in the Journal to open the Standing screen directly to that village.
- **Commands:** Any player can check standing in chat with `/mcareputation get` (or `/mcarep get`), `/mcareputation list`, and `/mcareputation history`. See [Commands](COMMANDS.md).

> [!NOTE]
> When using **Townstead**, Townstead's custom dialogue screen does not show the **Standing** button because replacing or injecting into that screen risks breaking dialogue state. Use the **Open Standing** keybind or `/mcareputation get here` instead.

### Reading the Standing screen

![Village Standing dialog showing Chillmire Friend (95) rank, tier progress bar, and advancement toast](/screenshots/docs/mca-reputation/community-standing-screen.webp "Track exact village tier thresholds and notable community deeds through the Standing window.")

1. **Header:** Shows the village name (and dimension if outside the Overworld), your current tier and score, a one-line description of what that tier means, a progress bar toward the next tier, and any village or global titles you hold.
2. **Villager Opinion (when opened from a villager):** Displays what *that specific villager* personally thinks of you and how they know — *from what you did to them*, *from what they saw themselves*, *from what they have heard*, or *having heard nothing at all*.
3. **Public Profile lines (0.6.0+):** Shows how widely known you are in that village (`Known here: ...`) and up to three dominant traits (`Known for: ...`), plus what the villager in front of you knows you for. Click **Details** in the footer to expand up to 8 traits and their supporting/opposing deed counts.
4. **Deeds Ledger ("What they remember"):** Scrollable list of recorded deeds with coarse age (*today*, *yesterday*, *a few days ago*, *a while ago*), audience (*known only to those it involved*, *seen by those who were there*, *known to the whole village*), settlement status, current vs. original score contribution, and *remembered* (pinned) markers.
5. **Footer Navigation:** Arrow buttons cycle through villages where you have a record. If you have standing in more than 64 villages, page arrows step through 64-village pages while showing your total count.

### Optional HUD & Server Surfaces

Server owners can enable two always-on standing displays in `[visibility]` (`config/mcareputation-common.toml`), both **off by default**:

- **Scoreboard objective (`enableScoreboardObjective`):** Maintains a `dummy` scoreboard objective (`mcareputation` by default) holding each online player's standing with their current village.
- **Tab-list suffix (`enableTabListTier`):** Appends `[Tier]` after each player's name in the player list.

---

## First 10 Minutes Walkthrough

![Village Standing dossier accessed from the Conversations social journal displaying reputation tiers](/screenshots/docs/mca-reputation/social-journal-standing-view.webp "Standing overview integrated directly inside MCA: Conversations showing village trust and history.")

1. **Locate an MCA village:** Walk into an MCA village and open MCA's interaction menu on any villager. Click **Standing** in the bottom-left corner. Since you have not acted publicly here yet, you begin as **Stranger** (`0`) and **Unknown** (`0`).
2. **Watch how witnesses work:** Public physical deeds depend on nearby villagers with line of sight. Try defending a villager under attack by a zombie or skeleton — killing a hostile mob targeting or recently striking an MCA villager records **Saved \<Villager\>** (`+6` standing) for anyone watching.
3. **See rumour spread:** Only villagers who witnessed the rescue know immediately. Over the next quarter-day to two in-game days (`6,000`–`48,000` ticks by default), other residents of the same village learn about it gradually. Walk up to a villager across town right after a witnessed deed and open **Standing** from them to see the difference between a witness and someone who has not heard yet.
4. **Earn your first tier rise:** Cure a zombie villager near a village (`+15`), help repel a raid (`+20`), or complete quests and village projects (with MCA: Quests installed). Crossing from **Stranger** (`0`) to **Acquaintance** (`25+`) triggers your first milestone toast and updates your progress bar toward **Friend** (`75`).
5. **Expand your public profile:** After two or more qualifying deeds (or one major deed like repelling a raid), click **Details** at the bottom of the Standing screen to inspect how the village sees your traits (**Brave**, **Kind**, **Dependable**, **Generous**, **Merciful**, etc.) and how many deeds back each label.
6. **Check commands and preferences:** Run `/mcareputation get here` in chat for a quick summary, or open `config/mcareputation-client.toml` if you prefer hiding exact numbers (`showExactScore = false`) for an immersion-first experience.

---

## Next Steps

- Learn every tier, automatic deed, witness rule, decay curve, and amends path in [Standing & Deeds](STANDING_AND_DEEDS.md).
- Explore Recognition ladders, the seven social facets, anti-grind credit schedules, and personality modifiers in [Profiles & Opinions](PROFILES_AND_OPINIONS.md).
- Review companion mods and version differences in [Compatibility & Ports](COMPATIBILITY.md).
