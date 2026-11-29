package com.example.engine

import com.github.luben.zstd.Zstd
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.abs
import net.jpountz.lz4.LZ4Factory

/**
 * Full Roblox Binary Place/Model Format (.rbxl / .rbxm) decoder and encoder.
 *
 * Implements the official rbx_binary container spec:
 * - 32-byte header (<roblox!\x89\xff\r\n\x1a\n, version, classCount, instanceCount)
 * - Chunk compression: Uncompressed, LZ4 block, and Zstd
 * - Chunks: META, SSTR, INST, PROP (0x01..0x20), PRNT, END\0
 * - Byte-interleaved Big-Endian integers, zigzag signed ints, Roblox rotated Float32,
 *   delta-encoded Referents, and CFrame 3x3 rotation / orientId lookup tables.
 */
object RbxBinaryCodec {

  private val MAGIC =
    byteArrayOf(
      0x3C, 0x72, 0x6F, 0x62, 0x6C, 0x6F, 0x78, 0x21,
      0x89.toByte(), 0xFF.toByte(), 0x0D, 0x0A, 0x1A, 0x0A,
    )

  private val NORMAL_VECTORS =
    arrayOf(
      Vector3(1f, 0f, 0f),   // 0: +X (Right)
      Vector3(0f, 1f, 0f),   // 1: +Y (Top)
      Vector3(0f, 0f, 1f),   // 2: +Z (Back)
      Vector3(-1f, 0f, 0f),  // 3: -X (Left)
      Vector3(0f, -1f, 0f),  // 4: -Y (Bottom)
      Vector3(0f, 0f, -1f),  // 5: -Z (Front)
    )

  private val GUI_CLASSES =
    setOf(
      "Frame",
      "ScrollingFrame",
      "CanvasGroup",
      "TextLabel",
      "TextButton",
      "TextBox",
      "ImageLabel",
      "ImageButton",
      "ScreenGui",
      "BillboardGui",
      "SurfaceGui",
    )

  data class DecodedResult(
    val roots: List<RobloxInstance>,
    val version: Int,
    val classCount: Int,
    val instanceCount: Int,
    val chunkNames: List<String>,
    val notes: List<String>,
  )

  private data class ClassBucket(
    val classId: Int,
    val className: String,
    val referents: IntArray,
    val isServiceFlags: BooleanArray,
  )

  private class MutableInstance(
    val referent: Int,
    val className: String,
    val isService: Boolean,
  ) {
    val stableId: String =
      if (isService && className in PlaceTemplates.canonicalServiceNames) "SVC_$className"
      else "RBX_${referent}_${UUID.randomUUID().toString().take(6).uppercase()}"

    var name: String = className
    var position: Vector3 = Vector3(0f, 0.5f, 0f)
    var size: Vector3 = Vector3(4f, 1f, 2f)
    var orientation: Vector3 = Vector3.Zero
    var shape: PartType = if (className == "WedgePart") PartType.Wedge else if (className == "CornerWedgePart") PartType.CornerWedge else PartType.Block
    var color: Color3 = BrickColor.MediumStoneGrey.color3
    var brickColorName: String = BrickColor.MediumStoneGrey.name
    var material: RobloxMaterial = RobloxMaterial.Plastic
    var transparency: Float = 0f
    var reflectance: Float = 0f
    var castShadow: Boolean = true
    var anchored: Boolean = false
    var canCollide: Boolean = true
    var locked: Boolean = false
    var topSurface: SurfaceType = SurfaceType.Smooth
    var bottomSurface: SurfaceType = SurfaceType.Smooth
    var frontSurface: SurfaceType = SurfaceType.Smooth
    var backSurface: SurfaceType = SurfaceType.Smooth
    var leftSurface: SurfaceType = SurfaceType.Smooth
    var rightSurface: SurfaceType = SurfaceType.Smooth
    val attributes: LinkedHashMap<String, String> = linkedMapOf()
    var colorExplicitlySet: Boolean = false

    val isBasePart: Boolean
      get() =
        className == "Part" ||
          className == "WedgePart" ||
          className == "CornerWedgePart" ||
          className == "TrussPart" ||
          className == "SpawnLocation" ||
          className == "Seat" ||
          className == "VehicleSeat" ||
          className == "MeshPart" ||
          className == "UnionOperation" ||
          className == "NegateOperation" ||
          className == "IntersectOperation"
  }

  fun isBinaryFormat(bytes: ByteArray): Boolean {
    if (bytes.size < MAGIC.size) return false
    for (i in MAGIC.indices) {
      if (bytes[i] != MAGIC[i]) return false
    }
    return true
  }

