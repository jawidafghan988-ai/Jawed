# SHADOW: THE LAST RUN — Hybrid Asset & Physics Audit Plan

Status: partial implementation committed on the audit branch. An original vector blade asset is now integrated into the main-menu brand lockup; weapon rendering has additional metallic edge and crossguard detail; focused PhysicsConfig unit tests have been added. No third-party asset pack or physics dependency has been imported.

## Approved direction

- Visual style: hybrid — preserve the existing stickman silhouette and identity; improve weapon presentation, environment materials, combat VFX, and depth cues.
- Physics: audit the existing custom solver first. Do not replace it with a third-party engine unless measured defects demonstrate a clear need.
- Runtime architecture remains Kotlin + Jetpack Compose + the current custom 2.5D renderer and simulation.

## Verified project architecture (main baseline)

- `GameEngine.kt`: simulation/gameplay orchestration.
- `CollisionSystem.kt` and `PhysicsConfig.kt`: custom character collision and movement physics.
- `GameModels.kt`: player/enemy/platform/weapon model types.
- `AttackDefinitions.kt`, `CombatSystem.kt`, `CombatDirector.kt`: attack timing, hitboxes, combat and enemy direction.
- `StickmanRig.kt`: procedural stickman pose, skeleton anchors and weapon attachment coordinates.
- `WorldRenderer.kt`: Compose Canvas-based 2.5D world rendering.
- `LevelData.kt`: level/platform/prop data.
- `CameraController.kt`: camera state and framing.
- Existing Android application uses Compose; no external 2D physics engine is currently declared in app dependencies.

## Candidate asset sources and license review

### 1. Kenney asset library mirror
Repository: https://github.com/shorepine/kenney
License: CC0, confirmed by repository README and LICENSE.txt reference.
Contents reported by repository: 35,998 2D PNG sprites, 4,686 UI images, 7,508 icons, and 4,812 GLB models.
Use only selected 2D PNGs / UI / icons after visual inspection. Do not import the entire library.
Potential uses: industrial props, panels, signs, modular environment pieces, neutral surface details.
Caution: many packs may be too bright, cartoon-like, or top-down for the game's dark side-view industrial look. Curate only assets that match the existing art direction.

### 2. Curated 2D CC0 asset packs
Repository: https://github.com/Tiddybub/2d-assets
License claim: all packs CC0; each pack includes SOURCE.md naming the author, license, and original page.
Contents reported: 1,101 packs, including 529 sci-fi packs, 21 effects packs, 18 modern-urban packs, and 34 tiles/terrain packs.
Potential uses: industrial city silhouettes, modular sci-fi structures, platform/metal/urban set dressing, selected props and effects.
Mandatory check: inspect the chosen pack's own SOURCE.md and retain its provenance in the game's asset manifest before copying files.

### 3. Kenney VFX particle subset
Repository: https://github.com/GeorgeQLe/assets-vfx-particles
License claim: CC0-1.0 for the included Kenney assets; repository includes per-pack license files and a manifest.
Contents reported: 527 assets from Particle Pack, Pattern Pack Extra, and Smoke Particles.
Potential uses: sparks, glows, smoke, impact bursts, energy accents and trails.
Mandatory check: use the included manifest and LICENSES directory; select only individual PNGs that fit the current visual language.

### 4. Boks2D / Box2D v3 bindings
Repository: https://github.com/joaomcl/Boks2d
License: MIT.
Provides Kotlin Multiplatform bindings for Box2D v3 and supports Android.
Decision: research comparator only; do not add dependency at this stage. The project already has a custom continuous-substep AABB character solver, highest-support-platform selection, step traversal, headroom checks, one-way platform classification, and dedicated gameplay state integration. Replacing this wholesale would risk ladder/platform semantics, deterministic game tuning, combat hitboxes, save compatibility, and existing tests.
Reconsider only for a clearly isolated subsystem after benchmarks and a parity prototype prove a measurable benefit.

## Integration design

### Asset organization

Place curated assets under:
- `app/src/main/assets/game/art/environment/`
- `app/src/main/assets/game/art/weapons/`
- `app/src/main/assets/game/art/vfx/`
- `app/src/main/assets/game/art/ui/`
- `app/src/main/assets/game/asset-manifest.json`
- `docs/asset-provenance/`

Each manifest entry should record: stable asset ID, in-game role, source repository, original pack/source URL, exact license identifier, original filename, dimensions, file size, and SHA-256. Keep original license/provenance files. No unverified or mixed-license assets.

### Renderer boundary

Add a small asset-loading/metadata layer independent from simulation. The current Compose renderer should draw decoded/cached bitmaps through its existing DrawScope path. Do not decode images per frame; load/cache at initialization or through a lifecycle-safe asset repository. Provide deterministic vector/procedural fallback when an asset is missing.

### Weapon presentation

Keep the existing WeaponType enum, weapon statistics, attack definitions, hitbox anchors, and StickmanRig skeleton. Attach visual weapon sprites to existing hand/base/tip anchors. Add per-weapon metadata for sprite path, grip pivot, scale, orientation, tint, and optional trail profile. Do not change reach, damage, speed, stamina, hitboxes, or progression as part of a visual-only import.

