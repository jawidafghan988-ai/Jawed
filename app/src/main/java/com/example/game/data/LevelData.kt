package com.example.game.data

import com.example.game.model.ChapterMeta
import com.example.game.model.ChapterThemeColors
import com.example.game.model.Checkpoint
import com.example.game.model.Collectible
import com.example.game.model.CollectibleKind
import com.example.game.model.Enemy
import com.example.game.model.EnemyType
import com.example.game.model.Obstacle
import com.example.game.model.ObstacleKind
import com.example.game.model.Platform
import com.example.game.model.PlatformKind
import com.example.game.model.PropKind
import com.example.game.model.TutorialPrompt
import com.example.game.model.WeaponType
import com.example.game.model.WorldProp

object LevelData {
  val chapters: List<ChapterMeta> =
    listOf(
      ChapterMeta(
        index = 1,
        title = "Chapter 1: City Escape",
        environment = "Rain-Slicked Rooftops & Skybridges",
        summary = "Break free from Sector 4 surveillance across six rooftop sectors, ladders, ducts, and The Enforcer blockade.",
        bossTitle = "VANGUARD-01 // THE ENFORCER",
        theme = ChapterThemeColors(0xFF04070F, 0xFF0B1324, 0xFF162036, 0xFF22D3EE, 0xFF131B2B, 0xFF23314A, rainEnabled = true),
      ),
      ChapterMeta(
        index = 2,
        title = "Chapter 2: The Underground",
        environment = "Subway Maintenance Tunnels & Steam Pipes",
        summary = "Navigate subterranean pipes, steam vents, and heavy tunnel patrols beneath Sector 4.",
        bossTitle = "SUB-WARDEN // IRONCLAD",
        theme = ChapterThemeColors(0xFF03090C, 0xFF081A1F, 0xFF0E2B31, 0xFF10B981, 0xFF0E1D21, 0xFF1A343B, rainEnabled = false),
      ),
      ChapterMeta(
        index = 3,
        title = "Chapter 3: Broken District",
        environment = "Shattered Tenements & Ruined Overpasses",
        summary = "Scale collapsed concrete blocks, dodge sniper fire, and clear barricaded alleys.",
        bossTitle = "RECON CAPTAIN // VIPER",
        theme = ChapterThemeColors(0xFF100908, 0xFF211310, 0xFF331D17, 0xFFF59E0B, 0xFF1E1716, 0xFF382A26, rainEnabled = false),
      ),
      ChapterMeta(
        index = 4,
        title = "Chapter 4: The Security Grid",
        environment = "Laser Corridors & Surveillance Arrays",
        summary = "Bypass electric security floors and defeat coordinated Aegis riot squads.",
        bossTitle = "AEGIS SENTINEL-04",
        theme = ChapterThemeColors(0xFF050612, 0xFF0E132B, 0xFF172047, 0xFF38BDF8, 0xFF12182B, 0xFF243054, rainEnabled = false),
      ),
      ChapterMeta(
        index = 5,
        title = "Chapter 5: The Black Facility",
        environment = "Classified Research Wing & Containment Shafts",
        summary = "Infiltrate the Shadow origin labs through vertical wall shafts and elite operatives.",
        bossTitle = "WARDEN ZERO // PHANTOM",
        theme = ChapterThemeColors(0xFF0A0412, 0xFF190A2B, 0xFF261242, 0xFFA855F7, 0xFF181126, 0xFF2E204A, rainEnabled = false),
      ),
      ChapterMeta(
        index = 6,
        title = "Chapter 6: No Way Back",
        environment = "Collapsing Sky-Rails & High Cranes",
        summary = "High-altitude momentum leaps across industrial cranes under relentless pursuit.",
        bossTitle = "STRIKER PRIME",
        theme = ChapterThemeColors(0xFF120408, 0xFF280B14, 0xFF3D1120, 0xFFF43F5E, 0xFF211118, 0xFF3B1E29, rainEnabled = true),
      ),
      ChapterMeta(
        index = 7,
        title = "Chapter 7: The Last Hunt",
        environment = "Citadel Steel Catwalks & Watchtowers",
        summary = "Break through elite hunters, marksmen, and heavy juggernauts guarding the inner gate.",
        bossTitle = "THE IRON HUNTER",
        theme = ChapterThemeColors(0xFF050A0F, 0xFF111C28, 0xFF1D2D3F, 0xFFFB923C, 0xFF151E28, 0xFF29394B, rainEnabled = true),
      ),
      ChapterMeta(
        index = 8,
        title = "Chapter 8: The Last Run",
        environment = "Central Command Core & Final Helipad",
        summary = "Infiltrate Aegis Core and face The Enforcer // Omega in the final confrontation.",
        bossTitle = "THE ENFORCER // OMEGA",
        theme = ChapterThemeColors(0xFF090306, 0xFF1D070F, 0xFF2F0C18, 0xFFE11D48, 0xFF1A0F14, 0xFF331B24, rainEnabled = true),
      ),
    )