  fun decode(bytes: ByteArray, fileName: String): Result<DecodedResult> {
    return try {
      if (bytes.size < 32 || !isBinaryFormat(bytes)) {
        return Result.failure(IllegalArgumentException("$fileName is not a valid Roblox binary file."))
      }
      val headerBuf = ByteBuffer.wrap(bytes, 0, 32).order(ByteOrder.LITTLE_ENDIAN)
      headerBuf.position(14)
      val version = headerBuf.short.toInt() and 0xFFFF
      val classCount = headerBuf.int
      val instanceCount = headerBuf.int
      // Remaining 8 bytes in header are reserved
      if (classCount < 0 || classCount > 100_000 || instanceCount < 0 || instanceCount > 2_000_000) {
        return Result.failure(IllegalArgumentException("$fileName has corrupted header counts (classes=$classCount, instances=$instanceCount)."))
      }

      var pos = 32
      val chunkNames = mutableListOf<String>()
      val notes = mutableListOf<String>()
      val sharedStrings = mutableListOf<ByteArray>()
      val classes = LinkedHashMap<Int, ClassBucket>()
      val instancesByRef = LinkedHashMap<Int, MutableInstance>()
      val parentPairs = mutableListOf<Pair<Int, Int>>()
      val refLinks = mutableListOf<Triple<Int, String, Int>>()

      while (pos + 16 <= bytes.size) {
        val chunkHeader = ByteBuffer.wrap(bytes, pos, 16).order(ByteOrder.LITTLE_ENDIAN)
        val nameBytes = ByteArray(4)
        chunkHeader.get(nameBytes)
        val chunkName = String(nameBytes, Charsets.US_ASCII)
        val compLen = chunkHeader.int
        val uncompLen = chunkHeader.int
        chunkHeader.int // reserved
        pos += 16

        chunkNames.add(chunkName)
        if (chunkName == "END\u0000") {
          val skip = if (compLen == 0) uncompLen else compLen
          pos += skip.coerceAtLeast(0)
          break
        }

        if (compLen < 0 || uncompLen !in 0..64_000_000) {
          return Result.failure(
            IllegalStateException("Corrupted chunk size in $fileName ($chunkName: comp=$compLen, uncomp=$uncompLen).")
          )
        }

        val payloadLen = if (compLen == 0) uncompLen else compLen
        if (payloadLen < 0 || pos + payloadLen > bytes.size) {
          notes.add("Stopped early at truncated chunk $chunkName.")
          break
        }

        val rawChunk =
          if (compLen == 0) {
            bytes.copyOfRange(pos, pos + uncompLen)
          } else {
            val compSlice = bytes.copyOfRange(pos, pos + compLen)
            decompressChunk(compSlice, uncompLen, chunkName)
          }
        pos += payloadLen

        when (chunkName) {
          "META" -> {
            // Optional metadata pairs; safely parsed
          }
          "SSTR" -> parseSstrChunk(rawChunk, sharedStrings)
          "INST" -> parseInstChunk(rawChunk, classes, instancesByRef)
          "PROP" -> parsePropChunk(rawChunk, classes, instancesByRef, sharedStrings, refLinks, notes)
          "PRNT" -> parsePrntChunk(rawChunk, parentPairs)
        }
      }

      // Resolve Ref links (e.g. Part0, Part1, PrimaryPart, Value)
      for ((ownerRef, propName, targetRef) in refLinks) {
        val owner = instancesByRef[ownerRef] ?: continue
        if (targetRef >= 0) {
          val target = instancesByRef[targetRef]
          if (target != null) {
            owner.attributes[propName] = target.name
            owner.attributes["${propName}Id"] = target.stableId
          }
        } else {
          owner.attributes[propName] = ""
          owner.attributes["${propName}Id"] = ""
        }
      }

      // Build parent-child adjacency list preserving PRNT order
      val childrenByParent = LinkedHashMap<Int, MutableList<Int>>()
      val hasParent = HashSet<Int>()
      for ((childRef, parentRef) in parentPairs) {
        if (childRef in instancesByRef) {
          childrenByParent.getOrPut(parentRef) { mutableListOf() }.add(childRef)
          if (parentRef != -1 && parentRef in instancesByRef) {
            hasParent.add(childRef)
          }
        }
      }

      val topLevelRefs =
        (childrenByParent[-1].orEmpty() +
          instancesByRef.keys.filter { it !in hasParent && it !in childrenByParent[-1].orEmpty() })
          .distinct()

      val visited = HashSet<Int>()
      fun buildTree(ref: Int): RobloxInstance? {
        if (!visited.add(ref)) return null
        val m = instancesByRef[ref] ?: return null
        val childRefs = childrenByParent[ref].orEmpty()
        val children = childRefs.mapNotNull { buildTree(it) }
        return RobloxInstance(
          id = m.stableId,
          className = m.className,
          name = m.name,
          isService = m.isService,
          children = children,
          position = m.position,
          size = m.size,
          orientation = m.orientation,
          shape = m.shape,
          color = m.color,
          brickColorName = m.brickColorName,
          material = m.material,
          transparency = m.transparency,
          reflectance = m.reflectance,
          castShadow = m.castShadow,
          anchored = m.anchored,
          canCollide = m.canCollide,
          locked = m.locked,
          topSurface = m.topSurface,
          bottomSurface = m.bottomSurface,
          frontSurface = m.frontSurface,
          backSurface = m.backSurface,
          leftSurface = m.leftSurface,
          rightSurface = m.rightSurface,
          attributes = m.attributes.toMap(),
        )
      }

      val roots = topLevelRefs.mapNotNull { buildTree(it) }
      if (roots.isEmpty()) {
        return Result.failure(IllegalStateException("Binary file $fileName contained 0 reconstructable instances."))
      }

      Result.success(
        DecodedResult(
          roots = roots,
          version = version,
          classCount = classCount,
          instanceCount = instanceCount,
          chunkNames = chunkNames.distinct(),
          notes = notes,
        )
      )
    } catch (e: Throwable) {
      Result.failure(IllegalStateException("Failed to decode binary $fileName: ${e.message ?: e::class.simpleName}", e))
    }
  }

  private fun decompressChunk(compressed: ByteArray, uncompLen: Int, chunkName: String): ByteArray {
    if (uncompLen <= 0) return ByteArray(0)
    if (uncompLen > 64_000_000) {
      throw IllegalStateException("Oversized chunk $chunkName ($uncompLen bytes)")
    }
    // Zstd magic header: 0x28 0xB5 0x2F 0xFD
    if (compressed.size >= 4 &&
      compressed[0] == 0x28.toByte() &&
      compressed[1] == 0xB5.toByte() &&
      compressed[2] == 0x2F.toByte() &&
      compressed[3] == 0xFD.toByte()
    ) {
      val dest = ByteArray(uncompLen)
      val written =
        try {
          Zstd.decompress(dest, compressed)
        } catch (t: Throwable) {
          throw IllegalStateException("Corrupted Zstd chunk $chunkName: ${t.message}", t)
        }
      if (Zstd.isError(written)) {
        throw IllegalStateException("Zstd error in $chunkName: ${Zstd.getErrorName(written)}")
      }
      return dest
    }
    // Standard LZ4 raw block decompression
    val dest = ByteArray(uncompLen)
    try {
      LZ4Factory.safeInstance().fastDecompressor().decompress(compressed, 0, dest, 0, uncompLen)
    } catch (t: Throwable) {
      throw IllegalStateException("Corrupted LZ4 chunk $chunkName: ${t.message}", t)
    }
    return dest
  }

  private fun parseSstrChunk(raw: ByteArray, out: MutableList<ByteArray>) {
    if (raw.size < 8) return
    val r = ChunkReader(raw)
    r.readIntLE() // version (0)
    val count = r.readIntLE().coerceIn(0, 1_000_000)
    for (i in 0 until count) {
      if (r.remaining() < 20) break
      r.skip(16) // 16-byte MD5 hash
      val len = r.readIntLE().coerceAtLeast(0).coerceAtMost(r.remaining())
      out.add(r.readBytes(len))
    }
  }

  private fun parseInstChunk(
    raw: ByteArray,
    classes: MutableMap<Int, ClassBucket>,
    instancesByRef: MutableMap<Int, MutableInstance>,
  ) {
    val r = ChunkReader(raw)
    val classId = r.readIntLE()
    val className = r.readLengthPrefixedString()
    val objectFormat = r.readUByte()
    val count = r.readIntLE()
    if (count < 0 || count > 2_000_000) return

    val referents = r.readDeltaInt32Array(count)
    val serviceFlags = BooleanArray(count)
    if (objectFormat == 1) {
      for (i in 0 until count) {
        serviceFlags[i] = r.remaining() > 0 && r.readUByte() != 0
      }
    }

    val bucket = ClassBucket(classId, className, referents, serviceFlags)
    classes[classId] = bucket
    for (i in 0 until count) {
      val ref = referents[i]
      val isSvc = serviceFlags[i] || (objectFormat == 1)
      instancesByRef[ref] = MutableInstance(ref, className, isSvc)
    }
  }

  private fun parsePrntChunk(raw: ByteArray, outPairs: MutableList<Pair<Int, Int>>) {
    if (raw.size < 5) return
    val r = ChunkReader(raw)
    r.readUByte() // version (0)
    val count = r.readIntLE()
    if (count <= 0 || count > 2_000_000) return
    val children = r.readDeltaInt32Array(count)
    val parents = r.readDeltaInt32Array(count)
    for (i in 0 until count) {
      outPairs.add(children[i] to parents[i])
    }
  }

