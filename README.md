# SHADOW: THE LAST RUN

A landscape Android 2.5D action-platformer built with Kotlin and Jetpack Compose. The game uses its own fixed-step simulation, collision system, procedural stickman rig, world renderer, combat director, and chapter/mission data.

## Gameplay systems

- Momentum-based walking, running, sprinting, braking, jumping, and landing
- Obstacle-aware vaulting, two-hand Kong vaults, climbing, wall-running, wall-jumping, ledge traversal, and sliding
- Seated and lying rest poses with compact collision bodies and safe clearance checks
- Weapon-specific melee attacks, ranged energy attacks, projectiles, throwable items, hit-stop, and combo chains
- Enemy perception, patrol, investigation, tactical spacing, defensive reactions, and boss phases
- Chapter environments with parallax skyline, procedural platform detailing, hazards, props, and atmospheric effects

## Keyboard controls

| Key | Action |
|---|---|
| A / D or Left / Right | Move |
| Shift | Sprint |
| W / Space | Jump |
| S / Down | Crouch / crawl |
| E | Parkour / interact (vault near obstacles; slide only with sufficient running speed) |
| J | Light attack / combo |
| K | Heavy attack |
| L | Dodge |
| U | Hold / release block |
| Q | Weapon action |
| R | Throw item |

On touch devices, use the on-screen landscape controls. Hold crouch while stationary to sit. Hold the joystick down while stationary to lie down. Release the low-profile input to stand when there is enough overhead clearance. Moving sideways while under a low ceiling lets the player scoot out without expanding the collider into the ceiling.

## Build and test

Requirements: JDK 17 and Android SDK 36.

Build a debug APK:

```bash
./gradlew --no-daemon :app:assembleDebug
```

Run the focused traversal and resting-pose tests, then build the APK:

```bash
./gradlew --no-daemon :app:testDebugUnitTest \
  --tests com.example.game.physics.TraversalControllerTest \
  --tests com.example.game.renderer.StickmanRestPoseTest \
  :app:assembleDebug
```

The GitHub Actions workflows build debug APK artifacts on pushes to `main` and `upgrade/**`. The upgrade work is developed on `upgrade/shadow-parkour-combat-v2` and reviewed through [pull request #1](https://github.com/jawidafghan988-ai/Jawed/pull/1).

## Architecture note

The project is a custom Kotlin/Compose 2.5D game, not a Godot, Unity, or LibGDX project. External 3D animation packs are not directly interchangeable with its procedural 2D rig; assets must be converted or deliberately retargeted before they can be used safely.
