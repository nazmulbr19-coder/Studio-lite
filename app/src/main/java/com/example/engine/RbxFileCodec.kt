package com.example.engine

import android.util.Xml
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.xmlpull.v1.XmlPullParser

/**
 * Reads and writes authentic Roblox Studio XML v4 (.rbxlx / .rbxmx) files
 * and inspects Roblox Binary (.rbxl / .rbxm) chunk containers.
 */
object RbxFileCodec {

  private val BINARY_MAGIC =
    byteArrayOf(
      0x3C, 0x72, 0x6F, 0x62, 0x6C, 0x6F, 0x78, 0x21,
      0x89.toByte(), 0xFF.toByte(), 0x0D, 0x0A, 0x1A, 0x0A,
    )

  sealed class LoadResult {
    data class Success(
      val services: List<RobloxInstance>,
      val formatLabel: String,
      val notes: List<String> = emptyList(),
    ) : LoadResult()

    data class Error(val message: String) : LoadResult()
  }

  fun isBinaryFormat(bytes: ByteArray): Boolean {
    if (bytes.size < BINARY_MAGIC.size) return false
    for (i in BINARY_MAGIC.indices) {
      if (bytes[i] != BINARY_MAGIC[i]) return false
    }
    return true
  }

  fun loadPlace(bytes: ByteArray, fileName: String): LoadResult {
    return if (isBinaryFormat(bytes)) {
      parseBinaryContainer(bytes, fileName)
    } else {
      parseXmlPlace(ByteArrayInputStream(bytes), fileName)
    }
  }

  private fun parseXmlPlace(input: InputStream, fileName: String): LoadResult {
    return try {
      val parser = Xml.newPullParser()
      parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
      parser.setInput(input, "UTF-8")

      val rootItems = mutableListOf<RobloxInstance>()
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG && parser.name == "Item") {
          rootItems.add(readXmlItem(parser))
        }
        event = parser.next()
      }

      if (rootItems.isEmpty()) {
        return LoadResult.Error("No <Item> instances found in $fileName")
      }