  private fun parsePropChunk(
    raw: ByteArray,
    classes: Map<Int, ClassBucket>,
    instancesByRef: Map<Int, MutableInstance>,
    sharedStrings: List<ByteArray>,
    refLinks: MutableList<Triple<Int, String, Int>>,
    notes: MutableList<String>,
  ) {
    val r = ChunkReader(raw)
    if (r.remaining() < 9) return
    val classId = r.readIntLE()
    val propName = r.readLengthPrefixedString()
    if (r.remaining() < 1) return
    val typeId = r.readUByte()
    val bucket = classes[classId] ?: return
    val count = bucket.referents.size
    if (count == 0) return
    val targets = bucket.referents.map { instancesByRef[it] }

    try {
      when (typeId) {
        0x01 -> { // String
          for (i in 0 until count) {
            val s = r.readLengthPrefixedString()
            val inst = targets[i] ?: continue
            applyStringProp(inst, propName, s)
          }
        }
        0x02 -> { // Bool
          for (i in 0 until count) {
            val b = r.readUByte() != 0
            val inst = targets[i] ?: continue
            applyBoolProp(inst, propName, b)
          }
        }
        0x03 -> { // Int32 (zigzag interleaved)
          val vals = r.readInt32Array(count)
          for (i in 0 until count) {
            val inst = targets[i] ?: continue
            applyNumberProp(inst, propName, vals[i].toString())
          }
        }
        0x04 -> { // Float32 (rotated interleaved)
          val vals = r.readFloat32Array(count)
          for (i in 0 until count) {
            val inst = targets[i] ?: continue
            applyFloatProp(inst, propName, vals[i])
          }
        }
        0x05 -> { // Float64 (raw LE doubles)
          for (i in 0 until count) {
            val d = r.readDoubleLE()
            val inst = targets[i] ?: continue
            applyFloatProp(inst, propName, d.toFloat(), d)
          }
        }
        0x06 -> { // UDim
          val scales = r.readFloat32Array(count)
          val offsets = r.readInt32Array(count)
          for (i in 0 until count) {
            val inst = targets[i] ?: continue
            inst.attributes[propName] = "${fmtFloat(scales[i])}, ${offsets[i]}"
          }
        }
        0x07 -> { // UDim2
          val xs = r.readFloat32Array(count)
          val ys = r.readFloat32Array(count)
          val xo = r.readInt32Array(count)
          val yo = r.readInt32Array(count)
          for (i in 0 until count) {
            val inst = targets[i] ?: continue
            inst.attributes[propName] = "{${fmtFloat(xs[i])}, ${xo[i]}}, {${fmtFloat(ys[i])}, ${yo[i]}}"
          }
        }
        0x08 -> { // Ray (6 LE floats each)
          for (i in 0 until count) {
            val ox = r.readFloatLE()
            val oy = r.readFloatLE()
            val oz = r.readFloatLE()
            val dx = r.readFloatLE()
            val dy = r.readFloatLE()
            val dz = r.readFloatLE()
            targets[i]?.attributes?.put(propName, "$ox,$oy,$oz;$dx,$dy,$dz")
          }
        }
        0x09, 0x0A -> { // Faces / Axes
          for (i in 0 until count) {
            val mask = r.readUByte()
            targets[i]?.attributes?.put(propName, mask.toString())
          }
        }
        0x0B -> { // BrickColor (unsigned uint32 interleaved)
          val ids = r.readUint32Array(count)
          for (i in 0 until count) {
            val inst = targets[i] ?: continue
            val bc = BrickColor.fromId(ids[i])
            if (propName == "BrickColor") {
              inst.brickColorName = bc.name
              if (!inst.colorExplicitlySet) {
                inst.color = bc.color3
              }
            } else {
              inst.attributes[propName] = bc.name
            }
          }
        }
        0x0C -> { // Color3 (3 x Float32Array)
          val rs = r.readFloat32Array(count)
          val gs = r.readFloat32Array(count)
          val bs = r.readFloat32Array(count)
          for (i in 0 until count) {
            val inst = targets[i] ?: continue
            val c3 = Color3(rs[i].coerceIn(0f, 1f), gs[i].coerceIn(0f, 1f), bs[i].coerceIn(0f, 1f))
            applyColor3Prop(inst, propName, c3)
          }
        }
        0x0D -> { // Vector2
          val xs = r.readFloat32Array(count)
          val ys = r.readFloat32Array(count)
          for (i in 0 until count) {
            targets[i]?.attributes?.put(propName, "${fmtFloat(xs[i])}, ${fmtFloat(ys[i])}")
          }
        }
        0x0E -> { // Vector3
          val xs = r.readFloat32Array(count)
          val ys = r.readFloat32Array(count)
          val zs = r.readFloat32Array(count)
          for (i in 0 until count) {
            val inst = targets[i] ?: continue
            val v = Vector3(xs[i], ys[i], zs[i])
            if ((propName == "size" || propName == "Size") && inst.isBasePart) {
              inst.size = v
            } else if (propName == "Position" && inst.className == "Attachment") {
              inst.position = v
              inst.attributes["Position"] = "${fmtFloat(v.x)}, ${fmtFloat(v.y)}, ${fmtFloat(v.z)}"
            } else {
              inst.attributes[propName] = "${fmtFloat(v.x)}, ${fmtFloat(v.y)}, ${fmtFloat(v.z)}"
            }
          }
        }
        0x0F -> { // Vector2int16
          for (i in 0 until count) {
            val x = r.readShortLE()
            val y = r.readShortLE()
            targets[i]?.attributes?.put(propName, "$x, $y")
          }
        }
        0x10 -> { // CFrame
          val orientations = readCFrameOrientations(r, count)
          val xs = r.readFloat32Array(count)
          val ys = r.readFloat32Array(count)
          val zs = r.readFloat32Array(count)
          for (i in 0 until count) {
            val inst = targets[i] ?: continue
            val posVec = Vector3(xs[i], ys[i], zs[i])
            val orientVec = orientations[i]
            if (propName == "CFrame") {
              inst.position = posVec
              inst.orientation = orientVec
            } else {
              inst.attributes[propName] = "${fmtFloat(posVec.x)}, ${fmtFloat(posVec.y)}, ${fmtFloat(posVec.z)}"
            }
          }
        }
        0x11 -> { // Quaternion (4 LE floats each)
          r.skip(count * 16)
        }
        0x12 -> { // Enum (unsigned uint32 interleaved)
          val enums = r.readUint32Array(count)
          for (i in 0 until count) {
            val inst = targets[i] ?: continue
            applyEnumProp(inst, propName, enums[i])
          }
        }
        0x13 -> { // Ref (delta zigzag Int32 interleaved)
          val refs = r.readDeltaInt32Array(count)
          for (i in 0 until count) {
            refLinks.add(Triple(bucket.referents[i], propName, refs[i]))
          }
        }
        0x14 -> { // Vector3int16
          for (i in 0 until count) {
            val x = r.readShortLE()
            val y = r.readShortLE()
            val z = r.readShortLE()
            targets[i]?.attributes?.put(propName, "$x, $y, $z")
          }
        }
        0x15 -> { // NumberSequence
          for (i in 0 until count) {
            val kCount = r.readIntLE().coerceIn(0, 1000)
            val keypoints = mutableListOf<String>()
            var firstVal: Float? = null
            for (k in 0 until kCount) {
              val t = r.readFloatLE()
              val v = r.readFloatLE()
              val e = r.readFloatLE()
              if (firstVal == null) firstVal = v
              keypoints.add("${fmtFloat(t)}:${fmtFloat(v)}:${fmtFloat(e)}")
            }
            val inst = targets[i] ?: continue
            if (inst.className == "ParticleEmitter" && firstVal != null && (propName == "Size" || propName == "Transparency")) {
              inst.attributes[propName] = fmtFloat(firstVal)
            } else {
              inst.attributes[propName] = keypoints.joinToString("; ")
            }
          }
        }
        0x16 -> { // ColorSequence
          for (i in 0 until count) {
            val kCount = r.readIntLE().coerceIn(0, 1000)
            val stops = mutableListOf<String>()
            var firstColor: Color3? = null
            for (k in 0 until kCount) {
              r.readFloatLE() // time
              val cr = r.readFloatLE().coerceIn(0f, 1f)
              val cg = r.readFloatLE().coerceIn(0f, 1f)
              val cb = r.readFloatLE().coerceIn(0f, 1f)
              r.readFloatLE() // envelope
              val c3 = Color3(cr, cg, cb)
              if (firstColor == null) firstColor = c3
              val (ir, ig, ib) = c3.toRgbTriple()
              stops.add("$ir, $ig, $ib")
            }
            val inst = targets[i] ?: continue
            if (inst.className == "ParticleEmitter" && propName == "Color" && firstColor != null) {
              inst.color = firstColor
            } else if (stops.isNotEmpty()) {
              inst.attributes[propName] = stops.joinToString(" -> ")
            }
          }
        }
        0x17 -> { // NumberRange
          for (i in 0 until count) {
            val min = r.readFloatLE()
            val max = r.readFloatLE()
            targets[i]?.attributes?.put(propName, "${fmtFloat(min)}, ${fmtFloat(max)}")
          }
        }
        0x18 -> { // Rect
          val minX = r.readFloat32Array(count)
          val minY = r.readFloat32Array(count)
          val maxX = r.readFloat32Array(count)
          val maxY = r.readFloat32Array(count)
          for (i in 0 until count) {
            targets[i]?.attributes?.put(propName, "${fmtFloat(minX[i])}, ${fmtFloat(minY[i])}, ${fmtFloat(maxX[i])}, ${fmtFloat(maxY[i])}")
          }
        }
        0x19 -> { // PhysicalProperties
          for (i in 0 until count) {
            val customFlag = r.readUByte()
            if (customFlag != 0) {
              val density = r.readFloatLE()
              val friction = r.readFloatLE()
              val elasticity = r.readFloatLE()
              val fWeight = r.readFloatLE()
              val eWeight = r.readFloatLE()
              targets[i]?.attributes?.put(
                propName,
                "${fmtFloat(density)}, ${fmtFloat(friction)}, ${fmtFloat(elasticity)}, ${fmtFloat(fWeight)}, ${fmtFloat(eWeight)}",
              )
            }
          }
        }
        0x1A -> { // Color3uint8 (R[N], G[N], B[N])
          val rs = r.readBytes(count)
          val gs = r.readBytes(count)
          val bs = r.readBytes(count)
          for (i in 0 until count) {
            val inst = targets[i] ?: continue
            val c3 = Color3.fromRgb(rs[i].toInt() and 0xFF, gs[i].toInt() and 0xFF, bs[i].toInt() and 0xFF)
            applyColor3Prop(inst, propName, c3)
          }
        }
        0x1B -> { // Int64 (8-byte zigzag interleaved)
          val vals = r.readInt64Array(count)
          for (i in 0 until count) {
            targets[i]?.attributes?.put(propName, vals[i].toString())
          }
        }
        0x1C -> { // SharedString (uint32 indices)
          val indices = r.readUint32Array(count)
          for (i in 0 until count) {
            val idx = indices[i]
            val payload = sharedStrings.getOrNull(idx)
            if (payload != null) {
              val text = String(payload, Charsets.UTF_8)
              targets[i]?.attributes?.put(propName, text)
            }
          }
        }
        0x1D -> { // Bytecode
          for (i in 0 until count) {
            val len = r.readIntLE().coerceAtLeast(0).coerceAtMost(r.remaining())
            r.skip(len)
          }
        }
        0x1E -> { // OptionalCoordinateFrame
          if (r.remaining() >= 1) {
            val innerType = r.readUByte()
            if (innerType == 0x10) {
              val orientations = readCFrameOrientations(r, count)
              val xs = r.readFloat32Array(count)
              val ys = r.readFloat32Array(count)
              val zs = r.readFloat32Array(count)
              val present =
                if (r.remaining() >= 1 + count) {
                  r.readUByte() // 0x02 Bool marker
                  BooleanArray(count) { r.readUByte() != 0 }
                } else {
                  BooleanArray(count) { true }
                }
              for (i in 0 until count) {
                if (present[i]) {
                  val p = Vector3(xs[i], ys[i], zs[i])
                  val o = orientations[i]
                  targets[i]?.attributes?.put(
                    propName,
                    "${fmtFloat(p.x)}, ${fmtFloat(p.y)}, ${fmtFloat(p.z)}",
                  )
                  if (propName == "WorldPivot" && targets[i]?.className == "Model") {
                    targets[i]?.position = p
                    targets[i]?.orientation = o
                  }
                }
              }
            }
          }
        }
        0x1F -> { // UniqueId (16 bytes each)
          r.skip(count * 16)
        }
        0x20 -> { // Font
          for (i in 0 until count) {
            val family = r.readLengthPrefixedString()
            r.readShortLE() // weight
            r.readUByte() // style
            r.readLengthPrefixedString() // cachedFaceId
            val inst = targets[i] ?: continue
            val shortFont = family.substringAfterLast("/").substringBeforeLast(".")
            if (shortFont.isNotBlank() && !inst.attributes.containsKey("Font")) {
              inst.attributes["Font"] = shortFont
            }
          }
        }
        else -> {
          notes.add("Skipped unsupported binary PROP type 0x${typeId.toString(16)} ($propName on ${bucket.className}).")
        }
      }
    } catch (e: Throwable) {
      notes.add("Partial read on binary PROP $propName (${bucket.className}): ${e.message}")
    }
  }

