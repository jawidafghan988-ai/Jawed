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
import java.util.zip.ZipInputStream
import kotlin.math.floor

/** Lazy, bounded cache for 1,000 unique materials stored in ten 100-file packs. */
class GameTextureLibrary private constructor(private val assets: AssetManager) {
  private val cache = object : LruCache<Int, ImageBitmap>(TEXTURE_COUNT * TILE_BYTES_KB) {
    override fun sizeOf(key: Int, value: ImageBitmap): Int = TILE_BYTES_KB
  }
  private val loadedPacks = HashSet<Int>()

  val materialCount: Int get() = TEXTURE_COUNT

  @Synchronized
  fun material(index: Int): ImageBitmap {
    val id = Math.floorMod(index, TEXTURE_COUNT)
    cache.get(id)?.let { return it }
    loadPack(id / PACK_SIZE)
    return cache.get(id) ?: error("Missing SHADOW material $id in its pack")
  }

  private fun loadPack(pack: Int) {
    if (!loadedPacks.add(pack)) return
    val path = packAssetPath(pack)
    try {
      ZipInputStream(assets.open(path)).use { zip ->
        while (true) {
          val entry = zip.nextEntry ?: break
          if (!entry.isDirectory && entry.name.endsWith(".png")) {
            val bytes = zip.readBytes()
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
              ?: error("Unable to decode ${entry.name}")
            require(bitmap.width == TILE_SIZE && bitmap.height == TILE_SIZE) {
              "SHADOW material ${entry.name} must be $TILE_SIZE x $TILE_SIZE"
            }
            cache.put(entry.name.removePrefix("mat_").removeSuffix(".png").toInt(), bitmap.asImageBitmap())
          }
          zip.closeEntry()
        }
      }
    } catch (error: Throwable) {
      loadedPacks.remove(pack)
      throw error
    }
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
    const val TILE_SIZE = 32
    const val PACK_SIZE = 100
    private const val TILE_BYTES_KB = 4

    fun packAssetPath(pack: Int): String =
      "game/art/materials/material_pack_${String.format(java.util.Locale.ROOT, "%02d", Math.floorMod(pack, 10))}.zip"

    fun load(assets: AssetManager): GameTextureLibrary = GameTextureLibrary(assets)
  }
}

/** Repeats a material tile through a clipped polygon without changing collision geometry. */
fun DrawScope.drawMaterialTexture(path: Path, image: ImageBitmap, bounds: Rect, alpha: Float = 0.36f, tileSize: Float = 32f) {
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
