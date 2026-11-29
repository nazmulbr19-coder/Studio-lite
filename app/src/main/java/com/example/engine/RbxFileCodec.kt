package com.example.engine

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.UUID
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.round
import org.w3c.dom.Element
import org.w3c.dom.Node

/**
 * Unified Roblox Place & Model Codec (.rbxl, .rbxm, .rbxlx, .rbxmx).
 * Delegates binary containers to RbxBinaryCodec and handles XML v4 DOM parsing/serialization.
 */
object RbxFileCodec {

  sealed class LoadResult {
    data class Success(
      val services: List<RobloxInstance>,
      val rawRoots: List<RobloxInstance>,
      val isModelFile: Boolean,
      val instanceCount: Int,
      val formatLabel: String,
      val gravity: Float = 196.2f,
      val walkSpeed: Float = 16f,
      val jumpPower: Float = 50f,
      val notes: List<String> = emptyList(),
    ) : LoadResult()

    data class Error(val message: String) : LoadResult()
  }

  fun isBinaryFormat(bytes: ByteArray): Boolean = RbxBinaryCodec.isBinaryFormat(bytes)

  fun loadPlace(bytes: ByteArray, fileName: String): LoadResult {
    if (bytes.isEmpty()) {
      return LoadResult.Error("$fileName is empty.")
    }
    return if (isBinaryFormat(bytes)) {
      loadBinary(bytes, fileName)
    } else {
      parseXmlPlace(ByteArrayInputStream(bytes), fileName)
    }
  }

  private fun loadBinary(bytes: ByteArray, fileName: String): LoadResult {
    val decodedRes = RbxBinaryCodec.decode(bytes, fileName)
    return decodedRes.fold(
      onSuccess = { decoded ->
        val isModel =
          fileName.endsWith(".rbxm", ignoreCase = true) ||
            decoded.roots.none { it.className == "Workspace" }
        val merged = mergeWithCanonicalServices(decoded.roots, insertIntoWorkspace = isModel)
        val totalCount = countInstances(merged)
        val (grav, wsSpeed, wsJump) = extractPlaceSettings(merged)
        LoadResult.Success(
          services = merged,
          rawRoots = decoded.roots,
          isModelFile = isModel,
          instanceCount = totalCount,
          formatLabel =
            if (isModel) "Roblox Binary Model (.rbxm)"
            else "Roblox Binary Place v${decoded.version} (${decoded.classCount} classes, $totalCount instances)",
          gravity = grav,
          walkSpeed = wsSpeed,
          jumpPower = wsJump,
          notes = decoded.notes,
        )
      },
      onFailure = { err ->
        LoadResult.Error(err.message ?: "Binary decode failed for $fileName")
      },
    )
  }

