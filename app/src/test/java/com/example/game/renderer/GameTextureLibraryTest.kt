package com.example.game.renderer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameTextureLibraryTest {
  @Test fun textureCatalogContainsOneThousandMaterials() {
    assertEquals(1000, GameTextureLibrary.TEXTURE_COUNT)
  }

  @Test fun materialPathsAreStableAndWrapIndices() {
    assertEquals("game/art/materials/mat_0000.png", GameTextureLibrary.materialAssetPath(0))
    assertEquals("game/art/materials/mat_0999.png", GameTextureLibrary.materialAssetPath(999))
    assertEquals("game/art/materials/mat_0000.png", GameTextureLibrary.materialAssetPath(1000))
    assertEquals("game/art/materials/mat_0999.png", GameTextureLibrary.materialAssetPath(-1))
  }
}
