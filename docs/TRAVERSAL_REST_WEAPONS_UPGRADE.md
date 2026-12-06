# SHADOW: THE LAST RUN — Traversal and Rest Upgrade

This upgrade keeps the existing Kotlin/Jetpack Compose 2.5D game architecture. It does not import a second game engine or replace the renderer.

## New player controls

- **Sit:** remain grounded and stationary, then hold the crouch control for approximately 0.72 seconds.
- **Lie down:** remain grounded and stationary, then hold the joystick down direction for approximately 0.72 seconds.
- **Stand:** release the crouch/down input or move. Standing is permitted only when the full standing body box has clear headroom.
- If the overhead space is too low, the player remains in the compact resting pose rather than expanding the collider into the ceiling; directional input lets the player scoot out using the current compact collider.

## Traversal decision rules

The new TraversalController class is a deterministic, fixed-step decision module. It classifies obstacle height and chooses between a standard vault and a Kong vault using horizontal speed thresholds. GameEngine now consults this selector before starting its existing vault animation and collision checks.

The module also defines reusable rules for slide decay, wall running/jumping, and ledge interactions. Slide entry now preserves the player's approach direction and momentum, applies a bounded launch boost, and requires at least 4.4 m/s of running speed instead of forcing every slide to the same high velocity. A parkour-button press at walking speed no longer launches an unrealistic slide. Existing dedicated engine systems continue to own the actual movement, collision response, and timed animation execution.

## Rendering changes

StickmanRig now includes procedural seated and lying poses. Weapon rendering adds crossguards, grip and pommel details, staff grip hardware, and a layered emissive energy-blade effect. WorldRenderer adds deterministic industrial panel seams, fasteners, and hazard striping to platform surfaces. The rendering path avoids per-frame list creation for staff grip details.

## Physics and safety

- Resting states use dedicated compact hurtbox/collider heights.
- Standing requires a successful CollisionSystem.hasClearBodyBox check.
- The traversal selector never teleports the player or bypasses the existing collision solver.
- Simulation units remain metres and metres/second at the existing fixed 60 Hz step.

## Validation

Focused pure-JVM tests cover traversal selection, slide deceleration, headroom clearance, rest collider heights, and seated/lying poses. The Android APK build is handled by the repository GitHub Actions workflow. Existing Robolectric test classes currently fail during test-runner initialization in CI with UnsupportedOperationException from DefaultSdkProvider.java:170; this is separate from the new pure-JVM test suite.
