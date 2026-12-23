# Port parity ledger — MCA: Reputation, NeoForge 1.21.1

Every difference between this port and the Forge 1.20.1 tree at `../../MCAReputation`, and its status.
The family rule is that this tree mirrors every change made there; anything that does not is listed here
as **pending** (owed, not yet ported), **not ported** (a recorded decision), or a **loader adaptation**
(the same behaviour, built the way 1.21.1 and NeoForge require). Compiled from a file-level comparison
of both working trees on 2026-09-28; updated 2026-09-30 for the audit remediation below, and again
the same day when this branch took the rest of 0.6.1 (the standing journal); updated 2026-11-01 for 0.6.2
(Townstead 0.8.0 compatibility, first stage); updated 2026-12-05 for 0.6.3 / 0.6.4 / 0.6.5 parity; and
updated 2026-12-05 for 0.6.3 / 0.6.4 / 0.6.5 parity; updated 2026-12-13 for full 0.6.6 / 0.7.0
parity; and updated 2026-12-23 for 0.7.3 (0.7.1 / 0.7.2 and the MCA 7.7.6 / 7.8.5 compatibility audit fixes).

## Numbers

| | Forge 1.20.1 | This port |
|---|---|---|
| `mod_version` | 0.7.3 | 0.7.3 |
| Save format (`ReputationSavedData.FORMAT_VERSION`) | 4 (adds the standing journal) | 4, the same bytes |
| Network protocol (`ReputationNetwork.PROTOCOL_VERSION`) | `"5"` | `"6"` |
| API version (`getApiVersion()`) | 1 | 2 (every NeoForge sibling's Reputation bridge requires 2) |

This port stayed on its 0.6.0 line until 2026-09-30, on the reasoning that the standing journal's only
consumer, MCA: Kingdoms' faction layer (Ultima Kingdoms before its 0.1.1 rename), is Forge-only. The journal was then ported so that both
branches ship the same release; it costs nothing until a consumer registers.

## Forge 0.6.1 against this port

| Forge 0.6.1 change | Status here |
|---|---|
| Standing journal: `registerStandingConsumer`, `unregisterStandingConsumer`, `pollStandingChanges`, `ackStandingChanges`, `flushStandingChanges`, the records `CaptureResult`, `StandingAckResult`, `StandingConsumer`, `StandingDelivery`, `StandingDeliveryBatch`, `StandingEnvelope`, `StandingRegistration`, and `state/StandingOutbox`; its retention bound and `/mcareputation standing consumers` (2026-09-28) | Ported 2026-09-30. The eight records and `StandingOutbox` are byte-identical; `StandingOutboxTest` is identical but for `fromNamespaceAndPath` and the provider-neutral `saveDurably`/`savePayload` it calls. `standingJournalMaxEntries` is in `ConfigParityTest` and `CONFIG.md`; the nine command strings are in `en_us.json`. |
| `standingBaselines(server)` and `StandingBaseline` | Ported 2026-09-30. |
| `deliverStandingEffect(...)` | Ported 2026-09-30. |
| Save format 4 and the Forge `mcareputation-format-4-1.20.1.nbt` fixture | Ported 2026-09-30. The fixture is a byte-for-byte copy, SHA-256 pinned in `GoldenSavedDataCompatibilityTest`; `GoldenSavedDataTest` reproduces it byte for byte from this branch's serializer. |
| `CoreIncidentExemptions` and the `incident_exemptions_v1` capability | Ported. Nothing on NeoForge registers against it yet: the MCA: Crime port has no thief combat policy (see its `docs/PORT_PARITY.md`). |
| `enableCrimeIntegration` and `enableKingdomsIntegration` switches (the Kingdoms one also honours its pre-rename name, `enableUltimaKingdomsIntegration`, and both `mcakingdoms` and `ultima_kingdoms` sources) | Ported; the rename mirrored 2026-10-01. |
| A renamed journal consumer (`mcakingdoms:*`) adopts the cursor and captures of its `ultima_kingdoms:*` predecessor | Ported 2026-10-01 (`StandingOutbox`). |
| API jar read-model exports (`TitleScope`, `ReputationTiers`, `ReputationTierSet`, `ReputationTier`) | Ported. |
| The Standing button survives MCA's `InteractScreen` widget rebuilds | Ported (`client/ReputationClient`). |
| World file written to a temporary file, forced to disk and moved into place atomically (`state/DurableDataWriter`), the journal cursor advancing only after the write succeeds | Ported 2026-09-30 as a loader adaptation. NeoForge 1.21.1's inherited `SavedData.save` writes atomically but on an IO worker, marking the data clean before the write and only logging a failure, so `ReputationSavedData` overrides `save(File, HolderLookup.Provider)` to write synchronously through this branch's `DurableDataWriter` (NeoForge's `IOUtilities.writeNbtCompressed` plus Forge's best-effort directory force) and marks the journal durable after it returns. |
| Milestone titles for tiers crossed by one change are granted after the change is recorded, rather than inside the tier transition | Ported 2026-09-30. `TierOutcome` carries the milestone range and `publishStandingChange` grants it first, before mirrors and events, in Forge's order minus the journal append this branch does not have. |
| `McaReflectProbeTest` over the six-build MCA probe fleet | **Not ported**, by decision: this port keeps its own audited-member binding (`AUDITED_MEMBERS`, `McaBinaryAbiTest`). |

## Forge 0.6.2 against this port (Townstead 0.8.0, first stage)

Audited line by line against the Forge working tree on 2026-11-01, and locked there: `ForgeTreeParityTest`
compares the whole Townstead surface with `../../MCAReputation` after exactly the platform substitutions in
the second table, and fails on anything else. It skips in a clone of this branch alone.

### At parity

| Forge 0.6.2 item | Here | Locked by |
|---|---|---|
| `compat/townstead` (`TownsteadBridge`, `TownsteadBinding`, `NoopTownsteadBinding`, `TownsteadCapabilities`, `TownsteadCapability`, `TownsteadObservations`, `TownsteadVillage`, `TownsteadIntake`, `TownsteadDeedPresentation`) and `compat/townstead/v1` (`TownsteadV1Binding`, `TownsteadCommunityMapper`) | Identical after the substitutions below | `ForgeTreeParityTest.everyTownsteadAdapterClassMatchesForge` |
| `IncidentDisplay`, which applies the Townstead presentation rule to ledger lines and gossip | Identical | the same |
| `enableTownsteadIntegration`: key, default `true`, comment, accessor, test override | Identical | `theTownsteadSwitchMatchesForge`; `ConfigParityTest` (key set, every integration default) |
| The API gate: the `townstead` branch of `integrationEnabled` and all 16 `TownsteadIntake` calls, a refusal and a result in each of the eight gated writes (`record`, `deliver`, `recordSuperseding`, the four resolutions, `deliverProfiled`); `McaReputation.TOWNSTEAD_MOD_ID`; attach on server start and detach on stop | Identical | `theApiGateSendsTheSameWritesThroughTheIntakeTally`; `McaReputationApiTest` |
| `/mcareputation debug townstead`, its place in the tree and its permission | Identical but for the loader line | `theTownsteadDiagnosticMatchesForge`; `CommandTreeTest` |
| Locales: `en_us`, `es_es`, `zh_cn`, 310 keys each, the 28 Townstead strings included | Identical files. `es_es` and `zh_cn` were Forge-only until this audit | `everyLocaleMatchesForge`; `LocaleParityTest`; `LangParityTest` |
| Metadata: `townstead` optional, `BEFORE`, `${townstead_version_range}`, `BOTH` | The same entry in NeoForge's spelling | `theMetadataEntryMatchesForge`; `NeoForgeMetadataTest`; `OptionalClassloadTest` |
| Pins: `mod_version`, `townstead_source_commit`, `townstead_version_range`, the Townstead release in `townstead_version`, and the same set of `townstead_*` keys | The same values (see below for the per-loader ones) | `theSharedVersionsMatchForge` |
| Tests: `TownsteadBridgeTest`, `TownsteadDeedPresentationTest`, `TownsteadIntakeTest`, `TownsteadV1BindingTest`, `TownsteadBindingProbeTest`, and the Townstead cases in `OptionalClassloadTest`, `McaReputationApiTest`, `CommandTreeTest` | The same tests. The probe's published-artifact checks read `neoforge.mods.toml` or `mods.toml`, whichever the jar carries, on both branches | `theTownsteadTestsMatchForge` (the five classes) |
| Build: `verifyTownsteadApi` before `compileJava`, `extractTownsteadApi`, the `com/aetherianartificer/` guard in `checkJarContents` | The same tasks; the extraction is opt-in here (below) | `build` |
| Docs: `docs/TOWNSTEAD.md`, `CHANGELOG.md`, `CONFIG.md`, `API.md`, `DATAPACK.md`, `README.md`, `CURSEFORGE.md`, `PRODUCTION_TESTS.md` §8, `MODMAP.md`, `CLAUDE.md` | Mirrored, with the NeoForge facts stated | `theTownsteadDocumentKeepsForgesSections` (TOWNSTEAD.md's sections) |

### Different on purpose (platform)

| Item | Forge 1.20.1 | This port | Why |
|---|---|---|---|
| Spellings in shared code | `new ResourceLocation(...)`, `net.minecraftforge.fml.ModList`, `javax.annotation.Nullable`; in tests `LiteralContents` and a classpath lookup of the compiled classes | `ResourceLocation.fromNamespaceAndPath`, `net.neoforged.fml.ModList`, `org.jetbrains.annotations.Nullable`; `PlainTextContents`, `TestPaths` | 1.21 and NeoForge APIs; ModDevGradle runs tests from `build/minecraft-junit`. This is the complete list `ForgeTreeParityTest` tolerates |
| The diagnostic's loader line | `Forge … on Minecraft 1.20.1` | `NeoForge … on Minecraft 1.21.1` | It names the running loader |
| Metadata spelling | `mandatory=false` in `mods.toml` | `type="optional"` in `neoforge.mods.toml` | NeoForge's format |
| Reputation API generation reported | 1 | 2 | This branch's API version |
| The compile-only api.v1 jar | Extracted from the published jar, SHA-256 `518609f3…` | Built from source commit `c0c1634` (the checked-in variant is Townstead's 1.21.1-neoforge Stonecutter target), Java 21, against this classpath; SHA-256 `e748c3a5…`; the same 134 classes as the published Forge package | No NeoForge Townstead 0.8.0 is published to extract from |
| The published jar the probe and extraction read | Resolved from Modrinth (`maven.modrinth:townstead`) | Opt-in, `-PtownsteadPublishedJar=<jar>` | None is published. Resolving one automatically would fail the build the day it appears, before anyone has pinned its SHA-1 |
| Per-loader pins | `townstead_version=0.8.0+1.20.1`, `townstead_artifact_sha1=b64727e8…`, `townstead_mca_pin=7.7.1-beta.5+1.20.1` | `0.8.0+1.21.1`, empty, `7.7.37+1.21.1` (from Townstead's own gradle.properties at `c0c1634`) | Each loader's Townstead target |
| MCA verification | `McaReflectProbeTest` over `mca_probe_versions` (`7.6.20`..`7.7.6+1.20.1`) | `McaBinaryAbiTest` in MCA-hiding isolated classloaders over `mca_probe_versions` (`7.7.13`..`7.8.5+1.21.1`, pinned to `7.8.5+1.21.1` SHA-256 `78da449b…`) | Loader-specific MCA artifacts (`runtimeOnly` on both loaders) |
| How the tests load api.v1 | The vendored jar on the test classpath | `townsteadApiTestJar`, the vendored jar marked `FMLModType: GAMELIBRARY`, `testRuntimeOnly` | FML's game layer would otherwise reject its Minecraft types (a loader-constraint error), as MCA: Quests' port found |
| `/mcareputation debug integrations` | Ported 2026-12-23 (MR-010); prints API version, all 6 integration switches, and registered core-incident authorities | Lists API version, all 6 integration switches, and registered core-incident authorities | Full command parity across both loaders |
| Port-only tests | — | `ForgeTreeParityTest`, `LocaleParityTest`, and the Townstead cases in `ConfigParityTest` and `NeoForgeMetadataTest` | They lock this branch to Forge; Forge has nothing to lock against |
| Wording that names the loader | | `CONFIG.md`, `README.md`, `CURSEFORGE.md` and `docs/TOWNSTEAD.md` add that no NeoForge Townstead 0.8 is published | Accuracy |

### Cannot be validated at runtime here, and why

Townstead 0.8.0 is published for Forge 1.20.1 only: Modrinth's and CurseForge's newest NeoForge build is
0.7.6+1.21.1 (checked 2026-11-01). The MCA build Townstead 0.8.0 pins for NeoForge, 7.7.37+1.21.1, is on
neither Modrinth (newest 7.7.36) nor Conczin's maven (newest 7.7.36-beta.3); Townstead builds it from a local
snapshot jar. Until both exist, these are unverified on NeoForge and will stay so however the code changes:

1. the adapter binding a released NeoForge `api.v1`: its version and revision, the capability report, the
   five per-world subscriptions, and their behaviour across `/reload`, a restart and a second world;
2. that the source-built api.v1 jar matches the release's classes: today only the class set is known to
   match the published Forge package, not the bytes of a NeoForge release;
3. the adapter's linkage against a released NeoForge Townstead (resolution is checked against the
   source-built jar only);
4. Townstead's three incident definitions loading, and its deeds arriving, on NeoForge;
5. this branch against MCA 7.7.37: `McaReflect` is audited against 7.7.36-beta.3;
6. every player-connected gate (`PRODUCTION_TESTS.md` §8), which is open on Forge too.

When a NeoForge Townstead 0.8 is published: pin `townstead_artifact_sha1`, run `extractTownsteadApi
-PtownsteadPublishedJar=<jar>` and update `townstead_api_jar_sha256`, run the tests with the same property
(the published-artifact checks then run, and the MCA-pin check fails until `mca_version` is re-audited
against Townstead's pin), and run §8.

### Verified on this branch, 2026-11-01

The NeoForge counterpart of the tuple in the Forge repository's `docs/FAMILY_COMPATIBILITY.md`.

| Component | Version | Identity |
|---|---|---|
| NeoForge | 21.1.250 server (builds against 21.1.249) | |
| MCA Reborn | 7.7.36-beta.3+1.21.1 | SHA-256 `de4763d34a41cb84ffa392b87cdb23191beddda2323b56552a1a2fcd7c436fc3` (`mca_jar_sha256`) |
| Townstead | 0.7.6+1.21.1, the newest published for NeoForge; no `api.v1`, no bridge to this mod | Modrinth version `UeECuHLT`, SHA-1 `83f78e2f209ef0ad298ef726f55b5947f2a97a61` |
| Patchouli | 1.21.1-93 (Townstead 0.7.6 requires it) | SHA-1 `4339cc417a2f07c0266c24cba5e62b478cdb2f93` |
| MCA: Reputation | 0.6.2 (unreleased) | `build/libs/mcareputation-0.6.2.jar`, SHA-256 `535be9a1815f9f4748376f6949abc3ed9d047992eb4cef656d7f114451fbfccc` |

| Check | Result |
|---|---|
| `build` (`check`, `checkJarContents`, `verifyApiJar`, `verifyApiJarLinks`, `verifyApiJarLinkage`, `verifyTownsteadApi`) | passed; 997 tests, 0 failed, 3 skipped (the fixture regenerator, and the probe's two published-artifact checks, which need a published jar) |
| `ForgeTreeParityTest` against the Forge working tree | all 9 checks pass; a deliberately planted one-line divergence in `TownsteadIntake` failed it, then was reverted |
| The opt-in published path, with the Forge 0.8.0 jar as a stand-in | the probe fails because `townstead_artifact_sha1` is not pinned and the bytes are not the source build's; `extractTownsteadApi` refuses the unpinned jar; the vendored jar is untouched |
| Dedicated server: Reputation, MCA, Townstead 0.7.6, Patchouli | start line and `debug townstead`: unsupported, naming `com/aetherianartificer/townstead/api/v1/TownsteadApiV1`, API generation 2; `debug integrations` lists `townstead=true`; `validate`: 19 incident types; clean stop |
| The same world restarted with `enableTownsteadIntegration=false` | the start line says Townstead's deeds are refused; `debug integrations` shows `townstead=false` |
| Dedicated server: Reputation and MCA only | `debug townstead` reports Townstead not installed |
| Dedicated server: the NeoForge suite (Quests 1.8.2, Conversations 1.8.2, Crime 0.8.0 with GeckoLib 4.8.3, Mob Compatibility 0.3.0, all working-tree builds of 2026-11-01) with Townstead 0.7.6 | no mod-sorting cycle (Quests, Conversations and Crime declare `townstead` and `mcareputation` AFTER, Mob Compatibility neither, Reputation `townstead` BEFORE); Crime claims villager assault and killing; no Reputation warning |

### Found during the audit, outside 0.6.2

- `PRODUCTION_TESTS.md` never received the Forge branch's §7 (the 0.6.0 profile track); this branch's §8
  says so. Not ported here: it belongs to the 0.6.0 work, not this release.
- `/mcareputation debug integrations` had omitted `kingdoms` since the 0.6.1 rename; fixed with the
  `townstead` addition.

## Forge 0.6.3 / 0.6.4 / 0.6.5 against this port

| Forge change | Status here | Loader adaptations & verification |
|---|---|---|
| **0.6.3:** `display.reputationButtonCorner` (`BOTTOM_LEFT` default) | Ported | Shared `ReputationClient` & `McaScreenCompat` layout (`ClientConfig`), locked by `ConfigParityTest`. MCA `7.8.0-beta.1` ABI probed via `McaBinaryAbiTest`. |
| **0.6.4:** Live & cached MCA village name resolution (`CommunityResolver.readMetadata`, `ServiceContext.resolveMetadata`, `ReputationService`, `ReputationFeedback`, `McaReputationApi.gossipCandidate`, `ReputationNetwork`, `ReputationDeedEvents`, `ReputationCommand`, blank-name guard in `McaCompat`) | Ported | Uses `ResourceLocation.fromNamespaceAndPath` and `ReputationSavedData.loadPayload` in `CommunityNameResolutionTest`. |
| **0.6.5 Companion compat:** `enableCorpsesIntegration`, `CompanionFallbackProfiles`, `IncidentVisibility` `"public"` alias, `McaCompat` (`mcamobcompat_hostile`, `mcamobcompat:proxy`, social villager filters), `WitnessResolver`, `ReputationGameplayEvents` & `ReputationDeedEvents` `FakePlayer` filtering, `neoforge.mods.toml` optional `BEFORE` (`mcacorpses`, `mcamobcompat`, `runicskills`) | Ported | `neoforge.mods.toml` uses `type="optional"`; `API_VERSION = 2`; `debug integrations` also reports `corpses=`; locked by `OptionalClassloadTest`, `NeoForgeMetadataTest`, `ModpackCompatibilityTest`, and `ForgeTreeParityTest`. |
| **0.6.5 Bug fixes:** `CreditWindowTrackers.firstWindow`, `PlayerReputationRecord` global pre-consumption, `ReputationService` policy snapshots & role synonyms, `TitleService` / gameplay / command read-only guards, `ReputationFeedback` net tier tracking & milestone dedupe, `RequestPacing.dropDeferred` + `ClientReputationData` unsolicited snapshot clearing, `ReputationScreen` wheel/footer guards, `McaScreenCompat` collision-free button layout, `McaReputationMod.COMMUNITY_ARGUMENT` `DeferredHolder`, `ReputationCommand` `validate` + `debug authorities` `CoreIncidentExemptions`, `StandingOutbox.adoptRenamedConsumer` `pending == 0` guard | Ported | Preserves NeoForge `LivingDamageEvent.Post` + `getNewDamage()`, `ServerTickEvent.Post`, `org.jetbrains.annotations.Nullable`, `net.neoforged.bus.api.Event`, and unobfuscated `Screen.class.getDeclaredMethod("addRenderableWidget", GuiEventListener.class)`. Verified by `RepeatCreditSubjectResolutionTest`, `TitleReadOnlyTest`, `StandingButtonLayoutTest`, `McaReputationApiTest`, `FeedbackMergeTest`, `SnapshotIdentityTest`, `RequestThrottleTest`, `RequestPacingTest`, `StandingOutboxTest`. |
| Locales (`en_us`, `es_es`, `zh_cn`) and docs (`docs/*`, root `.md`, `DATAPACK.md`) | Synced | Locked by `ForgeTreeParityTest.everyLocaleMatchesForge`, `companionFallbackProfilesMatchesForge`, `companionConstantsAndOptionalDependenciesMatchForge`, `theTownsteadDocumentKeepsForgesSections`. |

### Verified on this branch, 2026-12-05 (0.6.5)

- **Main artifact:** `build/libs/mcareputation-0.6.5.jar` — SHA-256 `61f0308e09a44ded22bf1a65316c7722c630c156b92a6815165167f6ae2aa13e` (`413` entries verified by `:checkJarContents`, `META-INF/neoforge.mods.toml` confirms `version="0.6.5"` and all 9 optional `BEFORE` dependencies).
- **Compile-only API jar:** `build/libs/mcareputation-0.6.5-api.jar` — SHA-256 `1f06c801c351ebadd78c2ed706a22421f4d879e2c782df2ad7b9720c06f5e1ce` (`98` entries verified by `:verifyApiJar`; `:verifyApiJarLinkage` linked `29` 0.5.0 call sites; `:verifyApiJarLinks` compiled `2` consumer classes).
- **Unit suite (`cleanTest build`):** `1,023` tests collected, `1,020` passed, `0` failed, `3` skipped (`TownsteadBindingProbeTest#thePublishedArtifactMatchesItsPins`, `TownsteadBindingProbeTest#theVendoredApiJarIsThePublishedApiPackageByteForByte`, `GoldenSavedDataTest#regenerateTheFixture`).
- **`ForgeTreeParityTest`:** `11` tests run, `0` failed, `0` skipped against `../../MCAReputation`.
- **`check_mod.py --only content`:** `0 errors, 0 warnings, 0 notes`.

## Forge 0.6.6 / 0.7.0 against this port

| Forge change | Status here | Loader adaptations & verification |
|---|---|---|
| **0.6.6:** Enum config canonicalization (`McaReputationConfig.canonicalizeEnumValues`, `ReputationConfigLifecycle.canonicalizeEnums`, `ConfigEnumCanonicalizationTest`) | Ported | Uses `ModConfigSpec.ValueSpec` and `ModConfigEvent.Loading`/`Reloading` on the injected mod bus; verified by `ConfigEnumCanonicalizationTest`. |
| **0.7.0 Visual overhaul:** Stoneborn 256×256 atlas (`cinematic/reputation.png` + `reputation.png`), `tools/generate_cinematic_reputation_textures.py`, `StonebornButton`, `GuiTextures`, `GuiPalette`, `SpriteButton`, `ReputationTierToast`, `ReputationClient` Standing button, `ReputationScreen` title banner / parchment deed well / shadowed charcoal ink, `StonebornGuiThemeTest`, and `docs/*` parity updates | Ported | Replaces pre-0.7.0 vanilla-container sprites (`sprites/reputation/*`, `GuiSpriteMetadataTest`) with the shared 256×256 atlas; adds a local repeating `blitNineSliced` helper in `GuiTextures` (1.21.1 removed `GuiGraphics#blitNineSliced`); keeps 1.21.1 `renderWidgets` (avoiding `Screen.render` blur-over-panel) and 4-arg `mouseScrolled`; uses `org.jetbrains.annotations.Nullable` and `TestPaths.mainResources()` in `StonebornGuiThemeTest`. |

### Verified on this branch, 2026-12-13 (0.7.0)

- **Main artifact:** `build/libs/mcareputation-0.7.0.jar` — SHA-256 `62f544b3465069fce565cc808fd0cddbf871d6d919d271ceda407e0238f585aa` (`401` entries verified by `:checkJarContents`, including `assets/mcareputation/textures/gui/cinematic/reputation.png` and `assets/mcareputation/textures/gui/reputation.png`).
- **Compile-only API jar:** `build/libs/mcareputation-0.7.0-api.jar` — SHA-256 `b1e193e8c93a0344eecf82875cabfec91c73101a0d03c788efc320b7a7515ebf` (`98` entries verified by `:verifyApiJar`; `:verifyApiJarLinks` compiled `2` consumer classes).
- **Unit suite (`cleanTest build`):** `1,028` tests collected, `1,025` passed, `0` failed, `3` skipped (`TownsteadBindingProbeTest#thePublishedArtifactMatchesItsPins`, `TownsteadBindingProbeTest#theVendoredApiJarIsThePublishedApiPackageByteForByte`, `GoldenSavedDataTest#regenerateTheFixture`).
- **`ForgeTreeParityTest`:** `11` tests run, `0` failed, `0` skipped against `../../MCAReputation`.
- **`StonebornGuiThemeTest`:** `2` tests run, `0` failed.
- **`tools/generate_cinematic_reputation_textures.py --check`:** passed (`e61b4c75331e`, `blue_pixels=0`, `edge_touches=[]`).
- **`check_mod.py --only content`:** `0 errors, 0 warnings, 0 notes`.

## Forge 0.7.3 (0.7.1 / 0.7.2 & MCA 7.7.6 / 7.8.5 Compatibility Audit) Parity (2026-12-23)

| Change | Forge 1.20.1 | NeoForge 1.21.1 |
|---|---|---|
| **0.7.1 / 0.7.2:** `McaReputationApi.isIntegrationEnabled`, `StandingBaseline`, `deliverStandingEffect`, updated docs | Shipped (`API_VERSION = 1`) | Shipped (`API_VERSION = 2`) |
| **MR-001:** Post-mitigation assault detection | Switched from `LivingHurtEvent` to `LivingDamageEvent` (`isEffectiveHit`, `isRecordableAssault`, `DamageHookTest`) | Already on `LivingDamageEvent.Post` + `getNewDamage()` |
| **MR-002:** Cross-dimension home village resolution (MCA 7.8.5 `Residency#getHomeVillage()`) | `CommunityResolver` cross-dim home & bed lookup + server-level metadata refresh | Identical |
| **MR-003:** MCA village merge reconciliation (`absorbedVillageIds`, `resolveResidentVillage`, persisted `mergedCommunities` aliases, `/mcareputation merge <from> <into>`) | Implemented & tested (`CommunityMergeTest`) | Identical |
| **MR-004:** MCA target pins (`7.7.6+1.20.1` / `7.8.5+1.21.1`) & isolated ABI probing | `mca_version=7.7.6+1.20.1`, 13-jar `McaReflectProbeTest` + empty-jar isolation check | `mca_version=7.8.5+1.21.1` (`runtimeOnly`), `McaHidingLoader` in `McaBinaryAbiTest` + 8-jar probe fleet (`7.7.13`..`7.8.5`, including `7.8.4` and `7.8.5`) |
| **MR-006:** `FacetDefinition` namespace stripping & MCA 7.6 personality aliases (`grumpy->crabby`, `shy->introverted`, `lazy->relaxed`, `witty->upbeat`) + retired `athletic` warnings | Implemented & tested | Identical |
| **MR-007:** Publishing reconciliation gate on `gossipCandidate` & `gossipStory` | Implemented & tested (`ReadPublicationTest`) | Identical |
| **MR-008:** `CreditWindowTrackers.peek` vs `consume` overflow & `PLAYER_GLOBAL` expiry fix | Implemented & tested (`RepeatCreditSubjectResolutionTest`) | Identical |
| **MR-009:** Pre-`SpawnQueue` vanilla `ZombieVillager` cure handling | Implemented & tested (`DamageHookTest`) | Identical |
| **MR-010:** `/mcareputation debug integrations` parity | Ported to Forge (`CommandTreeTest`, `docs/COMMANDS.md`) | Already present (`CommandTreeTest`) |
| **MR-011:** Complete `mcamobcompat_hostile` filtering in `ReputationNetwork` | Implemented & tested | Identical |
| **MR-013:** O(1) `ReputationSavedData` metadata index & MCA `hasUnreadableSavedData()` warnings | Implemented & tested (`CommunityNameResolutionTest`) | Identical |
| **MR-014:** Cached `McaScreenCompat` superclass field lookup + MCA villager guard + `PORT_PARITY.md` refresh | Implemented & tested | Identical |
| **XM-002:** `EntityInteractSpecific` + `EntityInteract` with 1-tick `(player, entity, hand)` dedup | Implemented & tested (`StandingButtonLayoutTest`) | Implemented & tested (`StandingButtonLayoutTest`) |
| **XM-010:** Cached collision-avoiding `InteractScreen` corner button stacking (`y -= h + 2` up to `height / 2`) | Implemented & tested (`StandingButtonLayoutTest`) | Identical |
| **XM-014:** Canonical bridged actor ID resolution (`CanonicalActorIds` with raw-UUID read fallbacks) | Implemented & tested | Identical |

## 2026-09-30 audit remediation (Forge `AUDIT.md`)

| Forge change | Status here |
|---|---|
| Snapshot requests inside the 10-tick window are deferred, not dropped (`network/RequestPacing`, flushed from `ReputationFeedback`'s end-of-tick handler, each deferred answer contained) | Ported. `RequestPacing` and `RequestPacingTest` are byte-identical; the flush hangs off `ServerTickEvent.Post`. |
| A server-pushed screen open sends no request of its own; the screen's one-shot request needs an empty cache *and* no selection | Ported. |
| Live API reads reconcile through the publishing path first (`ReputationService.reconcileCommunityWith` with a server-thread guard, `currentScore`, `effectiveStanding`; `McaReputationApi.reconcileForRead`); `/mcareputation top` reconciles through the service | Ported. The step is published to mirrors and the event bus; Forge also appends it to the standing journal, which is not ported. `ReadPublicationTest` asserts the same steps minus the journal entry. |
| `/mcareputation debug standing` prints what the client was last sent (`ReputationNetwork.SentSnapshot`) | Ported. |
| Run configurations remap MCA's refmap (`mixin.env.remapRefMap`) | **Not needed.** NeoForge 1.21.1 runs on official names, so MCA's mixins apply in a dev run as-is (verified: `runServer` loads with MCA 7.7.36-beta.3). |

## Loader adaptations (same behaviour, different mechanism)

| Area | Forge | This port |
|---|---|---|
| Client keybind registration | `client/ReputationClientRegistration` (a MOD-bus subscriber) | registered in `client/ReputationClient` |
| Screen art | `assets/.../cinematic/reputation.png` (and fallback `reputation.png`), 256×256 Stoneborn atlas with `GuiGraphics#blitNineSliced` | Same 256×256 Stoneborn atlas (`cinematic/reputation.png` + `reputation.png`), rendered through a local repeating `blitNineSliced` helper in `GuiTextures` (1.21.1 removed `GuiGraphics#blitNineSliced`) |
| Resource pack metadata | ships `pack.mcmeta` | ships none; NeoForge supplies it |
| Save fixtures | formats 1 to 4 under `fixtures/`, written by its own serializer (only the newest is ever regenerated) | formats 1 to 4 copied byte for byte from the Forge branch, read by `GoldenSavedDataCompatibilityTest`; never regenerated here |

## Housekeeping

The two untracked 2026-09-27 patch leftovers (`api/McaReputationApi.java.rej` and `client/ReputationClient.java.rej`) were deleted in `0.6.5`.