Initial visual mapping:
- SHORT_BLADE / Shadow Fang: compact dark blade with restrained cyan edge.
- COMBAT_SWORD / Obsidian Blade: longer heavy blade, dark metal and restrained red edge.
- LONG_STAFF / Carbon Staff: long carbon-fiber silhouette with green accent.
- ENERGY_WEAPON / Arc Pulse Blade: energy blade with restrained violet core.
- UNARMED remains procedural; do not force a weapon sprite.

### VFX

Prefer existing particle/model systems if they already expose suitable lifecycle and pooling. Map selected sprites to existing attack/hit/impact events. Reuse objects and avoid allocations in the render loop. Keep trails short and restrained; do not add a persistent duplicate ghost silhouette behind the player.

### Environment

Use selected industrial/urban/sci-fi textures as overlays or sprite props on existing WorldProp/Platform/Obstacle geometry. Preserve level collision geometry and depth projection. Visual asset dimensions must not redefine physics dimensions. Keep Chapter themes and silhouettes readable.

## Physics audit — no engine replacement

Inspect and test:
- fixed timestep and frame-delta clamping;
- substep count and maximum displacement per substep;
- tunneling against thin walls/obstacles at sprint speed;
- stair/step-up eligibility, maximum rise, headroom and ceiling collision;
- highest support surface selection and platform edge transitions;
- one-way platform drop-through;
- moving platform carry behavior;
- ladder entry/exit alignment and vertical motion;
- wall jump contact gating and wall-normal direction;
- jump apex, gravity, fall speed, landing impact and recovery;
- collision behavior around destroyed obstacles and vaulting;
- deterministic replay/state consistency where supported.

Do not tune constants from intuition alone. Add regression tests around each reproduced defect and retain baseline behavior outside the failing case.

## Required implementation sequence

1. Capture baseline: run all existing unit tests and debug APK build on the baseline commit; record exact counts and build result.
2. Asset curation: select a small representative sample (one environment material set, each supported weapon visual, and a compact VFX set). Inspect images at in-game scale before adding more.
3. Implement asset manifest/loader/cache with fallback and tests.
4. Integrate one weapon visual first; verify grip alignment across idle, run, jump, attacks, hit reaction, and facing changes.
5. Integrate VFX with pooling and frame-time/allocation checks.
6. Integrate environment details without changing collision geometry.
7. Complete physics audit; fix only reproduced defects with focused regression tests.
8. Run unit tests, instrumentation tests where available, lint/static checks, debug APK build, and artifact inspection.
9. Physical-device validation on target Samsung Galaxy S21 Ultra / Android 15 is a separate required check; do not claim it based on CI.

## Acceptance criteria

- Existing Kotlin + Compose architecture retained; no engine migration or rewrite.
- Existing chapter/level data, story, progression, weapons, combat stats, save data, and controls remain compatible.
- Asset provenance and license for every shipped third-party file are traceable.
- No runtime asset decoding in the frame loop; no unbounded allocations in render loops.
- Weapon sprite pivots align with hand anchors and do not detach during animation/facing flips.
- VFX do not obscure the player/enemies or create a persistent ghost trail.
- Environment artwork does not alter collision geometry or platform traversal.
- All baseline tests pass; new regression tests pass; debug APK builds successfully.
- Report CI/emulator/device evidence separately.

## Implementation update — 2026-12-06

### Completed on `feature/hybrid-assets-physics-audit`
- Added `app/src/main/res/drawable/ic_shadow_blade.xml`, an original vector blade graphic, and integrated it into the main-menu brand lockup. This is a shipped Android drawable resource, not an unused file.
- Enhanced the existing procedural weapon rendering in `StickmanRig.drawStickman()` with a restrained metallic edge highlight and crossguard. The hand anchor, weapon length, attack definitions, and world-space hitbox calculations were not changed.
- Reduced motion-afterimage opacity in `WorldRenderer.kt` from `0.42` to `0.18` to reduce the distracting ghost silhouette noted during gameplay review.
- Added `PhysicsConfigTest.kt` covering jump-height/velocity consistency, non-positive jump height, zero-delta damping, and damping direction/magnitude.
- Updated `.github/workflows/android-apk.yml` to run `:app:testDebugUnitTest` before `:app:assembleDebug` on the audit branch and `main`.
- CI log inspection exposed the existing test blocker: all Robolectric suites target API 36, which requires Java 21, while CI previously used Java 17. Updated the workflow to JDK 21; the new run must confirm the fix.

### Physics findings
The inspected solver already uses a fixed-step simulation, bounded continuous substeps, step-up and step-down handling, headroom checks, and highest-valid-support selection. The inspected values do not establish a reproducible defect, so no physics constants or collision response behavior were changed. The new tests protect the pure physics configuration math; collision edge-case coverage still needs dedicated fixture tests and runtime replay evidence.

### Still outstanding
- A complete set of in-game environment, weapon, and VFX raster assets has not been imported. The current original vector weapon graphic is used in the menu; in-game weapons remain procedurally rendered with the new material detail.
- No verified defect currently justifies replacing or retuning the custom collision solver.
- CI test/build results and a fresh APK artifact must be verified from the latest GitHub Actions run. Physical-device validation on the target Samsung Galaxy S21 Ultra / Android 15 remains separate.

Do not treat the older APK artifact as the output of this branch. Report build and test status only after inspecting the latest workflow run and its artifact.