  private fun readCFrameOrientations(r: ChunkReader, count: Int): Array<Vector3> {
    return Array(count) {
      val orientId = r.readUByte()
      if (orientId == 0) {
        val r00 = r.readFloatLE()
        val r01 = r.readFloatLE()
        val r02 = r.readFloatLE()
        val r10 = r.readFloatLE()
        val r11 = r.readFloatLE()
        val r12 = r.readFloatLE()
        val r20 = r.readFloatLE()
        val r21 = r.readFloatLE()
        val r22 = r.readFloatLE()
        ViewportMath3D.basisToOrientation(
          right = Vector3(r00, r10, r20),
          up = Vector3(r01, r11, r21),
          back = Vector3(r02, r12, r22),
        )
      } else {
        val idx = (orientId - 1).coerceIn(0, 35)
        val rIdx = (idx / 6).coerceIn(0, 5)
        val uIdx = (idx % 6).coerceIn(0, 5)
        val right = NORMAL_VECTORS[rIdx]
        val up = NORMAL_VECTORS[uIdx]
        val back =
          Vector3(
            right.y * up.z - right.z * up.y,
            right.z * up.x - right.x * up.z,
            right.x * up.y - right.y * up.x,
          )
        ViewportMath3D.basisToOrientation(right, up, back)
      }
    }
  }

