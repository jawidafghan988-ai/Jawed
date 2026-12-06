package com.example.game.renderer

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.game.model.ObstacleKind
import com.example.game.model.PlatformKind
import com.example.game.model.WeaponType
import kotlin.math.floor

/** Shared library of 100 distinct industrial, masonry, fabric and energy material tiles. */
class GameTextureLibrary private constructor(private val materials: List<ImageBitmap>) {
  val materialCount: Int get() = materials.size
  fun material(index: Int): ImageBitmap = materials[Math.floorMod(index, materials.size)]

  fun platformTexture(kind: PlatformKind, chapterIndex: Int): ImageBitmap {
    val family = when (kind) {
      PlatformKind.ROOFTOP -> 0
      PlatformKind.BRIDGE -> 8
      PlatformKind.CRANE_MOVING -> 16
      PlatformKind.FIRE_ESCAPE -> 24
      PlatformKind.WALL_PILLAR -> 32
      PlatformKind.HAZARD_ELECTRIC -> 40
      PlatformKind.LADDER -> 48
      PlatformKind.PIPE_WALKWAY -> 56
    }
    return material(family + (chapterIndex - 1) * 3)
  }

  fun obstacleTexture(kind: ObstacleKind, chapterIndex: Int): ImageBitmap {
    val family = when (kind) {
      ObstacleKind.VAULT_BARRIER -> 64
      ObstacleKind.HIGH_CLIMB_BLOCK -> 16
      ObstacleKind.SLIDE_OVERHEAD -> 88
      ObstacleKind.BREAKABLE_CRATE -> 24
      ObstacleKind.EXPLOSIVE_CANISTER -> 32
    }
    return material(family + (chapterIndex - 1) * 2)
  }

  fun weaponTexture(type: WeaponType): ImageBitmap {
    val family = when (type) {
      WeaponType.UNARMED -> 64
      WeaponType.SHORT_BLADE -> 72
      WeaponType.COMBAT_SWORD -> 80
      WeaponType.LONG_STAFF -> 88
      WeaponType.ENERGY_WEAPON -> 96
    }
    return material(family)
  }

  companion object {
    const val TEXTURE_COUNT = 100
    fun load(resources: Resources): GameTextureLibrary {
      val ids = intArrayOf(
        R.drawable.mat_001,
        R.drawable.mat_002,
        R.drawable.mat_003,
        R.drawable.mat_004,
        R.drawable.mat_005,
        R.drawable.mat_006,
        R.drawable.mat_007,
        R.drawable.mat_008,
        R.drawable.mat_009,
        R.drawable.mat_010,
        R.drawable.mat_011,
        R.drawable.mat_012,
        R.drawable.mat_013,
        R.drawable.mat_014,
        R.drawable.mat_015,
        R.drawable.mat_016,
        R.drawable.mat_017,
        R.drawable.mat_018,
        R.drawable.mat_019,
        R.drawable.mat_020,
        R.drawable.mat_021,
        R.drawable.mat_022,
        R.drawable.mat_023,
        R.drawable.mat_024,
        R.drawable.mat_025,
        R.drawable.mat_026,
        R.drawable.mat_027,
        R.drawable.mat_028,
        R.drawable.mat_029,
        R.drawable.mat_030,
        R.drawable.mat_031,
        R.drawable.mat_032,
        R.drawable.mat_033,
        R.drawable.mat_034,
        R.drawable.mat_035,
        R.drawable.mat_036,
        R.drawable.mat_037,
        R.drawable.mat_038,
        R.drawable.mat_039,
        R.drawable.mat_040,
        R.drawable.mat_041,
        R.drawable.mat_042,
        R.drawable.mat_043,
        R.drawable.mat_044,
        R.drawable.mat_045,
        R.drawable.mat_046,
        R.drawable.mat_047,
        R.drawable.mat_048,
        R.drawable.mat_049,
        R.drawable.mat_050,
        R.drawable.mat_051,
        R.drawable.mat_052,
        R.drawable.mat_053,
        R.drawable.mat_054,
        R.drawable.mat_055,
        R.drawable.mat_056,
        R.drawable.mat_057,
        R.drawable.mat_058,
        R.drawable.mat_059,
        R.drawable.mat_060,
        R.drawable.mat_061,
        R.drawable.mat_062,
        R.drawable.mat_063,
        R.drawable.mat_064,
        R.drawable.mat_065,
        R.drawable.mat_066,
        R.drawable.mat_067,
        R.drawable.mat_068,
        R.drawable.mat_069,
        R.drawable.mat_070,
        R.drawable.mat_071,
        R.drawable.mat_072,
        R.drawable.mat_073,
        R.drawable.mat_074,
        R.drawable.mat_075,
        R.drawable.mat_076,
        R.drawable.mat_077,
        R.drawable.mat_078,
        R.drawable.mat_079,
        R.drawable.mat_080,
        R.drawable.mat_081,
        R.drawable.mat_082,
        R.drawable.mat_083,
        R.drawable.mat_084,
        R.drawable.mat_085,
        R.drawable.mat_086,
        R.drawable.mat_087,
        R.drawable.mat_088,
        R.drawable.mat_089,
        R.drawable.mat_090,
        R.drawable.mat_091,
        R.drawable.mat_092,
        R.drawable.mat_093,
        R.drawable.mat_094,
        R.drawable.mat_095,
        R.drawable.mat_096,
        R.drawable.mat_097,
        R.drawable.mat_098,
        R.drawable.mat_099,
        R.drawable.mat_100
      )
      val images = ids.map { id ->
        val drawable = ResourcesCompat.getDrawable(resources, id, null)
          ?: error("Missing SHADOW texture drawable: $id")
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, 64, 64)
        drawable.draw(AndroidCanvas(bitmap))
        bitmap.asImageBitmap()
      }
      return GameTextureLibrary(images)
    }
  }
}

/** Repeats a texture tile through a clipped polygon, preserving the projected shape. */
fun DrawScope.drawMaterialTexture(path: Path, image: ImageBitmap, bounds: Rect, alpha: Float = 0.36f, tileSize: Float = 64f) {
  if (bounds.width <= 0f || bounds.height <= 0f || alpha <= 0f) return
  val tile = tileSize.coerceAtLeast(16f)
  clipPath(path) {
    var y = floor(bounds.top / tile) * tile
    while (y < bounds.bottom) {
      var x = floor(bounds.left / tile) * tile
      while (x < bounds.right) {
        drawImage(image, topLeft = Offset(x, y), alpha = alpha.coerceIn(0f, 1f))
        x += tile
      }
      y += tile
    }
  }
}
