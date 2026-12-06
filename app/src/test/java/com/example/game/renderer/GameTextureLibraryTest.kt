package com.example.game.renderer

import org.junit.Assert.assertEquals
import org.junit.Test

class GameTextureLibraryTest {
  @Test fun textureCatalogContainsOneThousandMaterials() {
    assertEquals(1000, GameTextureLibrary.TEXTURE_COUNT)
  }

  @Test fun materialPacksCoverTheCatalog() {
    assertEquals("game/art/materials/material_pack_00.zip", GameTextureLibrary.packAssetPath(0))
    assertEquals("game/art/materials/material_pack_09.zip", GameTextureLibrary.packAssetPath(9))
    assertEquals("game/art/materials/material_pack_00.zip", GameTextureLibrary.packAssetPath(10))
  }
}
