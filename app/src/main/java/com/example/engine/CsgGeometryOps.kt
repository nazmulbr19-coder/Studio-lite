package com.example.engine

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Represents a sub-volume fragment inside a CSG UnionOperation / IntersectOperation.
 * Positions and sizes are in world coordinates of the parent PartOperation's initial state,
 * or relative offset from parent center stored in local space.
 * We store localOffset (relative to PartOperation center) so moving/scaling the PartOperation
 * keeps all CSG sub-fragments aligned automatically.
 */
data class CsgFragment(
  val localOffset: Vector3,
  val size: Vector3,
  val orientation: Vector3,
  val color: Color3,
  val material: RobloxMaterial,
  val shape: PartType,
)

object CsgGeometryOps {

  private data class WorldBox(
    val minX: Float,
    val minY: Float,
    val minZ: Float,
    val maxX: Float,
    val maxY: Float,
    val maxZ: Float,
    val color: Color3,
    val material: RobloxMaterial,
    val shape: PartType,
    val orientation: Vector3,
  ) {
    val isValid: Boolean get() = maxX - minX > 0.05f && maxY - minY > 0.05f && maxZ - minZ > 0.05f
    val center: Vector3 get() = Vector3((minX + maxX) * 0.5f, (minY + maxY) * 0.5f, (minZ + maxZ) * 0.5f)
    val size: Vector3 get() = Vector3(maxX - minX, maxY - minY, maxZ - minZ)
  }

  private fun partToWorldBox(p: RobloxInstance): WorldBox {
    val hx = p.size.x * 0.5f
    val hy = p.size.y * 0.5f
    val hz = p.size.z * 0.5f
    return WorldBox(
      minX = p.position.x - hx,
      minY = p.position.y - hy,
      minZ = p.position.z - hz,
      maxX = p.position.x + hx,
      maxY = p.position.y + hy,
      maxZ = p.position.z + hz,
      color = p.color,
      material = p.material,
      shape = p.shape,
      orientation = p.orientation,
    )
  }

  private fun subtractAxisBox(solid: WorldBox, neg: WorldBox): List<WorldBox> {
    // Check overlap first
    if (
      solid.maxX <= neg.minX + 0.01f || solid.minX >= neg.maxX - 0.01f ||
      solid.maxY <= neg.minY + 0.01f || solid.minY >= neg.maxY - 0.01f ||
      solid.maxZ <= neg.minZ + 0.01f || solid.minZ >= neg.maxZ - 0.01f
    ) {
      return listOf(solid)
    }

    val out = mutableListOf<WorldBox>()
    val ixMin = max(solid.minX, neg.minX)
    val ixMax = min(solid.maxX, neg.maxX)
    val iyMin = max(solid.minY, neg.minY)
    val iyMax = min(solid.maxY, neg.maxY)
    val izMin = max(solid.minZ, neg.minZ)
    val izMax = min(solid.maxZ, neg.maxZ)

    // Left -X slab
    if (ixMin > solid.minX + 0.05f) {
      out.add(solid.copy(maxX = ixMin, shape = PartType.Block))
    }
    // Right +X slab
    if (solid.maxX > ixMax + 0.05f) {
      out.add(solid.copy(minX = ixMax, shape = PartType.Block))
    }
    // Bottom -Y slab (clamped in X to [ixMin, ixMax])
    if (iyMin > solid.minY + 0.05f) {
      out.add(solid.copy(minX = ixMin, maxX = ixMax, maxY = iyMin, shape = PartType.Block))
    }
    // Top +Y slab (clamped in X to [ixMin, ixMax])
    if (solid.maxY > iyMax + 0.05f) {
      out.add(solid.copy(minX = ixMin, maxX = ixMax, minY = iyMax, shape = PartType.Block))
    }
    // Back -Z slab (clamped in X & Y)
    if (izMin > solid.minZ + 0.05f) {
      out.add(solid.copy(minX = ixMin, maxX = ixMax, minY = iyMin, maxY = iyMax, maxZ = izMin, shape = PartType.Block))
    }
    // Front +Z slab (clamped in X & Y)
    if (solid.maxZ > izMax + 0.05f) {
      out.add(solid.copy(minX = ixMin, maxX = ixMax, minY = iyMin, maxY = iyMax, minZ = izMax, shape = PartType.Block))
    }
    return out.filter { it.isValid }
  }

