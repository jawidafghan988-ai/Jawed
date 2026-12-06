package com.example.game.renderer

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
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
      val atlas = BitmapFactory.decodeResource(resources, R.drawable.shadow_material_atlas)
        ?: error("Missing SHADOW raster texture atlas")
      require(atlas.width >= 640 && atlas.height >= 640) { "SHADOW texture atlas must be 640 x 640 or larger" }
      val images = (0 until TEXTURE_COUNT).map { index ->
        Bitmap.createBitmap(atlas, (index % 10) * 64, (index / 10) * 64, 64, 64).asImageBitmap()
      }
      atlas.recycle()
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