  private fun parseXmlPlace(input: InputStream, fileName: String): LoadResult {
    return try {
      val factory = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = false
        isCoalescing = false
      }
      val doc = factory.newDocumentBuilder().parse(input)
      val rootEl = doc.documentElement ?: return LoadResult.Error("Empty XML document in $fileName")

      val idByReferent = HashMap<String, String>()
      val nameByReferent = HashMap<String, String>()
      val pendingRefs = mutableListOf<Triple<String, String, String>>() // ownerStableId, propName, targetReferent
      val rootItems = mutableListOf<RobloxInstance>()

      val children = rootEl.childNodes
      for (i in 0 until children.length) {
        val node = children.item(i)
        if (node.nodeType == Node.ELEMENT_NODE && (node as Element).tagName == "Item") {
          rootItems.add(readXmlElement(node, idByReferent, nameByReferent, pendingRefs))
        }
      }

      if (rootItems.isEmpty()) {
        return LoadResult.Error("No <Item> instances found in $fileName")
      }

      val resolvedRoots =
        if (pendingRefs.isNotEmpty()) {
          resolveXmlRefs(rootItems, idByReferent, nameByReferent, pendingRefs)
        } else {
          rootItems
        }

      val isModel =
        fileName.endsWith(".rbxmx", ignoreCase = true) ||
          resolvedRoots.none { it.className == "Workspace" }
      val mergedServices = mergeWithCanonicalServices(resolvedRoots, insertIntoWorkspace = isModel)
      val totalCount = countInstances(mergedServices)
      val (grav, wsSpeed, wsJump) = extractPlaceSettings(mergedServices)

      LoadResult.Success(
        services = mergedServices,
        rawRoots = resolvedRoots,
        isModelFile = isModel,
        instanceCount = totalCount,
        formatLabel =
          if (isModel) "Roblox XML Model (.rbxmx)"
          else "Roblox XML Place (.rbxlx, $totalCount instances)",
        gravity = grav,
        walkSpeed = wsSpeed,
        jumpPower = wsJump,
      )
    } catch (e: Throwable) {
      LoadResult.Error("XML parse failed for $fileName: ${e.message ?: "Malformed XML"}")
    }
  }

  private fun readXmlElement(
    el: Element,
    idByReferent: MutableMap<String, String>,
    nameByReferent: MutableMap<String, String>,
    pendingRefs: MutableList<Triple<String, String, String>>,
  ): RobloxInstance {
    val className = el.getAttribute("class").ifBlank { "Folder" }
    val referent = el.getAttribute("referent").ifBlank { "RBX_" + UUID.randomUUID().toString().take(8) }
    val isService = className in PlaceTemplates.canonicalServiceNames
    val stableId =
      if (isService) "SVC_$className"
      else if (referent.startsWith("RBX_") || referent.startsWith("OBJ_") || referent.startsWith("SVC_")) referent
      else "RBX_${referent}_${UUID.randomUUID().toString().take(4).uppercase()}"

    var name = className
    var position = Vector3(0f, 0.5f, 0f)
    var size = Vector3(4f, 1f, 2f)
    var orientation = Vector3.Zero
    var color = BrickColor.MediumStoneGrey.color3
    var brickColorName = BrickColor.MediumStoneGrey.name
    var colorExplicit = false
    var material = RobloxMaterial.Plastic
    var transparency = 0f
    var reflectance = 0f
    var castShadow = true
    var anchored = false
    var canCollide = true
    var locked = false
    var shape =
      when (className) {
        "WedgePart" -> PartType.Wedge
        "CornerWedgePart" -> PartType.CornerWedge
        else -> PartType.Block
      }
    var topSurface = SurfaceType.Smooth
    var bottomSurface = SurfaceType.Smooth
    var frontSurface = SurfaceType.Smooth
    var backSurface = SurfaceType.Smooth
    var leftSurface = SurfaceType.Smooth
    var rightSurface = SurfaceType.Smooth
    val attrs = linkedMapOf<String, String>()
    val childInstances = mutableListOf<RobloxInstance>()

    val childNodes = el.childNodes
    for (i in 0 until childNodes.length) {
      val n = childNodes.item(i)
      if (n.nodeType != Node.ELEMENT_NODE) continue
      val childEl = n as Element
      when (childEl.tagName) {
        "Item" -> {
          childInstances.add(readXmlElement(childEl, idByReferent, nameByReferent, pendingRefs))
        }
        "Properties" -> {
          val propNodes = childEl.childNodes
          for (j in 0 until propNodes.length) {
            val pn = propNodes.item(j)
            if (pn.nodeType != Node.ELEMENT_NODE) continue
            val propEl = pn as Element
            val propTag = propEl.tagName
            val propName = propEl.getAttribute("name").ifBlank { propTag }

            when (propTag) {
              "string", "ProtectedString", "BinaryString" -> {
                val txt = propEl.textContent ?: ""
                if (propName == "Name") name = txt.ifBlank { className }
                else if (txt.isNotEmpty() || propName in listOf("Source", "Text", "Value", "Texture", "SoundId")) {
                  attrs[propName] = txt
                }
              }
              "bool" -> {
                val b = propEl.textContent?.trim()?.toBooleanStrictOrNull() ?: false
                when (propName) {
                  "Anchored" -> anchored = b
                  "CanCollide" -> canCollide = b
                  "CastShadow" -> castShadow = b
                  "Locked" -> locked = b
                  else -> attrs[propName] = b.toString()
                }
              }
              "int", "int64" -> {
                val txt = propEl.textContent?.trim() ?: "0"
                if (propName == "BrickColor") {
                  val bcId = txt.toIntOrNull()
                  if (bcId != null) {
                    val bc = BrickColor.fromId(bcId)
                    brickColorName = bc.name
                    if (!colorExplicit) color = bc.color3
                  }
                } else {
                  attrs[propName] = txt
                }
              }
              "float", "double" -> {
                val f = propEl.textContent?.trim()?.toFloatOrNull() ?: 0f
                when (propName) {
                  "Transparency" -> {
                    if (isPartClass(className) || className in listOf("Decal", "Texture")) transparency = f
                    else attrs[propName] = fmtFloat(f)
                  }
                  "Reflectance" -> reflectance = f
                  else -> attrs[propName] = fmtFloat(f)
                }
              }
              "token" -> {
                val tok = propEl.textContent?.trim()?.toIntOrNull() ?: 0
                when (propName) {
                  "Material" -> material = RobloxMaterial.fromValue(tok)
                  "shape", "Shape" -> shape = PartType.fromValue(tok)
                  "TopSurface" -> topSurface = SurfaceType.fromValue(tok)
                  "BottomSurface" -> bottomSurface = SurfaceType.fromValue(tok)
                  "FrontSurface" -> frontSurface = SurfaceType.fromValue(tok)
                  "BackSurface" -> backSurface = SurfaceType.fromValue(tok)
                  "LeftSurface" -> leftSurface = SurfaceType.fromValue(tok)
                  "RightSurface" -> rightSurface = SurfaceType.fromValue(tok)
                  "Face", "EmissionDirection" -> attrs[propName] = NormalId.fromValue(tok).displayName
                  else -> attrs[propName] = tok.toString()
                }
              }
              "Color3uint8" -> {
                val packed = propEl.textContent?.trim()?.toLongOrNull()
                if (packed != null) {
                  val r = ((packed shr 16) and 0xFF).toInt()
                  val g = ((packed shr 8) and 0xFF).toInt()
                  val b = (packed and 0xFF).toInt()
                  color = Color3.fromRgb(r, g, b)
                  brickColorName = BrickColor.nearest(color).name
                  colorExplicit = true
                }
              }
              "Color3" -> {
                val r = childTagFloat(propEl, "R") ?: childTagFloat(propEl, "r")
                val g = childTagFloat(propEl, "G") ?: childTagFloat(propEl, "g")
                val b = childTagFloat(propEl, "B") ?: childTagFloat(propEl, "b")
                if (r != null && g != null && b != null) {
                  val c3 = Color3(r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), b.coerceIn(0f, 1f))
                  if (propName in listOf("Color", "Color3") && isPartClass(className)) {
                    color = c3
                    brickColorName = BrickColor.nearest(c3).name
                    colorExplicit = true
                  } else {
                    val (ir, ig, ib) = c3.toRgbTriple()
                    attrs[propName] = "$ir, $ig, $ib"
                  }
                }
              }
              "Vector3" -> {
                val x = childTagFloat(propEl, "X") ?: 0f
                val y = childTagFloat(propEl, "Y") ?: 0f
                val z = childTagFloat(propEl, "Z") ?: 0f
                if ((propName == "size" || propName == "Size") && isPartClass(className)) {
                  size = Vector3(x, y, z)
                } else if (propName == "Position" && className == "Attachment") {
                  position = Vector3(x, y, z)
                  attrs["Position"] = "${fmtFloat(x)}, ${fmtFloat(y)}, ${fmtFloat(z)}"
                } else {
                  attrs[propName] = "${fmtFloat(x)}, ${fmtFloat(y)}, ${fmtFloat(z)}"
                }
              }
              "Vector2" -> {
                val x = childTagFloat(propEl, "X") ?: 0f
                val y = childTagFloat(propEl, "Y") ?: 0f
                attrs[propName] = "${fmtFloat(x)}, ${fmtFloat(y)}"
              }
              "CoordinateFrame" -> {
                val posVec = Vector3(
                  childTagFloat(propEl, "X") ?: 0f,
                  childTagFloat(propEl, "Y") ?: 0f,
                  childTagFloat(propEl, "Z") ?: 0f,
                )
                val r00 = childTagFloat(propEl, "R00") ?: 1f
                val r01 = childTagFloat(propEl, "R01") ?: 0f
                val r02 = childTagFloat(propEl, "R02") ?: 0f
                val r10 = childTagFloat(propEl, "R10") ?: 0f
                val r11 = childTagFloat(propEl, "R11") ?: 1f
                val r12 = childTagFloat(propEl, "R12") ?: 0f
                val r20 = childTagFloat(propEl, "R20") ?: 0f
                val r21 = childTagFloat(propEl, "R21") ?: 0f
                val r22 = childTagFloat(propEl, "R22") ?: 1f
                val orient = ViewportMath3D.basisToOrientation(
                  right = Vector3(r00, r10, r20),
                  up = Vector3(r01, r11, r21),
                  back = Vector3(r02, r12, r22),
                )
                if (propName == "CFrame") {
                  position = posVec
                  orientation = orient
                } else {
                  attrs[propName] = "${fmtFloat(posVec.x)}, ${fmtFloat(posVec.y)}, ${fmtFloat(posVec.z)}"
                }
              }
              "OptionalCoordinateFrame" -> {
                val inner = findChildElement(propEl, "CFrame")
                if (inner != null) {
                  val x = childTagFloat(inner, "X") ?: 0f
                  val y = childTagFloat(inner, "Y") ?: 0f
                  val z = childTagFloat(inner, "Z") ?: 0f
                  attrs[propName] = "${fmtFloat(x)}, ${fmtFloat(y)}, ${fmtFloat(z)}"
                  if (propName == "WorldPivot" && className == "Model") {
                    position = Vector3(x, y, z)
                  }
                }
              }
              "UDim2" -> {
                val xs = childTagFloat(propEl, "XS") ?: 0f
                val xo = childTagFloat(propEl, "XO")?.toInt() ?: 0
                val ys = childTagFloat(propEl, "YS") ?: 0f
                val yo = childTagFloat(propEl, "YO")?.toInt() ?: 0
                attrs[propName] = "{${fmtFloat(xs)}, $xo}, {${fmtFloat(ys)}, $yo}"
              }
              "UDim" -> {
                val s = childTagFloat(propEl, "S") ?: 0f
                val o = childTagFloat(propEl, "O")?.toInt() ?: 0
                attrs[propName] = "${fmtFloat(s)}, $o"
              }
              "Content" -> {
                val urlEl = findChildElement(propEl, "url")
                val url = (urlEl?.textContent ?: propEl.textContent ?: "").trim()
                if (url.isNotEmpty() || propName in listOf("Texture", "SoundId", "Image", "MeshId", "TextureID", "AnimationId")) {
                  attrs[propName] = url
                }
              }
              "Ref" -> {
                val targetRef = propEl.textContent?.trim().orEmpty()
                if (targetRef.isNotEmpty() && targetRef != "null") {
                  pendingRefs.add(Triple(stableId, propName, targetRef))
                }
              }
              "NumberRange" -> {
                val nums = propEl.textContent?.trim()?.split(Regex("\\s+"))?.mapNotNull { it.toFloatOrNull() }.orEmpty()
                if (nums.size >= 2) {
                  attrs[propName] = "${fmtFloat(nums[0])}, ${fmtFloat(nums[1])}"
                }
              }
              "NumberSequence" -> {
                val nums = propEl.textContent?.trim()?.split(Regex("\\s+"))?.mapNotNull { it.toFloatOrNull() }.orEmpty()
                if (nums.size >= 2) {
                  attrs[propName] = fmtFloat(nums[1])
                }
              }
              "Font" -> {
                val family = findChildElement(propEl, "Family")?.textContent?.trim().orEmpty()
                val shortFont = family.substringAfterLast("/").substringBeforeLast(".")
                if (shortFont.isNotEmpty()) attrs["Font"] = shortFont
              }
            }
          }
        }
      }
    }

    idByReferent[referent] = stableId
    nameByReferent[referent] = name

    return RobloxInstance(
      id = stableId,
      className = className,
      name = name,
      isService = isService,
      children = childInstances,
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
      frontSurface = frontSurface,
      backSurface = backSurface,
      leftSurface = leftSurface,
      rightSurface = rightSurface,
      attributes = attrs,
    )
  }

  private fun resolveXmlRefs(
    nodes: List<RobloxInstance>,
    idByReferent: Map<String, String>,
    nameByReferent: Map<String, String>,
    pendingRefs: List<Triple<String, String, String>>,
  ): List<RobloxInstance> {
    val byOwner = pendingRefs.groupBy { it.first }
    fun patch(node: RobloxInstance): RobloxInstance {
      val refs = byOwner[node.id]
      val nextAttrs =
        if (!refs.isNullOrEmpty()) {
          val m = node.attributes.toMutableMap()
          for ((_, propName, targetRef) in refs) {
            idByReferent[targetRef]?.let { m["${propName}Id"] = it }
            nameByReferent[targetRef]?.let { m[propName] = it }
          }
          m
        } else {
          node.attributes
        }
      return node.copy(
        attributes = nextAttrs,
        children = node.children.map(::patch),
      )
    }
    return nodes.map(::patch)
  }

  private fun childTagFloat(parent: Element, tagName: String): Float? =
    findChildElement(parent, tagName)?.textContent?.trim()?.toFloatOrNull()

  private fun findChildElement(parent: Element, tagName: String): Element? {
    val nodes = parent.childNodes
    for (i in 0 until nodes.length) {
      val n = nodes.item(i)
      if (n.nodeType == Node.ELEMENT_NODE && (n as Element).tagName == tagName) return n
    }
    return null
  }

  private fun isPartClass(cls: String): Boolean =
    cls in
      setOf(
        "Part",
        "WedgePart",
        "CornerWedgePart",
        "TrussPart",
        "SpawnLocation",
        "Seat",
        "VehicleSeat",
        "MeshPart",
        "UnionOperation",
        "NegateOperation",
        "IntersectOperation",
      )

  private fun extractPlaceSettings(services: List<RobloxInstance>): Triple<Float, Float, Float> {
    val ws = DataModelTreeOps.findService(services, "Workspace")
    val sp = DataModelTreeOps.findService(services, "StarterPlayer")
    val gravity = ws?.attributes?.get("Gravity")?.toFloatOrNull()?.coerceIn(0f, 1000f) ?: 196.2f
    val walkSpeed = sp?.attributes?.get("CharacterWalkSpeed")?.toFloatOrNull()?.coerceIn(0f, 500f) ?: 16f
    val jumpPower = sp?.attributes?.get("CharacterJumpPower")?.toFloatOrNull()?.coerceIn(0f, 500f) ?: 50f
    return Triple(gravity, walkSpeed, jumpPower)
  }

  private fun countInstances(nodes: List<RobloxInstance>): Int {
    var count = 0
    for (n in nodes) {
      count += 1 + countInstances(n.children)
    }
    return count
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
        baseServices[idx] = item.copy(isService = true, id = baseServices[idx].id)
      } else {
        baseServices.add(item)
      }
    }
    return baseServices
  }

  fun serializePlaceToBinary(doc: PlaceDocument): ByteArray =
    RbxBinaryCodec.encode(syncDocumentSettingsIntoTree(doc))

  fun serializeInstancesToBinary(instances: List<RobloxInstance>): ByteArray =
    RbxBinaryCodec.encode(instances)

  fun serializePlaceToXml(doc: PlaceDocument): String =
    serializeInstancesToXml(syncDocumentSettingsIntoTree(doc))

  private fun syncDocumentSettingsIntoTree(doc: PlaceDocument): List<RobloxInstance> {
    var tree = doc.rootServices
    tree = DataModelTreeOps.updateNode(tree, "SVC_Workspace") { ws ->
      ws.copy(attributes = ws.attributes + ("Gravity" to fmtFloat(doc.gravity)))
    }
    tree = DataModelTreeOps.updateNode(tree, "SVC_StarterPlayer") { sp ->
      sp.copy(
        attributes =
          sp.attributes +
            mapOf(
              "CharacterWalkSpeed" to fmtFloat(doc.walkSpeed),
              "CharacterJumpPower" to fmtFloat(doc.jumpPower),
            )
      )
    }
    return tree
  }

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
      sb.appendLine("""$valPad<int name="BrickColor">${BrickColor.nearest(item.color).id}</int>""")
      sb.appendLine("""$valPad<token name="Material">${item.material.value}</token>""")
      sb.appendLine("""$valPad<float name="Transparency">${item.transparency}</float>""")
      sb.appendLine("""$valPad<float name="Reflectance">${item.reflectance}</float>""")
      sb.appendLine("""$valPad<token name="TopSurface">${item.topSurface.value}</token>""")
      sb.appendLine("""$valPad<token name="BottomSurface">${item.bottomSurface.value}</token>""")
      sb.appendLine("""$valPad<token name="FrontSurface">${item.frontSurface.value}</token>""")
      sb.appendLine("""$valPad<token name="BackSurface">${item.backSurface.value}</token>""")
      sb.appendLine("""$valPad<token name="LeftSurface">${item.leftSurface.value}</token>""")
      sb.appendLine("""$valPad<token name="RightSurface">${item.rightSurface.value}</token>""")
      val basis = ViewportMath3D.orientationToBasis(item.orientation)
      sb.appendLine("""$valPad<CoordinateFrame name="CFrame">""")
      sb.appendLine("""$valPad  <X>${item.position.x}</X><Y>${item.position.y}</Y><Z>${item.position.z}</Z>""")
      sb.appendLine("""$valPad  <R00>${basis.right.x}</R00><R01>${basis.up.x}</R01><R02>${basis.back.x}</R02><R10>${basis.right.y}</R10><R11>${basis.up.y}</R11><R12>${basis.back.y}</R12><R20>${basis.right.z}</R20><R21>${basis.up.z}</R21><R22>${basis.back.z}</R22>""")
      sb.appendLine("""$valPad</CoordinateFrame>""")
      sb.appendLine("""$valPad<Vector3 name="size">""")
      sb.appendLine("""$valPad  <X>${item.size.x}</X><Y>${item.size.y}</Y><Z>${item.size.z}</Z>""")
      sb.appendLine("""$valPad</Vector3>""")
      if (item.className == "Part") {
        sb.appendLine("""$valPad<token name="shape">${item.shape.value}</token>""")
      }
    }

    for ((k, v) in item.attributes) {
      when {
        k == "Source" -> {
          val safeCdata = v.replace("]]>", "]]]]><![CDATA[>")
          sb.appendLine("""$valPad<ProtectedString name="Source"><![CDATA[$safeCdata]]></ProtectedString>""")
        }
        k == "Part0Id" -> sb.appendLine("""$valPad<Ref name="Part0">${escapeXml(v.ifBlank { "null" })}</Ref>""")
        k == "Part1Id" -> sb.appendLine("""$valPad<Ref name="Part1">${escapeXml(v.ifBlank { "null" })}</Ref>""")
        k == "PrimaryPartId" -> sb.appendLine("""$valPad<Ref name="PrimaryPart">${escapeXml(v.ifBlank { "null" })}</Ref>""")
        k == "Part0" || k == "Part1" || k == "PrimaryPart" -> Unit
        k in setOf("Texture", "Image", "SoundId", "MeshId", "TextureID", "AnimationId") -> {
          sb.appendLine("""$valPad<Content name="${escapeXml(k)}"><url>${escapeXml(v)}</url></Content>""")
        }
        k == "Gravity" || k == "CharacterWalkSpeed" || k == "CharacterJumpPower" ||
          k == "Transparency" || k == "BackgroundTransparency" || k == "TextSize" ||
          k == "Brightness" || k == "Range" || k == "Angle" || k == "ClockTime" ||
          k == "Thickness" || k == "Rate" || k == "MaxSpeed" || k == "Torque" || k == "TurnSpeed" -> {
          val f = v.toFloatOrNull()
          if (f != null) sb.appendLine("""$valPad<float name="${escapeXml(k)}">$f</float>""")
          else sb.appendLine("""$valPad<string name="${escapeXml(k)}">${escapeXml(v)}</string>""")
        }
        k == "ZIndex" || k == "DisplayOrder" || k == "MaxPlayers" -> {
          val iv = v.toIntOrNull()
          if (iv != null) sb.appendLine("""$valPad<int name="${escapeXml(k)}">$iv</int>""")
          else sb.appendLine("""$valPad<string name="${escapeXml(k)}">${escapeXml(v)}</string>""")
        }
        v == "true" || v == "false" -> {
          sb.appendLine("""$valPad<bool name="${escapeXml(k)}">$v</bool>""")
        }
        k in setOf("BackgroundColor3", "TextColor3", "Ambient", "OutdoorAmbient", "Color", "GroupColor3") &&
          v.split(",").size == 3 -> {
          val parts = v.split(",").mapNotNull { it.trim().toFloatOrNull() }
          if (parts.size == 3) {
            val rf = if (parts[0] > 1f) parts[0] / 255f else parts[0]
            val gf = if (parts[1] > 1f) parts[1] / 255f else parts[1]
            val bf = if (parts[2] > 1f) parts[2] / 255f else parts[2]
            sb.appendLine("""$valPad<Color3 name="${escapeXml(k)}"><R>$rf</R><G>$gf</G><B>$bf</B></Color3>""")
          } else {
            sb.appendLine("""$valPad<string name="${escapeXml(k)}">${escapeXml(v)}</string>""")
          }
        }
        k in setOf("Size", "Position", "CanvasSize") && v.contains("{") -> {
          val nums = Regex("-?\\d+(?:\\.\\d+)?").findAll(v).mapNotNull { it.value.toFloatOrNull() }.toList()
          if (nums.size >= 4) {
            sb.appendLine("""$valPad<UDim2 name="${escapeXml(k)}"><XS>${nums[0]}</XS><XO>${nums[1].toInt()}</XO><YS>${nums[2]}</YS><YO>${nums[3].toInt()}</YO></UDim2>""")
          } else {
            sb.appendLine("""$valPad<string name="${escapeXml(k)}">${escapeXml(v)}</string>""")
          }
        }
        k == "AnchorPoint" && v.split(",").size == 2 -> {
          val parts = v.split(",").mapNotNull { it.trim().toFloatOrNull() }
          if (parts.size == 2) {
            sb.appendLine("""$valPad<Vector2 name="AnchorPoint"><X>${parts[0]}</X><Y>${parts[1]}</Y></Vector2>""")
          } else {
            sb.appendLine("""$valPad<string name="${escapeXml(k)}">${escapeXml(v)}</string>""")
          }
        }
        else -> {
          sb.appendLine("""$valPad<string name="${escapeXml(k)}">${escapeXml(v)}</string>""")
        }
      }
    }

    sb.appendLine("""$propPad</Properties>""")
    for (child in item.children) {
      writeXmlItem(sb, child, indent + 2)
    }
    sb.appendLine("""$pad</Item>""")
  }

  private fun fmtFloat(v: Float): String {
    if (!v.isFinite()) return "0"
    val rounded = round(v * 1000f) / 1000f
    return if (rounded % 1f == 0f) rounded.toInt().toString() else rounded.toString()
  }

  private fun escapeXml(input: String): String =
    input
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\"", "&quot;")
      .replace("'", "&apos;")
}