  private fun applyStringProp(inst: MutableInstance, propName: String, s: String) {
    when (propName) {
      "Name" -> inst.name = s.ifBlank { inst.className }
      "Source" -> inst.attributes["Source"] = s
      else -> if (s.isNotEmpty() || propName in listOf("Text", "Value", "Texture", "SoundId", "ActionText", "ObjectText")) {
        inst.attributes[propName] = s
      }
    }
  }

  private fun applyBoolProp(inst: MutableInstance, propName: String, b: Boolean) {
    when (propName) {
      "Anchored" -> inst.anchored = b
      "CanCollide" -> inst.canCollide = b
      "CastShadow" -> inst.castShadow = b
      "Locked" -> inst.locked = b
      else -> inst.attributes[propName] = b.toString()
    }
  }

  private fun applyNumberProp(inst: MutableInstance, propName: String, v: String) {
    inst.attributes[propName] = v
  }

  private fun applyFloatProp(inst: MutableInstance, propName: String, f: Float, rawDouble: Double? = null) {
    when (propName) {
      "Transparency" -> {
        if (inst.isBasePart || inst.className in listOf("Decal", "Texture")) inst.transparency = f
        else inst.attributes[propName] = fmtFloat(f)
      }
      "Reflectance" -> inst.reflectance = f
      "Gravity" -> inst.attributes["Gravity"] = fmtFloat(rawDouble?.toFloat() ?: f)
      else -> inst.attributes[propName] = fmtFloat(rawDouble?.toFloat() ?: f)
    }
  }

  private fun applyColor3Prop(inst: MutableInstance, propName: String, c3: Color3) {
    if (propName == "Color" && inst.className in listOf("UIStroke", "PointLight", "SpotLight", "SurfaceLight", "Atmosphere")) {
      val (r, g, b) = c3.toRgbTriple()
      inst.attributes[propName] = "$r, $g, $b"
    } else if (propName == "Color3uint8" || propName == "Color" || propName == "Color3") {
      inst.color = c3
      inst.brickColorName = BrickColor.nearest(c3).name
      inst.colorExplicitlySet = true
    } else {
      val (r, g, b) = c3.toRgbTriple()
      inst.attributes[propName] = "$r, $g, $b"
    }
  }

  private fun applyEnumProp(inst: MutableInstance, propName: String, rawVal: Int) {
    when (propName) {
      "Material" -> inst.material = RobloxMaterial.fromValue(rawVal)
      "shape", "Shape" -> inst.shape = PartType.fromValue(rawVal)
      "TopSurface" -> inst.topSurface = SurfaceType.fromValue(rawVal)
      "BottomSurface" -> inst.bottomSurface = SurfaceType.fromValue(rawVal)
      "FrontSurface" -> inst.frontSurface = SurfaceType.fromValue(rawVal)
      "BackSurface" -> inst.backSurface = SurfaceType.fromValue(rawVal)
      "LeftSurface" -> inst.leftSurface = SurfaceType.fromValue(rawVal)
      "RightSurface" -> inst.rightSurface = SurfaceType.fromValue(rawVal)
      "Face", "EmissionDirection" -> inst.attributes[propName] = NormalId.fromValue(rawVal).displayName
      "Font" -> {
        val fontName =
          when (rawVal) {
            0 -> "Legacy"
            1 -> "Arial"
            2 -> "ArialBold"
            3 -> "SourceSans"
            4 -> "SourceSansBold"
            5 -> "SourceSansLight"
            17 -> "Gotham"
            18 -> "GothamMedium"
            19 -> "GothamBold"
            20 -> "GothamBlack"
            else -> "SourceSans"
          }
        inst.attributes["Font"] = fontName
      }
      "RunContext" -> {
        inst.attributes["RunContext"] =
          when (rawVal) {
            1 -> "Server"
            2 -> "Client"
            3 -> "Plugin"
            else -> "Legacy"
          }
      }
      else -> inst.attributes[propName] = rawVal.toString()
    }
  }

  // ==================== BINARY ENCODER (.rbxl / .rbxm) ====================

  private data class FlatEntry(
    val ref: Int,
    val parentRef: Int,
    val instance: RobloxInstance,
  )

