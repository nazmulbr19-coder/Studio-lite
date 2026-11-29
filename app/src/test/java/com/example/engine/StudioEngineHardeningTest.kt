package com.example.engine

import com.example.ui.editor.computeUdim2LayoutRect
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioEngineHardeningTest {

  @Test
  fun viewportMath_snappingAndRotation_followRobloxStudAndDegreeRules() {
    assertEquals(1.0f, ViewportMath3D.snapValue(1.24f, 1.0f), 1e-4f)
    assertEquals(1.5f, ViewportMath3D.snapValue(1.31f, 0.5f), 1e-4f)
    assertEquals(45.0f, ViewportMath3D.snapValue(41.0f, 15.0f), 1e-4f)

    val rotatedVec = ViewportMath3D.rotateVectorAroundAxis(Vector3(1f, 0f, 0f), Vector3(0f, 1f, 0f), 90f)
    assertEquals(0f, rotatedVec.x, 1e-4f)
    assertEquals(0f, rotatedVec.y, 1e-4f)
    assertEquals(-1f, rotatedVec.z, 1e-4f)

    val rotatedOrient = ViewportMath3D.rotateOrientationAroundWorldAxis(Vector3.Zero, Vector3(0f, 1f, 0f), 90f)
    assertEquals(90f, rotatedOrient.y, 1e-3f)
  }

  @Test
  fun viewportMath_faceAnchoredScaleAndSatObbOverlap_areAccurate() {
    val orig =
      RobloxInstance(
        className = "Part",
        name = "Block",
        position = Vector3(0f, 2f, 0f),
        size = Vector3(4f, 2f, 2f),
      )
    val deltaX = 3f
    val resized =
      orig.copy(
        size = Vector3(orig.size.x + deltaX, orig.size.y, orig.size.z),
        position = orig.position + Vector3(deltaX * 0.5f, 0f, 0f),
      )
    assertEquals(-2f, resized.position.x - resized.size.x * 0.5f, 1e-4f)
    assertEquals(5f, resized.position.x + resized.size.x * 0.5f, 1e-4f)

    val overlapping =
      RobloxInstance(
        className = "Part",
        name = "Overlap",
        position = Vector3(4.5f, 2f, 0f),
        size = Vector3(2f, 2f, 2f),
      )
    val separated =
      RobloxInstance(
        className = "Part",
        name = "Separate",
        position = Vector3(7.0f, 2f, 0f),
        size = Vector3(2f, 2f, 2f),
      )
    assertTrue(ViewportMath3D.obbsOverlap(resized, overlapping))
    assertFalse(ViewportMath3D.obbsOverlap(resized, separated))
  }

  @Test
  fun guiOverlay_udim2AndAnchorPoint_computeExactScreenBounds() {
    val rect =
      computeUdim2LayoutRect(
        sizeRaw = "{0.5, 20}, {0.25, -10}",
        posRaw = "{0.5, 0}, {0.5, 0}",
        anchorRaw = "0.5, 0.5",
        parentWidthDp = 400f,
        parentHeightDp = 200f,
      )
    assertEquals(220f, rect.widthDp, 1e-3f)
    assertEquals(40f, rect.heightDp, 1e-3f)
    assertEquals(90f, rect.leftDp, 1e-3f)
    assertEquals(80f, rect.topDp, 1e-3f)
  }

  @Test
  fun rbxFileCodec_roundTripsBinaryAndXmlAndHandlesCorruptedChunksSafely() {
    val doc = PlaceDocument(title = "RoundTrip", rootServices = PlaceTemplates.create(PlaceTemplateType.Baseplate))
    val xmlBytes = RbxFileCodec.serializePlaceToXml(doc).toByteArray(Charsets.UTF_8)
    val xmlLoaded = RbxFileCodec.loadPlace(xmlBytes, "roundtrip.rbxlx")
    assertTrue(xmlLoaded is RbxFileCodec.LoadResult.Success)
    val xmlSuccess = xmlLoaded as RbxFileCodec.LoadResult.Success
    assertNotNull(DataModelTreeOps.findById(xmlSuccess.services, "SVC_Workspace"))

    val binBytes = RbxFileCodec.serializePlaceToBinary(doc)
    assertTrue(RbxFileCodec.isBinaryFormat(binBytes))
    val binLoaded = RbxFileCodec.loadPlace(binBytes, "roundtrip.rbxl")
    assertTrue(binLoaded is RbxFileCodec.LoadResult.Success)

    // Empty, bad magic, truncated binary, invalid XML
    assertTrue(RbxFileCodec.loadPlace(ByteArray(0), "empty.rbxl") is RbxFileCodec.LoadResult.Error)
    assertTrue(RbxFileCodec.loadPlace("<notxml".toByteArray(), "broken.rbxlx") is RbxFileCodec.LoadResult.Error)
    assertTrue(RbxFileCodec.loadPlace(binBytes.copyOf(20), "truncated.rbxl") is RbxFileCodec.LoadResult.Error)

    // Corrupt header class count (> 100,000 limit)
    val corruptHeader = binBytes.copyOf()
    ByteBuffer.wrap(corruptHeader).order(ByteOrder.LITTLE_ENDIAN).putInt(16, 999_999_999)
    val corruptHeaderRes = RbxFileCodec.loadPlace(corruptHeader, "bad_header.rbxl")
    assertTrue(corruptHeaderRes is RbxFileCodec.LoadResult.Error)

    // Corrupt chunk compressed length at offset 36
    val corruptChunk = binBytes.copyOf()
    ByteBuffer.wrap(corruptChunk).order(ByteOrder.LITTLE_ENDIAN).putInt(36, 128_000_000)
    val corruptChunkRes = RbxFileCodec.loadPlace(corruptChunk, "bad_chunk.rbxl")
    assertTrue(corruptChunkRes is RbxFileCodec.LoadResult.Error)
  }

  @Test
  fun baseplateTextureChild_presenceAndRemoval_updatesTreeCleanly() {
    val services = PlaceTemplates.create(PlaceTemplateType.Baseplate)
    val baseplateBefore = DataModelTreeOps.findById(services, "OBJ_Baseplate")
    assertNotNull(baseplateBefore)
    assertTrue(baseplateBefore!!.children.any { it.className == "Texture" })

    val updated = DataModelTreeOps.removeNode(services, "OBJ_BaseplateTexture")
    val baseplateAfter = DataModelTreeOps.findById(updated, "OBJ_Baseplate")
    assertNotNull(baseplateAfter)
    assertNull(baseplateAfter!!.children.firstOrNull { it.className == "Texture" })
  }
}