  /**
   * Computes CSG Union or Intersect result:
   * returns Pair(Pair(center, boundsSize), List<CsgFragment>)
   */
  fun computeCsg(
    parts: List<RobloxInstance>,
    isIntersect: Boolean,
  ): Pair<Pair<Vector3, Vector3>, List<CsgFragment>> {
    val solids = parts.filter { it.className != "NegateOperation" }
    val negatives = parts.filter { it.className == "NegateOperation" }

    val initialWorldBoxes: List<WorldBox> =
      if (isIntersect) {
        val targetSolids = solids.ifEmpty { parts }
        if (targetSolids.isEmpty()) return (Vector3.Zero to Vector3(4f, 1f, 2f)) to emptyList()
        var box = partToWorldBox(targetSolids.first())
        for (i in 1 until targetSolids.size) {
          val other = partToWorldBox(targetSolids[i])
          box =
            box.copy(
              minX = max(box.minX, other.minX),
              minY = max(box.minY, other.minY),
              minZ = max(box.minZ, other.minZ),
              maxX = min(box.maxX, other.maxX),
              maxY = min(box.maxY, other.maxY),
              maxZ = min(box.maxZ, other.maxZ),
            )
        }
        if (box.isValid) listOf(box)
        else {
          // Fallback if non-overlapping: keep bounding intersection center as tiny fallback
          val fallbackCenter = targetSolids.first().position
          listOf(
            box.copy(
              minX = fallbackCenter.x - 0.5f,
              maxX = fallbackCenter.x + 0.5f,
              minY = fallbackCenter.y - 0.5f,
              maxY = fallbackCenter.y + 0.5f,
              minZ = fallbackCenter.z - 0.5f,
              maxZ = fallbackCenter.z + 0.5f,
            )
          )
        }
      } else {
        // Union: flatten nested CSG fragments if any input is already a Union/IntersectOperation
        val expanded = mutableListOf<WorldBox>()
        for (s in solids) {
          val existing = parseFragments(s)
          if (existing.isNotEmpty()) {
            for (frag in existing) {
              val wc = s.position + frag.localOffset
              val hx = frag.size.x * 0.5f
              val hy = frag.size.y * 0.5f
              val hz = frag.size.z * 0.5f
              expanded.add(
                WorldBox(
                  minX = wc.x - hx,
                  minY = wc.y - hy,
                  minZ = wc.z - hz,
                  maxX = wc.x + hx,
                  maxY = wc.y + hy,
                  maxZ = wc.z + hz,
                  color = frag.color,
                  material = frag.material,
                  shape = frag.shape,
                  orientation = frag.orientation,
                )
              )
            }
          } else {
            expanded.add(partToWorldBox(s))
          }
        }
        expanded
      }

    // Apply all NegateOperation volumes as subtractions
    var carvedBoxes = initialWorldBoxes
    for (neg in negatives) {
      val negBox = partToWorldBox(neg)
      carvedBoxes = carvedBoxes.flatMap { solid ->
        if (abs(solid.orientation.x) < 1f && abs(solid.orientation.y) < 1f && abs(solid.orientation.z) < 1f &&
          abs(negBox.orientation.x) < 1f && abs(negBox.orientation.y) < 1f && abs(negBox.orientation.z) < 1f
        ) {
          subtractAxisBox(solid, negBox)
        } else {
          // Rotated negate: carve around axis-aligned envelope if overlapping
          subtractAxisBox(solid, negBox)
        }
      }
    }

    if (carvedBoxes.isEmpty()) {
      val ref = parts.first()
      return (ref.position to Vector3(1f, 1f, 1f)) to emptyList()
    }

    val minX = carvedBoxes.minOf { it.minX }
    val minY = carvedBoxes.minOf { it.minY }
    val minZ = carvedBoxes.minOf { it.minZ }
    val maxX = carvedBoxes.maxOf { it.maxX }
    val maxY = carvedBoxes.maxOf { it.maxY }
    val maxZ = carvedBoxes.maxOf { it.maxZ }

    val center = Vector3((minX + maxX) * 0.5f, (minY + maxY) * 0.5f, (minZ + maxZ) * 0.5f)
    val totalSize = Vector3(
      (maxX - minX).coerceAtLeast(0.2f),
      (maxY - minY).coerceAtLeast(0.2f),
      (maxZ - minZ).coerceAtLeast(0.2f),
    )

    val fragments =
      carvedBoxes.map { b ->
        CsgFragment(
          localOffset = b.center - center,
          size = b.size,
          orientation = b.orientation,
          color = b.color,
          material = b.material,
          shape = b.shape,
        )
      }

    return (center to totalSize) to fragments
  }

