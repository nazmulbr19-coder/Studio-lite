package com.example.engine

import java.util.UUID

/**
 * Canonical Roblox Studio Instance hierarchy node.
 */
data class RobloxInstance(
  val id: String = "RBX_" + UUID.randomUUID().toString().take(8).uppercase(),
  val className: String,
  val name: String,
  val isService: Boolean = false,
  val children: List<RobloxInstance> = emptyList(),
  // Transform & BasePart properties
  val position: Vector3 = Vector3(0f, 0.5f, 0f),
  val size: Vector3 = Vector3(4f, 1f, 2f),
  val orientation: Vector3 = Vector3.Zero,
  val shape: PartType = PartType.Block,
  // Appearance
  val color: Color3 = BrickColor.MediumStoneGrey.color3,
  val brickColorName: String = BrickColor.MediumStoneGrey.name,
  val material: RobloxMaterial = RobloxMaterial.Plastic,
  val transparency: Float = 0f,
  val reflectance: Float = 0f,
  val castShadow: Boolean = true,
  // Behavior / Physics
  val anchored: Boolean = false,
  val canCollide: Boolean = true,
  val locked: Boolean = false,
  // Surfaces
  val topSurface: SurfaceType = SurfaceType.Smooth,
  val bottomSurface: SurfaceType = SurfaceType.Smooth,
  val frontSurface: SurfaceType = SurfaceType.Smooth,
  val backSurface: SurfaceType = SurfaceType.Smooth,
  val leftSurface: SurfaceType = SurfaceType.Smooth,
  val rightSurface: SurfaceType = SurfaceType.Smooth,
  // SpawnLocation / Texture / Decal / Script / Lighting / UI extras
  val attributes: Map<String, String> = emptyMap(),
) {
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

  fun deepCopyWithNewIds(): RobloxInstance =
    copy(
      id = "RBX_" + UUID.randomUUID().toString().take(8).uppercase(),
      children = children.map { it.deepCopyWithNewIds() },
    )
}

data class PlaceDocument(
  val id: String = UUID.randomUUID().toString(),
  val title: String = "Baseplate",
  val templateType: PlaceTemplateType = PlaceTemplateType.Baseplate,
  val avatarType: GameAvatarType = GameAvatarType.R15,
  val gravity: Float = 196.2f,
  val walkSpeed: Float = 16f,
  val jumpPower: Float = 50f,
  val universeId: Long? = null,
  val placeId: Long? = null,
  val rootServices: List<RobloxInstance> = PlaceTemplates.create(PlaceTemplateType.Baseplate),
  val filePath: String? = null,
  val lastModifiedEpochMs: Long = System.currentTimeMillis(),
)

object DataModelTreeOps {
  fun findById(nodes: List<RobloxInstance>, id: String?): RobloxInstance? {
    if (id == null) return null
    for (node in nodes) {
      if (node.id == id) return node
      val found = findById(node.children, id)
      if (found != null) return found
    }
    return null
  }

  fun findService(nodes: List<RobloxInstance>, serviceName: String): RobloxInstance? =
    nodes.firstOrNull { it.className == serviceName || it.name == serviceName }

  fun findParentId(
    nodes: List<RobloxInstance>,
    targetId: String,
    parentId: String? = null,
  ): String? {
    for (node in nodes) {
      if (node.id == targetId) return parentId
      val nested = findParentId(node.children, targetId, node.id)
      if (nested != null) return nested
    }
    return null
  }

  fun findTopModelAncestorId(
    nodes: List<RobloxInstance>,
    targetId: String,
  ): String? {
    fun walk(list: List<RobloxInstance>, currentTopModelId: String?): String? {
      for (node in list) {
        val nextModel =
          if (!node.isService && node.className == "Model" && currentTopModelId == null) node.id
          else currentTopModelId
        if (node.id == targetId) return nextModel ?: node.id
        val found = walk(node.children, nextModel)
        if (found != null) return found
      }
      return null
    }
    return walk(nodes, null)
  }

  fun updateNode(
    nodes: List<RobloxInstance>,
    targetId: String,
    transform: (RobloxInstance) -> RobloxInstance,
  ): List<RobloxInstance> =
    nodes.map { node ->
      if (node.id == targetId) {
        transform(node)
      } else if (node.children.isNotEmpty()) {
        node.copy(children = updateNode(node.children, targetId, transform))
      } else {
        node
      }
    }

  fun updateNodes(
    nodes: List<RobloxInstance>,
    targetIds: Set<String>,
    transform: (RobloxInstance) -> RobloxInstance,
  ): List<RobloxInstance> =
    nodes.map { node ->
      val updatedSelf = if (node.id in targetIds) transform(node) else node
      if (updatedSelf.children.isNotEmpty()) {
        updatedSelf.copy(children = updateNodes(updatedSelf.children, targetIds, transform))
      } else {
        updatedSelf
      }
    }

  fun addChild(
    nodes: List<RobloxInstance>,
    parentId: String,
    child: RobloxInstance,
  ): List<RobloxInstance> =
    updateNode(nodes, parentId) { parent ->
      parent.copy(children = parent.children + child)
    }

  fun addChildren(
    nodes: List<RobloxInstance>,
    parentId: String,
    childrenToAdd: List<RobloxInstance>,
  ): List<RobloxInstance> =
    updateNode(nodes, parentId) { parent ->
      parent.copy(children = parent.children + childrenToAdd)
    }

  fun removeNode(nodes: List<RobloxInstance>, targetId: String): List<RobloxInstance> =
    removeNodes(nodes, setOf(targetId))

  fun removeNodes(nodes: List<RobloxInstance>, targetIds: Set<String>): List<RobloxInstance> =
    nodes
      .filterNot { it.id in targetIds && !it.isService }
      .map { node ->
        if (node.children.isNotEmpty()) {
          node.copy(children = removeNodes(node.children, targetIds))
        } else {
          node
        }
      }

  fun collectAllParts(nodes: List<RobloxInstance>): List<RobloxInstance> {
    val result = mutableListOf<RobloxInstance>()
    fun walk(list: List<RobloxInstance>) {
      for (item in list) {
        if (item.isBasePart) result.add(item)
        if (item.children.isNotEmpty()) walk(item.children)
      }
    }
    walk(nodes)
    return result
  }

  fun collectExpandableIds(nodes: List<RobloxInstance>): Set<String> {
    val ids = mutableSetOf<String>()
    fun walk(list: List<RobloxInstance>) {
      for (item in list) {
        if (item.children.isNotEmpty()) {
          ids.add(item.id)
          walk(item.children)
        }
      }
    }
    walk(nodes)
    return ids
  }

  fun collectSubtreeExpandableIds(node: RobloxInstance): Set<String> {
    val ids = mutableSetOf<String>()
    fun walk(item: RobloxInstance) {
      if (item.children.isNotEmpty()) {
        ids.add(item.id)
        item.children.forEach(::walk)
      }
    }
    walk(node)
    return ids
  }
}