  data class ChapterBlueprint(
    val chapterIndex: Int,
    val platforms: List<Platform>,
    val obstacles: List<Obstacle>,
    val props: List<WorldProp>,
    val checkpoints: List<Checkpoint>,
    val collectibles: List<Collectible>,
    val enemies: List<Enemy>,
    val tutorials: List<TutorialPrompt>,
    val introSlides: List<Pair<String, String>>,
    val spawnX: Float,
    val spawnY: Float,
    val exitX: Float,
    val exitY: Float,
    val minX: Float,
    val maxX: Float,
    val deathY: Float,
  )

  fun buildChapter(chapterIndex: Int, collectedIds: Set<String>): ChapterBlueprint {
    if (chapterIndex == 1) return buildChapter1(collectedIds)
    return buildSubsequentChapter(chapterIndex.coerceIn(2, 8), collectedIds)
  }

  private fun buildChapter1(collectedIds: Set<String>): ChapterBlueprint {
    val platforms =
      listOf(
        // Sector 1: Outer Rooftop, Fire Escape Ladder & Pipes
        Platform("p_start", x = -4f, y = 0f, width = 34f, height = 14f, depth = 5.4f, kind = PlatformKind.ROOFTOP),
        Platform("p_ladder_1", x = 13.0f, y = 2.25f, width = 1.1f, height = 2.25f, z = 0.1f, depth = 1.0f, kind = PlatformKind.LADDER),
        Platform("p_fire_esc_1", x = 13.6f, y = 2.25f, width = 6.2f, height = 0.45f, z = 0.2f, depth = 3.2f, kind = PlatformKind.FIRE_ESCAPE),
        Platform("p_pipe_1", x = 23.5f, y = 2.85f, width = 5.2f, height = 0.45f, z = 0f, depth = 1.6f, kind = PlatformKind.PIPE_WALKWAY),
        // Sector 2: Second Rooftop (Combat & Checkpoint 1)
        Platform("p_roof_2", x = 33.4f, y = 0.5f, width = 26f, height = 14.5f, depth = 5.4f, kind = PlatformKind.ROOFTOP),
        Platform("p_scaff_2", x = 44f, y = 2.5f, width = 6.8f, height = 0.4f, z = 0.1f, depth = 3.0f, kind = PlatformKind.FIRE_ESCAPE),
        // Sector 3: Construction Skybridge & Checkpoint 2
        Platform("p_bridge_1", x = 63f, y = 1.0f, width = 18f, height = 1.4f, depth = 4.2f, kind = PlatformKind.BRIDGE),
        // Sector 4: Wall-jump Chimney Shaft & Upper Sky-Walk
        Platform("p_wall_left", x = 79.8f, y = 7.4f, width = 1.3f, height = 5.55f, depth = 4.2f, kind = PlatformKind.WALL_PILLAR),
        Platform("p_wall_right", x = 84.4f, y = 5.9f, width = 1.4f, height = 6.1f, depth = 4.2f, kind = PlatformKind.WALL_PILLAR),
        Platform("p_shaft_floor", x = 81.0f, y = 1.0f, width = 4.8f, height = 12f, depth = 4.2f, kind = PlatformKind.ROOFTOP),
        Platform("p_upper_walk", x = 85.8f, y = 6.0f, width = 14f, height = 1.2f, depth = 4.4f, kind = PlatformKind.BRIDGE),
        Platform(
          id = "p_crane",
          x = 102.5f,
          y = 5.5f,
          width = 5.2f,
          height = 0.7f,
          depth = 3.8f,
          kind = PlatformKind.CRANE_MOVING,
          moveAmpX = 2.6f,
          moveAmpY = 0.6f,
          moveSpeed = 1.5f,
        ),
        Platform("p_lower_alley", x = 87f, y = 0.2f, width = 26f, height = 12f, depth = 5.0f, kind = PlatformKind.ROOFTOP),
        Platform("p_ladder_2", x = 109.5f, y = 3.6f, width = 1.1f, height = 3.4f, z = 0.1f, depth = 1.0f, kind = PlatformKind.LADDER),
        Platform("p_step_up", x = 109.2f, y = 2.0f, width = 3.6f, height = 0.45f, depth = 3.4f, kind = PlatformKind.FIRE_ESCAPE),
        // Sector 5: West Tower & Checkpoint 3
        Platform("p_roof_3", x = 112.5f, y = 3.6f, width = 22f, height = 16f, depth = 5.4f, kind = PlatformKind.ROOFTOP),
        Platform("p_hazard_1", x = 121f, y = 3.82f, width = 2.6f, height = 0.22f, depth = 3.2f, kind = PlatformKind.HAZARD_ELECTRIC),
        Platform("p_pipe_high_3", x = 123.5f, y = 6.0f, width = 6.5f, height = 0.45f, depth = 1.8f, kind = PlatformKind.PIPE_WALKWAY),
        // Sector 6: Final Extraction Helipad Arena
        Platform("p_arena", x = 138f, y = 3.6f, width = 28f, height = 17f, depth = 6.4f, kind = PlatformKind.ROOFTOP),
      )

    val obstacles =
      listOf(
        Obstacle("obs_vault_1", x = 9.2f, y = 0f, width = 1.1f, height = 1.05f, kind = ObstacleKind.VAULT_BARRIER),
        Obstacle("obs_slide_1", x = 20.5f, y = 1.05f, width = 2.6f, height = 1.55f, kind = ObstacleKind.SLIDE_OVERHEAD),
        Obstacle("obs_high_1", x = 35.8f, y = 0.5f, width = 1.3f, height = 1.7f, kind = ObstacleKind.HIGH_CLIMB_BLOCK),
        Obstacle("obs_crate_1", x = 39.2f, y = 0.5f, width = 1.2f, height = 1.1f, kind = ObstacleKind.BREAKABLE_CRATE, hp = 24f),
        Obstacle("obs_canister_1", x = 51.0f, y = 0.5f, width = 0.75f, height = 1.1f, kind = ObstacleKind.EXPLOSIVE_CANISTER, hp = 15f),
        Obstacle("obs_vault_2", x = 69.5f, y = 1.0f, width = 1.15f, height = 1.25f, kind = ObstacleKind.VAULT_BARRIER),
        Obstacle("obs_slide_2", x = 93.0f, y = 7.05f, width = 2.4f, height = 1.5f, kind = ObstacleKind.SLIDE_OVERHEAD),
        Obstacle("obs_secret_duct", x = 91.5f, y = 1.25f, width = 2.6f, height = 1.4f, kind = ObstacleKind.SLIDE_OVERHEAD),
        Obstacle("obs_crate_lower", x = 96.5f, y = 0.2f, width = 1.3f, height = 1.2f, kind = ObstacleKind.BREAKABLE_CRATE, hp = 24f),
        Obstacle("obs_vault_3", x = 117.5f, y = 3.6f, width = 1.1f, height = 1.05f, kind = ObstacleKind.VAULT_BARRIER),
      )

    val props =
      listOf(
        WorldProp(x = 1.5f, y = 0f, z = 1.9f, width = 2.4f, height = 3.2f, depth = 2.2f, kind = PropKind.WATER_TANK, accentColor = 0xFF22D3EE),
        WorldProp(x = 6.2f, y = 0f, z = 1.4f, width = 0.4f, height = 2.8f, depth = 0.4f, kind = PropKind.WARNING_LIGHT, accentColor = 0xFFF43F5E),
        WorldProp(x = 20.5f, y = 2.6f, z = 0.8f, width = 3.8f, height = 1.6f, depth = 0.4f, kind = PropKind.NEON_BILLBOARD, label = "AEGIS CORP", accentColor = 0xFFF43F5E),
        WorldProp(x = 27.5f, y = 0f, z = 2.0f, width = 0.4f, height = 5.4f, depth = 0.4f, kind = PropKind.ANTENNA, accentColor = 0xFF22D3EE),
        WorldProp(x = 34.5f, y = 0.5f, z = 1.8f, width = 1.5f, height = 1.0f, depth = 1.2f, kind = PropKind.STEAM_VENT, accentColor = 0xFF94A3B8),
        WorldProp(x = 46f, y = 0.5f, z = 1.9f, width = 2.2f, height = 1.5f, depth = 1.6f, kind = PropKind.VENT_UNIT, accentColor = 0xFF38BDF8),
        WorldProp(x = 56f, y = 0.5f, z = 1.9f, width = 2.5f, height = 3.4f, depth = 2.2f, kind = PropKind.WATER_TANK, accentColor = 0xFFF59E0B),
        WorldProp(x = 66f, y = 1.0f, z = 1.8f, width = 12f, height = 0.6f, depth = 0.6f, kind = PropKind.PIPE_NETWORK, accentColor = 0xFF475569),
        WorldProp(x = 74f, y = 1.0f, z = 1.7f, width = 3.2f, height = 1.5f, depth = 0.4f, kind = PropKind.NEON_BILLBOARD, label = "SECTOR 04", accentColor = 0xFF22D3EE),
        WorldProp(x = 114f, y = 3.6f, z = 2.0f, width = 0.7f, height = 4.6f, depth = 0.7f, kind = PropKind.SEARCHLIGHT, accentColor = 0xFFF59E0B),
        WorldProp(x = 120.5f, y = 3.6f, z = 1.6f, width = 0.4f, height = 2.8f, depth = 0.4f, kind = PropKind.WARNING_LIGHT, accentColor = 0xFFF43F5E),
        WorldProp(x = 132f, y = 3.6f, z = 1.8f, width = 1.6f, height = 1.0f, depth = 1.2f, kind = PropKind.STEAM_VENT, accentColor = 0xFF94A3B8),
        WorldProp(x = 158f, y = 3.6f, z = 0f, width = 6.5f, height = 0.15f, depth = 4.6f, kind = PropKind.HELI_PAD, label = "EVAC H-1", accentColor = 0xFF10B981),
      )

    // 3 Checkpoints across Chapter 1
    val checkpoints =
      listOf(
        Checkpoint("cp_1_1", x = 34.5f, y = 0.5f, title = "Outer Rooftop Relay"),
        Checkpoint("cp_1_2", x = 64.5f, y = 1.0f, title = "Sector 4 Skybridge"),
        Checkpoint("cp_1_3", x = 113.8f, y = 3.6f, title = "West Construction Tower"),
      )

    // 3 Intel Collectibles + 4 Weapon Pickups + Upgrade Cores
    val collectibles =
      listOf(
        Collectible("c1_story_1", x = 16.8f, y = 3.05f, kind = CollectibleKind.STORY_FRAGMENT, title = "Intel #01: Containment Log", storyText = "Log #01: Subject 'Shadow' broke neural tether in Wing B. Lockdown active."),
        Collectible("c1_wep_blade", x = 26.2f, y = 3.7f, kind = CollectibleKind.WEAPON_CACHE, title = "Shadow Fang Short Blade", weaponGrant = WeaponType.SHORT_BLADE),
        Collectible("c1_tok_1", x = 40.5f, y = 1.3f, kind = CollectibleKind.UPGRADE_TOKEN, title = "Kinetic Core +1"),
        Collectible("c1_wep_staff", x = 47.4f, y = 3.3f, kind = CollectibleKind.WEAPON_CACHE, title = "Carbon Staff Unlocked", weaponGrant = WeaponType.LONG_STAFF),
        Collectible("c1_story_2", x = 75.5f, y = 1.8f, kind = CollectibleKind.STORY_FRAGMENT, title = "Intel #02: Aegis Directive", storyText = "Log #02: Vanguard-01 deployed to Helipad H-1. Lethal clearance authorized."),
        Collectible("c1_story_3", x = 99.0f, y = 1.0f, kind = CollectibleKind.STORY_FRAGMENT, title = "Intel #03: Project Shadow", storyText = "Log #03: Project Shadow memory wipe failed. Subject retains tactical combat training."),
        Collectible("c1_tok_2", x = 104.5f, y = 7.4f, kind = CollectibleKind.UPGRADE_TOKEN, title = "Kinetic Core +1"),
        Collectible("c1_wep_sword", x = 127.0f, y = 6.8f, kind = CollectibleKind.WEAPON_CACHE, title = "Obsidian Blade Unlocked", weaponGrant = WeaponType.COMBAT_SWORD),
        Collectible("c1_wep_energy", x = 134.5f, y = 4.4f, kind = CollectibleKind.WEAPON_CACHE, title = "Arc Pulse Blade Unlocked", weaponGrant = WeaponType.ENERGY_WEAPON),
      ).map { c -> c.copy(collected = c.id in collectedIds) }

    val enemies =
      listOf(
        Enemy("e_guard_1", EnemyType.BASIC_FIGHTER, x = 43.0f, y = 0.5f, patrolMinX = 38f, patrolMaxX = 48.5f),
        Enemy("e_striker_1", EnemyType.FAST_ATTACKER, x = 54.5f, y = 0.5f, patrolMinX = 49.5f, patrolMaxX = 58f),
        Enemy("e_ranged_1", EnemyType.RANGED_TROOPER, x = 76.0f, y = 1.0f, patrolMinX = 71f, patrolMaxX = 79.5f),
        Enemy("e_lower_guard", EnemyType.BASIC_FIGHTER, x = 95.0f, y = 0.2f, patrolMinX = 89f, patrolMaxX = 104f),
        Enemy("e_warden_1", EnemyType.DEFENSIVE_FIGHTER, x = 129.0f, y = 3.6f, patrolMinX = 124.5f, patrolMaxX = 133.5f),
        Enemy("boss_enforcer", EnemyType.BOSS_ENFORCER, x = 152.0f, y = 3.6f, patrolMinX = 141f, patrolMaxX = 161f),
      )

    val tutorials =
      listOf(
        TutorialPrompt("tut_move", -2f, 7f, "MOVEMENT & JUMP", "Use the left joystick to move. Tap JUMP to leap, or climb ladders with UP/ACT."),
        TutorialPrompt("tut_vault", 7f, 15f, "PARKOUR VAULT & LADDER", "Tap SLIDE/PARKOUR near barriers to vault. Climb ladders to reach Intel logs."),
        TutorialPrompt("tut_slide", 17f, 27f, "SLIDE & SWEEP", "Tap SLIDE beneath billboards. Tap ATTACK while sliding for a low knockdown sweep!"),
        TutorialPrompt("tut_combat", 34f, 46f, "MARTIAL ARTS & PARRY", "Chain ATTACK for 3-hit combos. Tap BLOCK just before impact to PARRY."),
        TutorialPrompt("tut_wall", 77f, 87f, "WALL JUMP & LEDGE GRAB", "Jump against shaft walls and tap JUMP to wall-kick. Throw charges with THROW!"),
        TutorialPrompt("tut_energy", 131f, 139f, "ARC PULSE BLADE", "Tap FIRE/WEP to launch Arc Energy Bolts or cycle unlocked weapons."),
      )

    return ChapterBlueprint(
      chapterIndex = 1,
      platforms = platforms,
      obstacles = obstacles,
      props = props,
      checkpoints = checkpoints,
      collectibles = collectibles,
      enemies = enemies,
      tutorials = tutorials,
      introSlides =
        listOf(
          "SECTOR 4 // CONTAINMENT BREACH" to "Aegis surveillance locked down Sector 4. You have seconds before strike teams seal the skyline.",
          "THE ROOFTOP ESCAPE" to "Chain vaults, slides, ladders, and wall-jumps. Time your blocks to PARRY incoming strikes.",
          "OBJECTIVE: HELIPAD H-1" to "Collect Intel logs, seize Aegis weapons, and defeat VANGUARD-01 to break free.",
        ),
      spawnX = 2.0f,
      spawnY = 0.1f,
      exitX = 158.0f,
      exitY = 3.6f,
      minX = -3f,
      maxX = 165f,
      deathY = -12f,
    )
  }

