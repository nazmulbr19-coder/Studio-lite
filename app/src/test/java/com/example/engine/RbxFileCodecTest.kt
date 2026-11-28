package com.example.engine

import com.github.luben.zstd.Zstd
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RbxFileCodecTest {

  private fun buildRichSampleDocument(): PlaceDocument {
    val baseServices = PlaceTemplates.create(PlaceTemplateType.Baseplate)
    val partA =
      RobloxInstance(
        id = "PART_A",
        className = "Part",
        name = "RotatedBlock",
        position = Vector3(12.5f, 8.25f, -4f),
        size = Vector3(6f, 2f, 4f),
        orientation = Vector3(15f, 45f, -30f),
        color = BrickColor.fromName("Bright red").color3,
        brickColorName = BrickColor.fromName("Bright red").name,
        material = RobloxMaterial.Neon,
        transparency = 0.25f,
        anchored = true,
        canCollide = false,
        topSurface = SurfaceType.Studs,
        bottomSurface = SurfaceType.Inlet,
      )
    val partB =
      RobloxInstance(
        id = "PART_B",
        className = "WedgePart",
        name = "RampWedge",
        position = Vector3(18f, 4f, -4f),
        size = Vector3(4f, 4f, 6f),
        color = BrickColor.BrightBlue.color3,
        brickColorName = BrickColor.BrightBlue.name,
        material = RobloxMaterial.SmoothPlastic,
        anchored = true,
      )
    val weld =
      RobloxInstance(
        id = "WELD_AB",
        className = "WeldConstraint",
        name = "WeldAtoB",
        attributes =
          mapOf(
            "Enabled" to "true",
            "Part0Id" to partA.id,
            "Part1Id" to partB.id,
            "Part0" to partA.name,
            "Part1" to partB.name,
          ),
      )
    val emitter =
      RobloxInstance(
        id = "EMIT_1",
        className = "ParticleEmitter",
        name = "Sparks",
        attributes = mapOf("Enabled" to "true", "Rate" to "35"),
      )
    val attachedPartA = partA.copy(children = listOf(weld, emitter))
    val model =
      RobloxInstance(
        id = "MODEL_1",
        className = "Model",
        name = "TestAssembly",
        children = listOf(attachedPartA, partB),
      )

    val label =
      RobloxInstance(
        id = "UI_LABEL",
        className = "TextLabel",
        name = "HudTitle",
        attributes =
          mapOf(
            "Text" to "Mobile Studio & <Roblox>",
            "Size" to "{0.4, 10}, {0.1, 20}",
            "Position" to "{0.5, 0}, {0.05, 0}",
            "AnchorPoint" to "0.5, 0",
            "TextSize" to "24",
            "BackgroundColor3" to "30, 144, 255",
            "TextColor3" to "255, 255, 255",
          ),
      )
    val screenGui =
      RobloxInstance(
        id = "UI_SCREEN",
        className = "ScreenGui",
        name = "MainHud",
        children = listOf(label),
      )
    val script =
      RobloxInstance(
        id = "SCRIPT_1",
        className = "Script",
        name = "GameLoop",
        attributes =
          mapOf(
            "Source" to "local ws = game:GetService(\"Workspace\")\nprint(\"Gravity:\", ws.Gravity)\n-- ]]>",
          ),
      )

    var tree = DataModelTreeOps.addChild(baseServices, "SVC_Workspace", model)
    tree = DataModelTreeOps.addChild(tree, "SVC_StarterGui", screenGui)
    tree = DataModelTreeOps.addChild(tree, "SVC_ServerScriptService", script)

    val ws = DataModelTreeOps.findService(tree, "Workspace")!!
    tree =
      DataModelTreeOps.updateNode(tree, ws.id) {
        it.copy(attributes = it.attributes + ("Gravity" to "120.5"))
      }
    val sp = DataModelTreeOps.findService(tree, "StarterPlayer")!!
    tree =
      DataModelTreeOps.updateNode(tree, sp.id) {
        it.copy(
          attributes =
            it.attributes +
              mapOf("CharacterWalkSpeed" to "24", "CharacterJumpPower" to "65")
        )
      }

    return PlaceDocument(
      title = "CodecTestPlace",
      gravity = 120.5f,
      walkSpeed = 24f,
      jumpPower = 65f,
      rootServices = tree,
    )
  }

  @Test
  fun binaryPlaceRoundTripPreservesHierarchyPropertiesRefsAndSettings() {
    val doc = buildRichSampleDocument()
    val rbxlBytes = RbxFileCodec.serializePlaceToBinary(doc)

    assertTrue(RbxFileCodec.isBinaryFormat(rbxlBytes))
    val result = RbxFileCodec.loadPlace(rbxlBytes, "CodecTestPlace.rbxl")
    assertTrue("Expected LoadResult.Success, got $result", result is RbxFileCodec.LoadResult.Success)
    val loaded = result as RbxFileCodec.LoadResult.Success
    assertFalse(loaded.isModelFile)
    assertEquals(120.5f, loaded.gravity, 0.05f)
    assertEquals(24f, loaded.walkSpeed, 0.05f)
    assertEquals(65f, loaded.jumpPower, 0.05f)

    val ws = DataModelTreeOps.findService(loaded.services, "Workspace")
    assertNotNull(ws)
    val model = ws!!.children.firstOrNull { it.name == "TestAssembly" }
    assertNotNull(model)
    assertEquals("Model", model!!.className)

    val partA = model.children.firstOrNull { it.name == "RotatedBlock" }
    assertNotNull(partA)
    assertEquals(12.5f, partA!!.position.x, 0.01f)
    assertEquals(8.25f, partA.position.y, 0.01f)
    assertEquals(-4f, partA.position.z, 0.01f)
    assertEquals(6f, partA.size.x, 0.01f)
    assertEquals(15f, partA.orientation.x, 0.3f)
    assertEquals(45f, partA.orientation.y, 0.3f)
    assertEquals(-30f, partA.orientation.z, 0.3f)
    assertEquals(RobloxMaterial.Neon, partA.material)
    assertEquals(0.25f, partA.transparency, 0.01f)
    assertTrue(partA.anchored)
    assertFalse(partA.canCollide)
    assertEquals(SurfaceType.Studs, partA.topSurface)
    assertEquals(SurfaceType.Inlet, partA.bottomSurface)

    val weld = partA.children.firstOrNull { it.className == "WeldConstraint" }
    assertNotNull(weld)
    assertEquals("RotatedBlock", weld!!.attributes["Part0"])
    assertEquals("RampWedge", weld.attributes["Part1"])
    assertFalse(weld.attributes["Part0Id"].isNullOrBlank())
    assertFalse(weld.attributes["Part1Id"].isNullOrBlank())

    val script =
      DataModelTreeOps.findService(loaded.services, "ServerScriptService")
        ?.children
        ?.firstOrNull { it.className == "Script" }
    assertNotNull(script)
    assertTrue(script!!.attributes["Source"].orEmpty().contains("ws.Gravity"))

    val hudLabel =
      DataModelTreeOps.findService(loaded.services, "StarterGui")
        ?.children
        ?.firstOrNull { it.className == "ScreenGui" }
        ?.children
        ?.firstOrNull { it.className == "TextLabel" }
    assertNotNull(hudLabel)
    assertEquals("Mobile Studio & <Roblox>", hudLabel!!.attributes["Text"])
    assertTrue(hudLabel.attributes["Size"].orEmpty().contains("0.4"))
  }

  @Test
  fun binaryAndXmlModelRoundTripPreservesRootAndChildren() {
    val doc = buildRichSampleDocument()
    val ws = DataModelTreeOps.findService(doc.rootServices, "Workspace")!!
    val model = ws.children.first { it.name == "TestAssembly" }

    val rbxmBytes = RbxFileCodec.serializeInstancesToBinary(listOf(model))
    val rbxmResult = RbxFileCodec.loadPlace(rbxmBytes, "TestAssembly.rbxm")
    assertTrue(rbxmResult is RbxFileCodec.LoadResult.Success)
    val loadedBinModel = rbxmResult as RbxFileCodec.LoadResult.Success
    assertTrue(loadedBinModel.isModelFile)
    assertEquals(1, loadedBinModel.rawRoots.size)
    assertEquals("TestAssembly", loadedBinModel.rawRoots.first().name)
    assertEquals(2, loadedBinModel.rawRoots.first().children.size)

    val rbxmxBytes = RbxFileCodec.serializeInstancesToXml(listOf(model)).toByteArray(Charsets.UTF_8)
    val rbxmxResult = RbxFileCodec.loadPlace(rbxmxBytes, "TestAssembly.rbxmx")
    assertTrue(rbxmxResult is RbxFileCodec.LoadResult.Success)
    val loadedXmlModel = rbxmxResult as RbxFileCodec.LoadResult.Success
    assertTrue(loadedXmlModel.isModelFile)
    assertEquals("TestAssembly", loadedXmlModel.rawRoots.first().name)
    val xmlPart = loadedXmlModel.rawRoots.first().children.first { it.name == "RotatedBlock" }
    assertEquals(15f, xmlPart.orientation.x, 0.35f)
    assertEquals(45f, xmlPart.orientation.y, 0.35f)
    assertEquals(-30f, xmlPart.orientation.z, 0.35f)
  }

  @Test
  fun xmlPlaceRoundTripPreservesPropertiesRefsScriptsAndGravity() {
    val doc = buildRichSampleDocument()
    val xmlText = RbxFileCodec.serializePlaceToXml(doc)
    val result = RbxFileCodec.loadPlace(xmlText.toByteArray(Charsets.UTF_8), "CodecTestPlace.rbxlx")
    assertTrue("Expected LoadResult.Success, got $result", result is RbxFileCodec.LoadResult.Success)
    val loaded = result as RbxFileCodec.LoadResult.Success
    assertFalse(loaded.isModelFile)
    assertEquals(120.5f, loaded.gravity, 0.05f)
    assertEquals(24f, loaded.walkSpeed, 0.05f)
    assertEquals(65f, loaded.jumpPower, 0.05f)

    val ws = DataModelTreeOps.findService(loaded.services, "Workspace")!!
    val model = ws.children.first { it.name == "TestAssembly" }
    val partA = model.children.first { it.name == "RotatedBlock" }
    assertEquals(12.5f, partA.position.x, 0.01f)
    assertTrue(abs(partA.orientation.y - 45f) < 0.4f)

    val weld = partA.children.first { it.className == "WeldConstraint" }
    assertEquals("RotatedBlock", weld.attributes["Part0"])
    assertEquals("RampWedge", weld.attributes["Part1"])

    val script =
      DataModelTreeOps.findService(loaded.services, "ServerScriptService")!!
        .children
        .first { it.className == "Script" }
    assertTrue(script.attributes["Source"].orEmpty().contains("]]>") || script.attributes["Source"].orEmpty().contains("ws.Gravity"))
  }

  @Test
  fun decodesZstdCompressedAndUncompressedBinaryChunks() {
    val doc = buildRichSampleDocument()
    val lz4Bytes = RbxFileCodec.serializePlaceToBinary(doc)

    // Re-encode every non-END chunk payload into Zstd-compressed chunks to verify Zstd decoder path
    val rebuilt = recompressBinaryChunksWithZstd(lz4Bytes)
    val result = RbxFileCodec.loadPlace(rebuilt, "ZstdPlace.rbxl")
    assertTrue("Expected Zstd LoadResult.Success, got $result", result is RbxFileCodec.LoadResult.Success)
    val loaded = result as RbxFileCodec.LoadResult.Success
    val ws = DataModelTreeOps.findService(loaded.services, "Workspace")!!
    assertNotNull(ws.children.firstOrNull { it.name == "TestAssembly" })
    assertEquals(120.5f, loaded.gravity, 0.05f)
  }

  private fun recompressBinaryChunksWithZstd(rbxlBytes: ByteArray): ByteArray {
    val lz4 = net.jpountz.lz4.LZ4Factory.fastestInstance().fastDecompressor()
    val out = ByteArrayOutputStream()
    out.write(rbxlBytes, 0, 32)
    var pos = 32
    while (pos + 16 <= rbxlBytes.size) {
      val hdr = ByteBuffer.wrap(rbxlBytes, pos, 16).order(ByteOrder.LITTLE_ENDIAN)
      val nameBytes = ByteArray(4)
      hdr.get(nameBytes)
      val name = String(nameBytes, Charsets.US_ASCII)
      val compLen = hdr.int
      val uncompLen = hdr.int
      val reserved = hdr.int
      pos += 16

      if (name == "END\u0000") {
        val len = if (compLen == 0) uncompLen else compLen
        val endChunkHdr =
          ByteBuffer.allocate(16)
            .order(ByteOrder.LITTLE_ENDIAN)
            .put(nameBytes)
            .putInt(compLen)
            .putInt(uncompLen)
            .putInt(reserved)
            .array()
        out.write(endChunkHdr)
        if (len > 0) out.write(rbxlBytes, pos, len)
        break
      }

      val rawPayload =
        if (compLen == 0) {
          rbxlBytes.copyOfRange(pos, pos + uncompLen)
        } else {
          val compressed = rbxlBytes.copyOfRange(pos, pos + compLen)
          ByteArray(uncompLen).also { dest -> lz4.decompress(compressed, 0, dest, 0, uncompLen) }
        }
      pos += if (compLen == 0) uncompLen else compLen

      val zstdCompressed = Zstd.compress(rawPayload)
      val newHdr =
        ByteBuffer.allocate(16)
          .order(ByteOrder.LITTLE_ENDIAN)
          .put(nameBytes)
          .putInt(zstdCompressed.size)
          .putInt(rawPayload.size)
          .putInt(0)
          .array()
      out.write(newHdr)
      out.write(zstdCompressed)
    }
    return out.toByteArray()
  }
}