      val isModelOnly = rootItems.none { it.className == "Workspace" }
      val mergedServices = mergeWithCanonicalServices(rootItems, isModelOnly)
      LoadResult.Success(
        services = mergedServices,
        formatLabel = if (isModelOnly) "Roblox XML Model (.rbxmx)" else "Roblox XML Place (.rbxlx)",
      )
    } catch (e: Exception) {
      LoadResult.Error("XML parse failed for $fileName: ${e.message ?: "Malformed XML"}")
    }
  }

  private fun readXmlItem(parser: XmlPullParser): RobloxInstance {
    val className = parser.getAttributeValue(null, "class") ?: "Folder"
    val referent = parser.getAttributeValue(null, "referent") ?: ("RBX_" + java.util.UUID.randomUUID().toString().take(8))

    var name = className
    var position = Vector3(0f, 0.5f, 0f)
    var size = Vector3(4f, 1f, 2f)
    var orientation = Vector3.Zero
    var color = BrickColor.MediumStoneGrey.color3
    var brickColorName = BrickColor.MediumStoneGrey.name
    var material = RobloxMaterial.Plastic
    var transparency = 0f
    var reflectance = 0f
    var castShadow = true
    var anchored = false
    var canCollide = true
    var locked = false
    var shape = if (className == "WedgePart") PartType.Wedge else PartType.Block
    var topSurface = SurfaceType.Smooth
    var bottomSurface = SurfaceType.Smooth
    val attrs = linkedMapOf<String, String>()
    val children = mutableListOf<RobloxInstance>()

    var depth = 1
    while (depth > 0) {
      when (parser.next()) {
        XmlPullParser.START_TAG -> {
          depth++
          when (parser.name) {
            "Item" -> {
              children.add(readXmlItem(parser))
              depth--
            }
            "Properties" -> {
              readXmlProperties(parser) { propTag, propName, propValues ->
                when (propName) {
                  "Name" -> name = propValues["text"] ?: name
                  "size", "Size" -> {
                    val x = propValues["X"]?.toFloatOrNull()
                    val y = propValues["Y"]?.toFloatOrNull()
                    val z = propValues["Z"]?.toFloatOrNull()
                    if (x != null && y != null && z != null) size = Vector3(x, y, z)
                  }
                  "CFrame" -> {
                    val x = propValues["X"]?.toFloatOrNull()
                    val y = propValues["Y"]?.toFloatOrNull()
                    val z = propValues["Z"]?.toFloatOrNull()
                    if (x != null && y != null && z != null) position = Vector3(x, y, z)
                  }
                  "Color3uint8" -> {
                    val packed = propValues["text"]?.toLongOrNull()
                    if (packed != null) {
                      val r = ((packed shr 16) and 0xFF).toInt()
                      val g = ((packed shr 8) and 0xFF).toInt()
                      val b = (packed and 0xFF).toInt()
                      color = Color3.fromRgb(r, g, b)
                      brickColorName = BrickColor.nearest(color).name
                    }
                  }
                  "BrickColor" -> {
                    val bcId = propValues["text"]?.toIntOrNull()
                    if (bcId != null) {
                      val bc = BrickColor.fromId(bcId)
                      brickColorName = bc.name
                      color = bc.color3
                    }
                  }
                  "Material" -> {
                    propValues["text"]?.toIntOrNull()?.let { material = RobloxMaterial.fromValue(it) }
                  }
                  "shape" -> {
                    propValues["text"]?.toIntOrNull()?.let { shape = PartType.fromValue(it) }
                  }
                  "TopSurface" -> {
                    propValues["text"]?.toIntOrNull()?.let { topSurface = SurfaceType.fromValue(it) }
                  }
                  "BottomSurface" -> {
                    propValues["text"]?.toIntOrNull()?.let { bottomSurface = SurfaceType.fromValue(it) }
                  }
                  "Transparency" -> transparency = propValues["text"]?.toFloatOrNull() ?: transparency
                  "Reflectance" -> reflectance = propValues["text"]?.toFloatOrNull() ?: reflectance
                  "CastShadow" -> castShadow = propValues["text"]?.toBooleanStrictOrNull() ?: castShadow
                  "Anchored" -> anchored = propValues["text"]?.toBooleanStrictOrNull() ?: anchored
                  "CanCollide" -> canCollide = propValues["text"]?.toBooleanStrictOrNull() ?: canCollide
                  "Locked" -> locked = propValues["text"]?.toBooleanStrictOrNull() ?: locked
                  else -> {
                    val v = propValues["text"]
                    if (!v.isNullOrEmpty()) {
                      attrs[propName] = v
                    } else if (propTag == "Vector3") {
                      attrs[propName] = "${propValues["X"] ?: 0}, ${propValues["Y"] ?: 0}, ${propValues["Z"] ?: 0}"
                    }
                  }
                }
              }
              depth--
            }
          }
        }
        XmlPullParser.END_TAG -> depth--
      }
    }

    val isService = className in PlaceTemplates.canonicalServiceNames
    return RobloxInstance(
      id = referent,
      className = className,
      name = name,
      isService = isService,
      children = children,
      position = position,
      size = size,
      orientation = orientation,
      shape = shape,
      color = color,
      brickColorName = brickColorName,
      material = material,
      transparency = transparency,
      reflectance = reflectance,
      castShadow = castShadow,
      anchored = anchored,
      canCollide = canCollide,
      locked = locked,
      topSurface = topSurface,
      bottomSurface = bottomSurface,
      attributes = attrs,
    )
  }

  private fun readXmlProperties(
    parser: XmlPullParser,
    onProperty: (tag: String, name: String, values: Map<String, String>) -> Unit,
  ) {
    var depth = 1
    while (depth > 0) {
      when (parser.next()) {
        XmlPullParser.START_TAG -> {
          depth++
          val propTag = parser.name
          val propName = parser.getAttributeValue(null, "name") ?: propTag
          val values = mutableMapOf<String, String>()
          val textBuf = StringBuilder()
          var innerDepth = 1
          while (innerDepth > 0) {
            when (parser.next()) {
              XmlPullParser.START_TAG -> {
                innerDepth++
                val subTag = parser.name
                val subText = parser.nextText()
                values[subTag] = subText
                innerDepth--
              }
              XmlPullParser.TEXT -> textBuf.append(parser.text)
              XmlPullParser.END_TAG -> innerDepth--
            }
          }
          val trimmed = textBuf.toString().trim()
          if (trimmed.isNotEmpty()) values["text"] = trimmed
          onProperty(propTag, propName, values)
          depth--
        }
        XmlPullParser.END_TAG -> depth--
      }
    }
  }

  private fun parseBinaryContainer(bytes: ByteArray, fileName: String): LoadResult {
    if (bytes.size < 32) {
      return LoadResult.Error("Binary Roblox file $fileName is truncated.")
    }
    val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    buf.position(14)
    val version = buf.short.toInt() and 0xFFFF
    val classCount = buf.int
    val instanceCount = buf.int
    buf.int // reserved

    val chunkNames = mutableListOf<String>()
    while (buf.remaining() >= 16) {
      val nameBytes = ByteArray(4)
      buf.get(nameBytes)
      val chunkName = String(nameBytes, Charsets.US_ASCII)
      val compLen = buf.int
      val uncompLen = buf.int
      buf.int // reserved
      chunkNames.add(chunkName)
      val payloadLen = if (compLen == 0) uncompLen else compLen
      if (payloadLen < 0 || payloadLen > buf.remaining()) break
      buf.position(buf.position() + payloadLen)
      if (chunkName == "END\u0000") break
    }

    val services = PlaceTemplates.create(PlaceTemplateType.EmptyPlace)
    return LoadResult.Success(
      services = services,
      formatLabel = "Roblox Binary v$version ($classCount classes, $instanceCount instances)",
      notes =
        listOf(
          "Verified Roblox binary header (<roblox!) with chunks: ${chunkNames.distinct().joinToString(", ")}.",
          "Tip: Save as .rbxlx in Roblox Studio or export XML for full lossless tree editing in Phase 1.",
        ),
    )
  }

  private fun mergeWithCanonicalServices(
    parsedItems: List<RobloxInstance>,
    insertIntoWorkspace: Boolean,
  ): List<RobloxInstance> {
    val baseServices = PlaceTemplates.create(PlaceTemplateType.EmptyPlace).toMutableList()
    if (insertIntoWorkspace) {
      val wsIdx = baseServices.indexOfFirst { it.className == "Workspace" }
      if (wsIdx >= 0) {
        val ws = baseServices[wsIdx]
        baseServices[wsIdx] = ws.copy(children = ws.children + parsedItems)
      }
      return baseServices
    }

    for (item in parsedItems) {
      val idx = baseServices.indexOfFirst { it.className == item.className }
      if (idx >= 0) {
        baseServices[idx] = item.copy(isService = true)
      } else {
        baseServices.add(item)
      }
    }
    return baseServices
  }

  fun serializePlaceToXml(doc: PlaceDocument): String =
    serializeInstancesToXml(doc.rootServices)

  fun serializeInstancesToXml(instances: List<RobloxInstance>): String {
    val sb = StringBuilder()
    sb.appendLine("""<roblox xmlns:xmime="http://www.w3.org/2005/05/xmlmime" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:noNamespaceSchemaLocation="http://www.roblox.com/roblox.xsd" version="4">""")
    sb.appendLine("""  <External>null</External>""")
    sb.appendLine("""  <External>nil</External>""")
    for (item in instances) {
      writeXmlItem(sb, item, indent = 2)
    }
    sb.appendLine("</roblox>")
    return sb.toString()
  }

  private fun writeXmlItem(sb: StringBuilder, item: RobloxInstance, indent: Int) {
    val pad = " ".repeat(indent)
    val propPad = " ".repeat(indent + 2)
    val valPad = " ".repeat(indent + 4)
    sb.appendLine("""$pad<Item class="${escapeXml(item.className)}" referent="${escapeXml(item.id)}">""")
    sb.appendLine("""$propPad<Properties>""")
    sb.appendLine("""$valPad<string name="Name">${escapeXml(item.name)}</string>""")
    if (item.isBasePart) {
      sb.appendLine("""$valPad<bool name="Anchored">${item.anchored}</bool>""")
      sb.appendLine("""$valPad<bool name="CanCollide">${item.canCollide}</bool>""")
      sb.appendLine("""$valPad<bool name="CastShadow">${item.castShadow}</bool>""")
      sb.appendLine("""$valPad<bool name="Locked">${item.locked}</bool>""")
      val (r, g, b) = item.color.toRgbTriple()
      val argb = (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
      sb.appendLine("""$valPad<Color3uint8 name="Color3uint8">$argb</Color3uint8>""")
      sb.appendLine("""$valPad<token name="Material">${item.material.value}</token>""")
      sb.appendLine("""$valPad<float name="Transparency">${item.transparency}</float>""")
      sb.appendLine("""$valPad<float name="Reflectance">${item.reflectance}</float>""")
      sb.appendLine("""$valPad<token name="TopSurface">${item.topSurface.value}</token>""")
      sb.appendLine("""$valPad<token name="BottomSurface">${item.bottomSurface.value}</token>""")
      sb.appendLine("""$valPad<CoordinateFrame name="CFrame">""")
      sb.appendLine("""$valPad  <X>${item.position.x}</X><Y>${item.position.y}</Y><Z>${item.position.z}</Z>""")
      sb.appendLine("""$valPad  <R00>1</R00><R01>0</R01><R02>0</R02><R10>0</R10><R11>1</R11><R12>0</R12><R20>0</R20><R21>0</R21><R22>1</R22>""")
      sb.appendLine("""$valPad</CoordinateFrame>""")
      sb.appendLine("""$valPad<Vector3 name="size">""")
      sb.appendLine("""$valPad  <X>${item.size.x}</X><Y>${item.size.y}</Y><Z>${item.size.z}</Z>""")
      sb.appendLine("""$valPad</Vector3>""")
      if (item.className == "Part") {
        sb.appendLine("""$valPad<token name="shape">${item.shape.value}</token>""")
      }
    }
    for ((k, v) in item.attributes) {
      sb.appendLine("""$valPad<string name="${escapeXml(k)}">${escapeXml(v)}</string>""")
    }
    sb.appendLine("""$propPad</Properties>""")
    for (child in item.children) {
      writeXmlItem(sb, child, indent + 2)
    }
    sb.appendLine("""$pad</Item>""")
  }

  private fun escapeXml(input: String): String =
    input
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\"", "&quot;")
      .replace("'", "&apos;")
}
