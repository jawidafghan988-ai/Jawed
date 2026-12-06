package com.example.game.renderer

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import com.example.game.model.ObstacleKind
import com.example.game.model.PlatformKind
import com.example.game.model.WeaponType
import kotlin.math.floor

/**
 * Lazy, bounded cache for the 1,000 SHADOW material assets.
 * Only textures actually requested by visible world geometry are decoded.
 */
class GameTextureLibrary private constructor(private val assets: AssetManager) {
  private val cache = object : LruCache<Int, ImageBitmap>(CACHE_CAPACITY) {
    override fun sizeOf(key: Int, value: ImageBitmap): Int = TILE_BYTES_KB
  }

  val materialCount: Int get() = TEXTURE_COUNT

  @Synchronized
  fun material(index: Int): ImageBitmap {
    val id = Math.floorMod(index, TEXTURE_COUNT)
    cache.get(id)?.let { return it }
    val bitmap = assets.open(materialAssetPath(id)).use { stream ->
      BitmapFactory.decodeStream(stream)
        ?: error("Unable to decode SHADOW material $id")
    }
    require(bitmap.width == TILE_SIZE && bitmap.height == TILE_SIZE) {
      "SHADOW material $id must be $TILE_SIZE x $TILE_SIZE"
    }
    val image = bitmap.asImageBitmap()
    cache.put(id, image)
    return image
  }

  fun platformTexture(kind: PlatformKind, chapterIndex: Int): ImageBitmap {
    val family = when (kind) {
      PlatformKind.ROOFTOP -> 0
      PlatformKind.BRIDGE -> 1
      PlatformKind.CRANE_MOVING -> 2
      PlatformKind.FIRE_ESCAPE -> 3
      PlatformKind.WALL_PILLAR -> 4
      PlatformKind.HAZARD_ELECTRIC -> 5
      PlatformKind.LADDER -> 6
      PlatformKind.PIPE_WALKWAY -> 7
    }
    return material(family * 120 + Math.floorMod(chapterIndex - 1, 8) * 13)
  }

  fun obstacleTexture(kind: ObstacleKind, chapterIndex: Int): ImageBitmap {
    val family = when (kind) {
      ObstacleKind.VAULT_BARRIER -> 8
      ObstacleKind.HIGH_CLIMB_BLOCK -> 9
      ObstacleKind.SLIDE_OVERHEAD -> 10
      ObstacleKind.BREAKABLE_CRATE -> 11
      ObstacleKind.EXPLOSIVE_CANISTER -> 12
    }
    return material(family * 64 + Math.floorMod(chapterIndex - 1, 8) * 7)
  }

  fun weaponTexture(type: WeaponType): ImageBitmap {
    val family = when (type) {
      WeaponType.UNARMED -> 13
      WeaponType.SHORT_BLADE -> 14
      WeaponType.COMBAT_SWORD -> 15
      WeaponType.LONG_STAFF -> 16
      WeaponType.ENERGY_WEAPON -> 17
    }
    return material(850 + (family - 13) * 24)
  }

  companion object {
    const val TEXTURE_COUNT = 1000
    const val TILE_SIZE = 64
    private const val CACHE_CAPACITY = 128
    private const val TILE_BYTES_KB = 16

    fun materialAssetPath(index: Int): String =
      "game/art/materials/mat_${String.format(java.util.Locale.ROOT, "%04d", Math.floorMod(index, TEXTURE_COUNT))}.png"

    fun load(assets: AssetManager): GameTextureLibrary = GameTextureLibrary(assets)
  }
}

/** Repeats a material tile through a clipped polygon without changing collision geometry. */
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