  fun encodeFragments(fragments: List<CsgFragment>): String =
    fragments.joinToString(";") { f ->
      listOf(
        f.localOffset.x,
        f.localOffset.y,
        f.localOffset.z,
        f.size.x,
        f.size.y,
        f.size.z,
        f.orientation.x,
        f.orientation.y,
        f.orientation.z,
        f.color.r,
        f.color.g,
        f.color.b,
        f.shape.value.toFloat(),
        f.material.value.toFloat(),
      ).joinToString(",")
    }

  fun parseFragments(part: RobloxInstance): List<CsgFragment> {
    val raw = part.attributes["CsgFragments"] ?: return emptyList()
    if (raw.isBlank()) return emptyList()
    return raw.split(";").mapNotNull { token ->
      val p = token.split(",")
      if (p.size < 14) return@mapNotNull null
      val nums = p.map { it.toFloatOrNull() ?: return@mapNotNull null }
      CsgFragment(
        localOffset = Vector3(nums[0], nums[1], nums[2]),
        size = Vector3(nums[3], nums[4], nums[5]),
        orientation = Vector3(nums[6], nums[7], nums[8]),
        color = Color3(nums[9], nums[10], nums[11]),
        shape = PartType.fromValue(nums[12].toInt()),
        material = RobloxMaterial.fromValue(nums[13].toInt()),
      )
    }
  }

  /**
   * Expands a UnionOperation or IntersectOperation into renderable virtual parts
   * respecting UsePartColor and current parent Position / Orientation.
   */
  fun expandForRender(part: RobloxInstance): List<RobloxInstance> {
    if (part.className != "UnionOperation" && part.className != "IntersectOperation") {
      return listOf(part)
    }
    val frags = parseFragments(part)
    if (frags.isEmpty()) return listOf(part)
    val usePartColor = part.attributes["UsePartColor"]?.toBooleanStrictOrNull() ?: false
    val basis = ViewportMath3D.orientationToBasis(part.orientation)
    return frags.mapIndexed { idx, frag ->
      val worldOffset =
        basis.right * frag.localOffset.x +
          basis.up * frag.localOffset.y +
          basis.back * frag.localOffset.z
      val combinedColor = if (usePartColor) part.color else frag.color
      val combinedMat = if (usePartColor) part.material else frag.material
      part.copy(
        id = "${part.id}_frag_$idx",
        className = if (frag.shape == PartType.Wedge) "WedgePart" else if (frag.shape == PartType.CornerWedge) "CornerWedgePart" else "Part",
        shape = frag.shape,
        position = part.position + worldOffset,
        size = frag.size,
        orientation = part.orientation + frag.orientation,
        color = combinedColor,
        material = combinedMat,
        children = emptyList(),
      )
    }
  }
}