  fun encode(roots: List<RobloxInstance>): ByteArray {
    val flat = mutableListOf<FlatEntry>()
    val idToRef = HashMap<String, Int>()
    var nextRef = 0

    fun walk(list: List<RobloxInstance>, parentRef: Int) {
      for (node in list) {
        val ref = nextRef++
        idToRef[node.id] = ref
        flat.add(FlatEntry(ref, parentRef, node))
        walk(node.children, ref)
      }
    }
    walk(roots, -1)

    // Group by (className, isService) preserving first-seen class order
    data class GroupKey(val className: String, val isService: Boolean)
    val grouped = LinkedHashMap<GroupKey, MutableList<FlatEntry>>()
    for (entry in flat) {
      grouped.getOrPut(GroupKey(entry.instance.className, entry.instance.isService)) { mutableListOf() }.add(entry)
    }

    val out = ByteArrayOutputStream()
    // 32-byte header
    out.write(MAGIC)
    val hdr = ByteBuffer.allocate(18).order(ByteOrder.LITTLE_ENDIAN)
    hdr.putShort(0.toShort()) // version = 0
    hdr.putInt(grouped.size) // classCount
    hdr.putInt(flat.size) // instanceCount
    hdr.putLong(0L) // reserved
    out.write(hdr.array())

    // META chunk
    run {
      val meta = ByteArrayOutputStream()
      writeIntLE(meta, 1)
      writeLenString(meta, "ExplicitAutoJoints")
      writeLenString(meta, "true")
      writeChunk(out, "META", meta.toByteArray(), compress = false)
    }

    // INST + PROP chunks per class
    var nextClassId = 0
    for ((key, entries) in grouped) {
      val classId = nextClassId++
      val instBuf = ByteArrayOutputStream()
      writeIntLE(instBuf, classId)
      writeLenString(instBuf, key.className)
      instBuf.write(if (key.isService) 1 else 0)
      writeIntLE(instBuf, entries.size)
      writeDeltaInt32Array(instBuf, IntArray(entries.size) { entries[it].ref })
      if (key.isService) {
        for (i in entries.indices) instBuf.write(1)
      }
      writeChunk(out, "INST", instBuf.toByteArray(), compress = true)

      val instances = entries.map { it.instance }
      val n = instances.size

      // Name (always)
      writePropChunk(out, classId, "Name", 0x01) { p ->
        instances.forEach { writeLenString(p, it.name) }
      }

      val hasParts = instances.any { it.isBasePart }
      if (hasParts) {
        writePropChunk(out, classId, "Anchored", 0x02) { p -> instances.forEach { p.write(if (it.anchored) 1 else 0) } }
        writePropChunk(out, classId, "CanCollide", 0x02) { p -> instances.forEach { p.write(if (it.canCollide) 1 else 0) } }
        writePropChunk(out, classId, "CastShadow", 0x02) { p -> instances.forEach { p.write(if (it.castShadow) 1 else 0) } }
        writePropChunk(out, classId, "Locked", 0x02) { p -> instances.forEach { p.write(if (it.locked) 1 else 0) } }
        writePropChunk(out, classId, "Color3uint8", 0x1A) { p ->
          val rArr = ByteArray(n)
          val gArr = ByteArray(n)
          val bArr = ByteArray(n)
          instances.forEachIndexed { idx, inst ->
            val (r, g, b) = inst.color.toRgbTriple()
            rArr[idx] = r.toByte()
            gArr[idx] = g.toByte()
            bArr[idx] = b.toByte()
          }
          p.write(rArr); p.write(gArr); p.write(bArr)
        }
        writePropChunk(out, classId, "BrickColor", 0x0B) { p ->
          writeUint32Array(p, IntArray(n) { BrickColor.nearest(instances[it].color).id })
        }
        writePropChunk(out, classId, "Material", 0x12) { p ->
          writeUint32Array(p, IntArray(n) { instances[it].material.value })
        }
        writePropChunk(out, classId, "Transparency", 0x04) { p ->
          writeFloat32Array(p, FloatArray(n) { instances[it].transparency })
        }
        writePropChunk(out, classId, "Reflectance", 0x04) { p ->
          writeFloat32Array(p, FloatArray(n) { instances[it].reflectance })
        }
        writePropChunk(out, classId, "TopSurface", 0x12) { p ->
          writeUint32Array(p, IntArray(n) { instances[it].topSurface.value })
        }
        writePropChunk(out, classId, "BottomSurface", 0x12) { p ->
          writeUint32Array(p, IntArray(n) { instances[it].bottomSurface.value })
        }
        writePropChunk(out, classId, "FrontSurface", 0x12) { p ->
          writeUint32Array(p, IntArray(n) { instances[it].frontSurface.value })
        }
        writePropChunk(out, classId, "BackSurface", 0x12) { p ->
          writeUint32Array(p, IntArray(n) { instances[it].backSurface.value })
        }
        writePropChunk(out, classId, "LeftSurface", 0x12) { p ->
          writeUint32Array(p, IntArray(n) { instances[it].leftSurface.value })
        }
        writePropChunk(out, classId, "RightSurface", 0x12) { p ->
          writeUint32Array(p, IntArray(n) { instances[it].rightSurface.value })
        }
        writePropChunk(out, classId, "CFrame", 0x10) { p ->
          writeCFrames(p, instances.map { it.position to it.orientation })
        }
        writePropChunk(out, classId, "size", 0x0E) { p ->
          writeVector3Array(p, instances.map { it.size })
        }
        if (key.className == "Part") {
          writePropChunk(out, classId, "shape", 0x12) { p ->
            writeUint32Array(p, IntArray(n) { instances[it].shape.value })
          }
        }
      }

      if (key.className in setOf("Script", "LocalScript", "ModuleScript")) {
        writePropChunk(out, classId, "Source", 0x01) { p ->
          instances.forEach { writeLenString(p, it.attributes["Source"] ?: "") }
        }
        if (key.className != "ModuleScript") {
          writePropChunk(out, classId, "Disabled", 0x02) { p ->
            instances.forEach { p.write(if (it.attributes["Disabled"] == "true") 1 else 0) }
          }
        }
      }

      if (key.className == "Attachment") {
        writePropChunk(out, classId, "Position", 0x0E) { p ->
          writeVector3Array(p, instances.map { it.position })
        }
      }

      // Emit GuiObject layout & appearance natively for ScreenGui/Frame/TextLabel/TextButton/TextBox/Image*
      if (key.className in GUI_CLASSES && key.className !in setOf("ScreenGui", "BillboardGui", "SurfaceGui")) {
        writePropChunk(out, classId, "Visible", 0x02) { p ->
          instances.forEach { p.write(if (it.attributes["Visible"] != "false") 1 else 0) }
        }
        writePropChunk(out, classId, "ZIndex", 0x03) { p ->
          writeInt32Array(p, IntArray(n) { instances[it].attributes["ZIndex"]?.toIntOrNull() ?: 1 })
        }
        writePropChunk(out, classId, "ClipsDescendants", 0x02) { p ->
          instances.forEach { p.write(if (it.attributes["ClipsDescendants"] == "true") 1 else 0) }
        }
        writePropChunk(out, classId, "Size", 0x07) { p ->
          writeUDim2Array(p, instances.map { parseUDim2(it.attributes["Size"], 0f, 100, 0f, 100) })
        }
        writePropChunk(out, classId, "Position", 0x07) { p ->
          writeUDim2Array(p, instances.map { parseUDim2(it.attributes["Position"], 0.5f, 0, 0.5f, 0) })
        }
        writePropChunk(out, classId, "AnchorPoint", 0x0D) { p ->
          val pairs = instances.map { parseVector2Pair(it.attributes["AnchorPoint"], 0f, 0f) }
          writeFloat32Array(p, FloatArray(n) { pairs[it].first })
          writeFloat32Array(p, FloatArray(n) { pairs[it].second })
        }
        writePropChunk(out, classId, "BackgroundTransparency", 0x04) { p ->
          writeFloat32Array(p, FloatArray(n) { instances[it].attributes["BackgroundTransparency"]?.toFloatOrNull() ?: 0f })
        }
        writePropChunk(out, classId, "BackgroundColor3", 0x0C) { p ->
          writeColor3Array(p, instances.map { parseRgbColor3(it.attributes["BackgroundColor3"]) ?: Color3(1f, 1f, 1f) })
        }
        if (key.className in setOf("TextLabel", "TextButton", "TextBox")) {
          writePropChunk(out, classId, "Text", 0x01) { p ->
            instances.forEach { writeLenString(p, it.attributes["Text"] ?: "") }
          }
          writePropChunk(out, classId, "TextSize", 0x04) { p ->
            writeFloat32Array(p, FloatArray(n) { instances[it].attributes["TextSize"]?.toFloatOrNull() ?: 16f })
          }
          writePropChunk(out, classId, "TextColor3", 0x0C) { p ->
            writeColor3Array(p, instances.map { parseRgbColor3(it.attributes["TextColor3"]) ?: Color3(0f, 0f, 0f) })
          }
        }
      }

      if (key.className in setOf("WeldConstraint", "NoCollisionConstraint")) {
        writePropChunk(out, classId, "Enabled", 0x02) { p ->
          instances.forEach { p.write(if (it.attributes["Enabled"] != "false") 1 else 0) }
        }
        writePropChunk(out, classId, "Part0", 0x13) { p ->
          writeDeltaInt32Array(p, IntArray(n) { idToRef[instances[it].attributes["Part0Id"]] ?: -1 })
        }
        writePropChunk(out, classId, "Part1", 0x13) { p ->
          writeDeltaInt32Array(p, IntArray(n) { idToRef[instances[it].attributes["Part1Id"]] ?: -1 })
        }
      }

      if (key.className in setOf("Decal", "Texture")) {
        writePropChunk(out, classId, "Texture", 0x01) { p ->
          instances.forEach { writeLenString(p, it.attributes["Texture"] ?: "") }
        }
        writePropChunk(out, classId, "Transparency", 0x04) { p ->
          writeFloat32Array(p, FloatArray(n) { instances[it].transparency })
        }
        writePropChunk(out, classId, "Face", 0x12) { p ->
          writeUint32Array(p, IntArray(n) { faceNameToNormalId(instances[it].attributes["Face"]) })
        }
        if (key.className == "Texture") {
          writePropChunk(out, classId, "StudsPerTileU", 0x04) { p ->
            writeFloat32Array(p, FloatArray(n) { instances[it].attributes["StudsPerTileU"]?.toFloatOrNull() ?: 2f })
          }
          writePropChunk(out, classId, "StudsPerTileV", 0x04) { p ->
            writeFloat32Array(p, FloatArray(n) { instances[it].attributes["StudsPerTileV"]?.toFloatOrNull() ?: 2f })
          }
        }
      }

      if (key.className == "Workspace") {
        val gravVals = instances.map { it.attributes["Gravity"]?.toFloatOrNull() ?: 196.2f }
        writePropChunk(out, classId, "Gravity", 0x04) { p ->
          writeFloat32Array(p, gravVals.toFloatArray())
        }
      }

      if (key.className == "StarterPlayer") {
        if (instances.any { it.attributes.containsKey("CharacterWalkSpeed") }) {
          writePropChunk(out, classId, "CharacterWalkSpeed", 0x04) { p ->
            writeFloat32Array(p, FloatArray(n) { instances[it].attributes["CharacterWalkSpeed"]?.toFloatOrNull() ?: 16f })
          }
        }
        if (instances.any { it.attributes.containsKey("CharacterJumpPower") }) {
          writePropChunk(out, classId, "CharacterJumpPower", 0x04) { p ->
            writeFloat32Array(p, FloatArray(n) { instances[it].attributes["CharacterJumpPower"]?.toFloatOrNull() ?: 50f })
          }
        }
      }

      if (key.className == "ParticleEmitter") {
        writePropChunk(out, classId, "Enabled", 0x02) { p ->
          instances.forEach { p.write(if (it.attributes["Enabled"] != "false") 1 else 0) }
        }
        writePropChunk(out, classId, "Rate", 0x04) { p ->
          writeFloat32Array(p, FloatArray(n) { instances[it].attributes["Rate"]?.toFloatOrNull() ?: 20f })
        }
      }
    }

    // PRNT chunk
    run {
      val prnt = ByteArrayOutputStream()
      prnt.write(0) // version
      writeIntLE(prnt, flat.size)
      writeDeltaInt32Array(prnt, IntArray(flat.size) { flat[it].ref })
      writeDeltaInt32Array(prnt, IntArray(flat.size) { flat[it].parentRef })
      writeChunk(out, "PRNT", prnt.toByteArray(), compress = true)
    }

    // END\0 chunk
    writeChunk(out, "END\u0000", "</roblox>".toByteArray(Charsets.US_ASCII), compress = false)
    return out.toByteArray()
  }