  private fun buildSubsequentChapter(idx: Int, collectedIds: Set<String>): ChapterBlueprint {
    val meta = chapters[idx - 1]
    val accent = meta.theme.accentHex
    val roofBase = (idx * 0.25f)
    val bossHp = 240f + idx * 18f

    val platforms =
      listOf(
        Platform("c${idx}_p1", x = -4f, y = 0f, width = 30f, height = 14f, depth = 5.4f, kind = PlatformKind.ROOFTOP),
        Platform("c${idx}_lad1", x = 11.5f, y = 2.4f, width = 1.1f, height = 2.4f, z = 0.1f, depth = 1.0f, kind = PlatformKind.LADDER),
        Platform("c${idx}_fe1", x = 12.2f, y = 2.4f, width = 7.0f, height = 0.45f, depth = 3.2f, kind = PlatformKind.FIRE_ESCAPE),
        Platform("c${idx}_p2", x = 29.6f, y = 0.6f + roofBase * 0.2f, width = 28f, height = 14.5f, depth = 5.4f, kind = PlatformKind.ROOFTOP),
        Platform("c${idx}_haz1", x = 42.5f, y = 0.82f + roofBase * 0.2f, width = 2.8f, height = 0.22f, depth = 3.2f, kind = PlatformKind.HAZARD_ELECTRIC),
        Platform("c${idx}_pipe1", x = 41.5f, y = 3.0f, width = 6.0f, height = 0.45f, depth = 1.8f, kind = PlatformKind.PIPE_WALKWAY),
        Platform("c${idx}_br1", x = 61.2f, y = 1.2f, width = 18f, height = 1.4f, depth = 4.2f, kind = PlatformKind.BRIDGE),
        Platform("c${idx}_wl", x = 78.0f, y = 7.5f, width = 1.3f, height = 5.45f, depth = 4.2f, kind = PlatformKind.WALL_PILLAR),
        Platform("c${idx}_wr", x = 82.6f, y = 6.1f, width = 1.4f, height = 6.1f, depth = 4.2f, kind = PlatformKind.WALL_PILLAR),
        Platform("c${idx}_sf", x = 79.2f, y = 1.2f, width = 4.8f, height = 12f, depth = 4.2f, kind = PlatformKind.ROOFTOP),
        Platform("c${idx}_up", x = 84.0f, y = 6.2f, width = 13f, height = 1.2f, depth = 4.4f, kind = PlatformKind.BRIDGE),
        Platform(
          id = "c${idx}_crane",
          x = 100.0f,
          y = 5.6f,
          width = 5.4f,
          height = 0.7f,
          depth = 3.8f,
          kind = PlatformKind.CRANE_MOVING,
          moveAmpX = 2.6f + (idx * 0.1f),
          moveAmpY = 0.65f,
          moveSpeed = 1.55f + idx * 0.08f,
        ),
        Platform("c${idx}_low", x = 85.5f, y = 0.4f, width = 26f, height = 12f, depth = 5.0f, kind = PlatformKind.ROOFTOP),
        Platform("c${idx}_lad2", x = 108.0f, y = 3.8f, width = 1.1f, height = 3.4f, z = 0.1f, depth = 1.0f, kind = PlatformKind.LADDER),
        Platform("c${idx}_p3", x = 110.5f, y = 3.8f, width = 24f, height = 16f, depth = 5.4f, kind = PlatformKind.ROOFTOP),
        Platform("c${idx}_haz2", x = 121.0f, y = 4.02f, width = 2.8f, height = 0.22f, depth = 3.2f, kind = PlatformKind.HAZARD_ELECTRIC),
        Platform("c${idx}_arena", x = 138.0f, y = 3.8f, width = 28f, height = 17f, depth = 6.4f, kind = PlatformKind.ROOFTOP),
      )

    val obstacles =
      listOf(
        Obstacle("c${idx}_v1", x = 8.0f, y = 0f, width = 1.1f, height = 1.05f, kind = ObstacleKind.VAULT_BARRIER),
        Obstacle("c${idx}_s1", x = 19.5f, y = 1.05f, width = 2.5f, height = 1.5f, kind = ObstacleKind.SLIDE_OVERHEAD),
        Obstacle("c${idx}_c1", x = 35.5f, y = 0.6f + roofBase * 0.2f, width = 1.2f, height = 1.1f, kind = ObstacleKind.BREAKABLE_CRATE, hp = 26f),
        Obstacle("c${idx}_can1", x = 51.0f, y = 0.6f + roofBase * 0.2f, width = 0.8f, height = 1.1f, kind = ObstacleKind.EXPLOSIVE_CANISTER, hp = 15f),
        Obstacle("c${idx}_v2", x = 68.0f, y = 1.2f, width = 1.1f, height = 1.25f, kind = ObstacleKind.VAULT_BARRIER),
        Obstacle("c${idx}_s2", x = 90.0f, y = 7.25f, width = 2.4f, height = 1.5f, kind = ObstacleKind.SLIDE_OVERHEAD),
        Obstacle("c${idx}_v3", x = 116.5f, y = 3.8f, width = 1.1f, height = 1.05f, kind = ObstacleKind.VAULT_BARRIER),
      )

    val props =
      listOf(
        WorldProp(x = 2f, y = 0f, z = 1.9f, width = 2.2f, height = 3.0f, depth = 2.0f, kind = PropKind.WATER_TANK, accentColor = accent),
        WorldProp(x = 19.5f, y = 2.6f, z = 0.8f, width = 4.2f, height = 1.6f, depth = 0.4f, kind = PropKind.NEON_BILLBOARD, label = "SECTOR 0$idx", accentColor = accent),
        WorldProp(x = 32f, y = 0.6f, z = 1.8f, width = 1.6f, height = 1.0f, depth = 1.2f, kind = PropKind.STEAM_VENT, accentColor = 0xFF94A3B8),
        WorldProp(x = 64f, y = 1.2f, z = 1.8f, width = 12f, height = 0.6f, depth = 0.6f, kind = PropKind.PIPE_NETWORK, accentColor = accent),
        WorldProp(x = 114f, y = 3.8f, z = 1.8f, width = 0.6f, height = 4.4f, depth = 0.6f, kind = PropKind.SEARCHLIGHT, accentColor = accent),
        WorldProp(x = 158f, y = 3.8f, z = 0f, width = 6.5f, height = 0.15f, depth = 4.6f, kind = PropKind.HELI_PAD, label = "EXIT 0$idx", accentColor = 0xFF10B981),
      )

    val checkpoints =
      listOf(
        Checkpoint("cp_${idx}_1", x = 31.5f, y = 0.6f + roofBase * 0.2f, title = "${meta.title} Alpha"),
        Checkpoint("cp_${idx}_2", x = 62.5f, y = 1.2f, title = "Conduit Bridge"),
        Checkpoint("cp_${idx}_3", x = 112.0f, y = 3.8f, title = "Inner Bastion"),
      )

    val collectibles =
      listOf(
        Collectible("c${idx}_tok1", x = 15.5f, y = 3.2f, kind = CollectibleKind.UPGRADE_TOKEN, title = "Kinetic Core +1"),
        Collectible("c${idx}_intel1", x = 44.5f, y = 3.8f, kind = CollectibleKind.STORY_FRAGMENT, title = "Ch.$idx Encrypted Log", storyText = "Archive 0$idx: ${meta.summary}"),
        Collectible("c${idx}_tok2", x = 102.5f, y = 7.4f, kind = CollectibleKind.UPGRADE_TOKEN, title = "Kinetic Core +1"),
        Collectible("c${idx}_intel2", x = 132.0f, y = 4.7f, kind = CollectibleKind.STORY_FRAGMENT, title = "Tactical Intel #0$idx", storyText = "Target Identified: ${meta.bossTitle}. Exploit recovery windows after heavy strikes."),
      ).map { c -> c.copy(collected = c.id in collectedIds) }

    val enemies =
      listOf(
        Enemy("c${idx}_e1", if (idx % 2 == 0) EnemyType.HEAVY_BRUISER else EnemyType.BASIC_FIGHTER, x = 39.0f, y = 0.6f + roofBase * 0.2f, patrolMinX = 34f, patrolMaxX = 42f),
        Enemy("c${idx}_e2", EnemyType.RANGED_TROOPER, x = 55.0f, y = 0.6f + roofBase * 0.2f, patrolMinX = 48f, patrolMaxX = 57f),
        Enemy("c${idx}_e3", EnemyType.ELITE_OPERATIVE, x = 74.0f, y = 1.2f, patrolMinX = 69f, patrolMaxX = 77.5f),
        Enemy("c${idx}_e4", EnemyType.FAST_ATTACKER, x = 95.0f, y = 0.4f, patrolMinX = 89f, patrolMaxX = 104f),
        Enemy("c${idx}_e5", EnemyType.DEFENSIVE_FIGHTER, x = 128.0f, y = 3.8f, patrolMinX = 124.5f, patrolMaxX = 133.5f),
        Enemy(
          id = "c${idx}_boss",
          type = EnemyType.BOSS_ENFORCER.copyForBoss(meta.bossTitle, bossHp),
          x = 152.0f,
          y = 3.8f,
          patrolMinX = 141f,
          patrolMaxX = 161f,
        ),
      )

    return ChapterBlueprint(
      chapterIndex = idx,
      platforms = platforms,
      obstacles = obstacles,
      props = props,
      checkpoints = checkpoints,
      collectibles = collectibles,
      enemies = enemies,
      tutorials = emptyList(),
      introSlides =
        listOf(
          meta.title.uppercase() to meta.environment,
          "BREACH PROTOCOL" to meta.summary,
          "PRIMARY TARGET" to "Neutralize ${meta.bossTitle} and reach Extraction Point 0$idx.",
        ),
      spawnX = 2.0f,
      spawnY = 0.1f,
      exitX = 158.0f,
      exitY = 3.8f,
      minX = -3f,
      maxX = 165f,
      deathY = -12f,
    )
  }

  private fun EnemyType.copyForBoss(customLabel: String, customHp: Float): EnemyType {
    // Preserve enum type while letting HUD display chapter-specific boss title via ChapterMeta
    return this
  }
}