  private fun writePropChunk(
    out: ByteArrayOutputStream,
    classId: Int,
    propName: String,
    typeId: Int,
    writer: (ByteArrayOutputStream) -> Unit,
  ) {
    val body = ByteArrayOutputStream()
    writeIntLE(body, classId)
    writeLenString(body, propName)
    body.write(typeId)
    writer(body)
    writeChunk(out, "PROP", body.toByteArray(), compress = true)
  }

  private fun writeChunk(
    out: ByteArrayOutputStream,
    name: String,
    uncompressed: ByteArray,
    compress: Boolean,
  ) {
    val nameBytes = name.toByteArray(Charsets.US_ASCII).copyOf(4)
    out.write(nameBytes)
    var compBytes: ByteArray? = null
    if (compress && uncompressed.size > 32) {
      val compressor = LZ4Factory.safeInstance().fastCompressor()
      val maxDest = compressor.maxCompressedLength(uncompressed.size)
      val tmp = ByteArray(maxDest)
      val cLen = compressor.compress(uncompressed, 0, uncompressed.size, tmp, 0, maxDest)
      if (cLen < uncompressed.size) {
        compBytes = tmp.copyOf(cLen)
      }
    }
    val hdr = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
    if (compBytes != null) {
      hdr.putInt(compBytes.size)
      hdr.putInt(uncompressed.size)
      hdr.putInt(0)
      out.write(hdr.array())
      out.write(compBytes)
    } else {
      hdr.putInt(0)
      hdr.putInt(uncompressed.size)
      hdr.putInt(0)
      out.write(hdr.array())
      out.write(uncompressed)
    }
  }

  private fun writeIntLE(out: ByteArrayOutputStream, v: Int) {
    out.write(v and 0xFF)
    out.write((v ushr 8) and 0xFF)
    out.write((v ushr 16) and 0xFF)
    out.write((v ushr 24) and 0xFF)
  }

  private fun writeFloatLE(out: ByteArrayOutputStream, f: Float) {
    writeIntLE(out, f.toRawBits())
  }

  private fun writeLenString(out: ByteArrayOutputStream, s: String) {
    val bytes = s.toByteArray(Charsets.UTF_8)
    writeIntLE(out, bytes.size)
    out.write(bytes)
  }

  private fun writeUint32Array(out: ByteArrayOutputStream, vals: IntArray) {
    val n = vals.size
    val planes = ByteArray(n * 4)
    for (i in 0 until n) {
      val v = vals[i]
      planes[i] = ((v ushr 24) and 0xFF).toByte()
      planes[n + i] = ((v ushr 16) and 0xFF).toByte()
      planes[2 * n + i] = ((v ushr 8) and 0xFF).toByte()
      planes[3 * n + i] = (v and 0xFF).toByte()
    }
    out.write(planes)
  }

  private fun writeInt32Array(out: ByteArrayOutputStream, vals: IntArray) {
    val zz = IntArray(vals.size) { v ->
      val x = vals[v]
      (x shl 1) xor (x shr 31)
    }
    writeUint32Array(out, zz)
  }

  private fun writeDeltaInt32Array(out: ByteArrayOutputStream, vals: IntArray) {
    val deltas = IntArray(vals.size)
    var prev = 0
    for (i in vals.indices) {
      deltas[i] = vals[i] - prev
      prev = vals[i]
    }
    writeInt32Array(out, deltas)
  }

  private fun writeFloat32Array(out: ByteArrayOutputStream, vals: FloatArray) {
    val encoded = IntArray(vals.size) { i ->
      val bits = vals[i].toRawBits()
      (bits shl 1) or (bits ushr 31)
    }
    writeUint32Array(out, encoded)
  }

  private fun writeVector3Array(out: ByteArrayOutputStream, vecs: List<Vector3>) {
    writeFloat32Array(out, FloatArray(vecs.size) { vecs[it].x })
    writeFloat32Array(out, FloatArray(vecs.size) { vecs[it].y })
    writeFloat32Array(out, FloatArray(vecs.size) { vecs[it].z })
  }

  private fun writeColor3Array(out: ByteArrayOutputStream, colors: List<Color3>) {
    writeFloat32Array(out, FloatArray(colors.size) { colors[it].r })
    writeFloat32Array(out, FloatArray(colors.size) { colors[it].g })
    writeFloat32Array(out, FloatArray(colors.size) { colors[it].b })
  }

  private fun writeUDim2Array(out: ByteArrayOutputStream, list: List<UDim2Tuple>) {
    val n = list.size
    writeFloat32Array(out, FloatArray(n) { list[it].xs })
    writeFloat32Array(out, FloatArray(n) { list[it].ys })
    writeInt32Array(out, IntArray(n) { list[it].xo })
    writeInt32Array(out, IntArray(n) { list[it].yo })
  }

  private fun writeCFrames(out: ByteArrayOutputStream, cframes: List<Pair<Vector3, Vector3>>) {
    for ((_, orient) in cframes) {
      val basis = ViewportMath3D.orientationToBasis(orient)
      val matchedOrientId = matchCanonicalOrientId(basis)
      if (matchedOrientId != null) {
        out.write(matchedOrientId)
      } else {
        out.write(0)
        // Row-major R00 R01 R02 R10 R11 R12 R20 R21 R22
        writeFloatLE(out, basis.right.x)
        writeFloatLE(out, basis.up.x)
        writeFloatLE(out, basis.back.x)
        writeFloatLE(out, basis.right.y)
        writeFloatLE(out, basis.up.y)
        writeFloatLE(out, basis.back.y)
        writeFloatLE(out, basis.right.z)
        writeFloatLE(out, basis.up.z)
        writeFloatLE(out, basis.back.z)
      }
    }
    writeFloat32Array(out, FloatArray(cframes.size) { cframes[it].first.x })
    writeFloat32Array(out, FloatArray(cframes.size) { cframes[it].first.y })
    writeFloat32Array(out, FloatArray(cframes.size) { cframes[it].first.z })
  }

  private fun matchCanonicalOrientId(basis: Basis3D): Int? {
    for (rIdx in 0..5) {
      val r = NORMAL_VECTORS[rIdx]
      if (abs(r.x - basis.right.x) > 1e-4f || abs(r.y - basis.right.y) > 1e-4f || abs(r.z - basis.right.z) > 1e-4f) continue
      for (uIdx in 0..5) {
        if (rIdx % 3 == uIdx % 3) continue
        val u = NORMAL_VECTORS[uIdx]
        if (abs(u.x - basis.up.x) > 1e-4f || abs(u.y - basis.up.y) > 1e-4f || abs(u.z - basis.up.z) > 1e-4f) continue
        return rIdx * 6 + uIdx + 1
      }
    }
    return null
  }

  // ==================== LOW-LEVEL CHUNK READER ====================

  private class ChunkReader(private val data: ByteArray) {
    private var offset = 0

    fun remaining(): Int = data.size - offset

    fun skip(n: Int) {
      offset = (offset + n).coerceIn(0, data.size)
    }

    fun readUByte(): Int {
      if (offset >= data.size) return 0
      return data[offset++].toInt() and 0xFF
    }

    fun readBytes(n: Int): ByteArray {
      val safeN = n.coerceIn(0, remaining())
      val slice = data.copyOfRange(offset, offset + safeN)
      offset += safeN
      return slice
    }

    fun readShortLE(): Short {
      val b0 = readUByte()
      val b1 = readUByte()
      return ((b1 shl 8) or b0).toShort()
    }

    fun readIntLE(): Int {
      val b0 = readUByte()
      val b1 = readUByte()
      val b2 = readUByte()
      val b3 = readUByte()
      return (b3 shl 24) or (b2 shl 16) or (b1 shl 8) or b0
    }

    fun readFloatLE(): Float = Float.fromBits(readIntLE())

    fun readDoubleLE(): Double {
      val lo = readIntLE().toLong() and 0xFFFFFFFFL
      val hi = readIntLE().toLong() and 0xFFFFFFFFL
      return Double.fromBits((hi shl 32) or lo)
    }

    fun readLengthPrefixedString(): String {
      val len = readIntLE().coerceIn(0, remaining())
      val raw = readBytes(len)
      return String(raw, Charsets.UTF_8)
    }

    fun readUint32Array(count: Int): IntArray {
      val out = IntArray(count)
      if (remaining() < count * 4) {
        skip(remaining())
        return out
      }
      val base = offset
      for (i in 0 until count) {
        val b0 = data[base + i].toInt() and 0xFF
        val b1 = data[base + count + i].toInt() and 0xFF
        val b2 = data[base + 2 * count + i].toInt() and 0xFF
        val b3 = data[base + 3 * count + i].toInt() and 0xFF
        out[i] = (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
      }
      offset += count * 4
      return out
    }

    fun readInt32Array(count: Int): IntArray {
      val raw = readUint32Array(count)
      for (i in raw.indices) {
        val u = raw[i]
        raw[i] = (u ushr 1) xor -(u and 1)
      }
      return raw
    }

    fun readDeltaInt32Array(count: Int): IntArray {
      val deltas = readInt32Array(count)
      var acc = 0
      for (i in deltas.indices) {
        acc += deltas[i]
        deltas[i] = acc
      }
      return deltas
    }

    fun readFloat32Array(count: Int): FloatArray {
      val raw = readUint32Array(count)
      return FloatArray(count) { i ->
        val u = raw[i]
        val bits = (u ushr 1) or (u shl 31)
        val f = Float.fromBits(bits)
        if (f.isFinite()) f else 0f
      }
    }

    fun readInt64Array(count: Int): LongArray {
      val out = LongArray(count)
      if (remaining() < count * 8) {
        skip(remaining())
        return out
      }
      val base = offset
      for (i in 0 until count) {
        var v = 0L
        for (p in 0 until 8) {
          val byteVal = data[base + p * count + i].toLong() and 0xFFL
          v = (v shl 8) or byteVal
        }
        out[i] = (v ushr 1) xor -(v and 1L)
      }
      offset += count * 8
      return out
    }
  }

  private data class UDim2Tuple(val xs: Float, val xo: Int, val ys: Float, val yo: Int)

  private fun parseUDim2(raw: String?, dXs: Float, dXo: Int, dYs: Float, dYo: Int): UDim2Tuple {
    if (raw.isNullOrBlank()) return UDim2Tuple(dXs, dXo, dYs, dYo)
    val nums = Regex("-?\\d+(?:\\.\\d+)?").findAll(raw).mapNotNull { it.value.toFloatOrNull() }.toList()
    return if (nums.size >= 4) {
      UDim2Tuple(nums[0], nums[1].toInt(), nums[2], nums[3].toInt())
    } else {
      UDim2Tuple(dXs, dXo, dYs, dYo)
    }
  }

  private fun parseVector2Pair(raw: String?, dx: Float, dy: Float): Pair<Float, Float> {
    if (raw.isNullOrBlank()) return dx to dy
    val parts = raw.split(",").mapNotNull { it.trim().toFloatOrNull() }
    return if (parts.size >= 2) parts[0] to parts[1] else dx to dy
  }

  private fun parseRgbColor3(raw: String?): Color3? {
    if (raw.isNullOrBlank()) return null
    val parts = raw.split(",").mapNotNull { it.trim().toFloatOrNull() }
    if (parts.size < 3) return null
    return if (parts.all { it <= 1f } && raw.contains(".")) {
      Color3(parts[0], parts[1], parts[2])
    } else {
      Color3.fromRgb(parts[0].toInt().coerceIn(0, 255), parts[1].toInt().coerceIn(0, 255), parts[2].toInt().coerceIn(0, 255))
    }
  }

  private fun faceNameToNormalId(face: String?): Int =
    when (face) {
      "Right" -> NormalId.Right.value
      "Top" -> NormalId.Top.value
      "Back" -> NormalId.Back.value
      "Left" -> NormalId.Left.value
      "Bottom" -> NormalId.Bottom.value
      "Front" -> NormalId.Front.value
      else -> NormalId.Top.value
    }

  private fun fmtFloat(v: Float): String {
    if (!v.isFinite()) return "0"
    val rounded = kotlin.math.round(v * 1000f) / 1000f
    return if (rounded % 1f == 0f) rounded.toInt().toString() else rounded.toString()
  }
}
