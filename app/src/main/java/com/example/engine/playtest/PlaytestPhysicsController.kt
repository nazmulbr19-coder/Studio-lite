package com.example.engine.playtest

import com.example.engine.DataModelTreeOps
import com.example.engine.GameAvatarType
import com.example.engine.RobloxInstance
import com.example.engine.Vector3
import com.example.engine.ViewportMath3D
import com.example.engine.ViewportMath3D.dot
import com.example.engine.ViewportMath3D.normalized
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class CharacterAnimState {
  Idle,
  Walk,
  Jump,
  Fall,
  Dance,
  Wave,
  Dead,
}

data class CharacterRuntimeState(
  val characterModelId: String,
  val humanoidId: String,
  val rigType: GameAvatarType,
  var feetPosition: Vector3,
  var spawnFeetPosition: Vector3,
  var velocity: Vector3 = Vector3.Zero,
  var yawDeg: Float = 0f,
  var isGrounded: Boolean = true,
  var animState: CharacterAnimState = CharacterAnimState.Idle,
  var animTimeSec: Float = 0f,
  var emoteKind: CharacterAnimState? = null,
  var emoteRemainingSec: Float = 0f,
  var health: Float = 100f,
  var maxHealth: Float = 100f,
  var isDead: Boolean = false,
  var respawnTimerSec: Float = 0f,
  val activeTouchIds: MutableSet<String> = mutableSetOf(),
)

data class PlaytestStepOutput(
  val updatedServices: List<RobloxInstance>,
  val characterState: CharacterRuntimeState,
  val newlyTouchedWorldPartIds: List<Pair<String, String>>,
  val diedTriggered: Boolean = false,
  val respawnTriggered: Boolean = false,
)

/**
 * Pure-Kotlin 60Hz Roblox Playtest physics, obby collision, step-up,
 * Touched trigger detection, void respawn, and R6/R15 procedural joint animator.
 */
object PlaytestPhysicsController {

  private const val STEP_UP_MAX = 1.5f
  private const val CHAR_HEIGHT = 5.0f
  private const val CHAR_HALF_W = 0.85f
  private const val CHAR_HALF_D = 0.65f
  private const val FALLEN_PARTS_DESTROY_HEIGHT = -500f

  fun findSpawnFeetPosition(
    services: List<RobloxInstance>,
    atCameraTarget: Vector3? = null,
  ): Vector3 {
    if (atCameraTarget != null) {
      val topY = supportHeightAt(
        parts = collectWorldParts(services, emptySet()),
        x = atCameraTarget.x,
        z = atCameraTarget.z,
        maxReferenceY = atCameraTarget.y + 4f,
      ) ?: 0f
      return Vector3(atCameraTarget.x, topY, atCameraTarget.z)
    }

    val allParts = collectWorldParts(services, emptySet())
    val spawns =
      allParts.filter { p ->
        p.className == "SpawnLocation" && (p.attributes["Enabled"]?.toBooleanStrictOrNull() ?: true)
      }
    val chosen = spawns.firstOrNull { it.attributes["Neutral"]?.toBooleanStrictOrNull() ?: true } ?: spawns.firstOrNull()
    if (chosen != null) {
      return Vector3(chosen.position.x, chosen.position.y + chosen.size.y * 0.5f, chosen.position.z)
    }

    val baseTop = supportHeightAt(allParts, 0f, 0f, maxReferenceY = 12f) ?: 0f
    return Vector3(0f, baseTop, 0f)
  }

  fun step(
    services: List<RobloxInstance>,
    state: CharacterRuntimeState,
    dtSec: Float,
    moveInputRight: Float,
    moveInputForward: Float,
    jumpRequested: Boolean,
    cameraYawDeg: Float,
    isShiftLock: Boolean,
  ): PlaytestStepOutput {
    val dt = dtSec.coerceIn(0.001f, 0.05f)
    val charModel = DataModelTreeOps.findById(services, state.characterModelId)
      ?: return PlaytestStepOutput(services, state, emptyList())

    val charPartIds = DataModelTreeOps.collectAllParts(listOf(charModel)).map { it.id }.toSet()
    val humanoidNode = charModel.children.firstOrNull { it.className == "Humanoid" || it.id == state.humanoidId }
    val rootPart = charModel.children.firstOrNull { it.name == "HumanoidRootPart" } ?: charModel.children.firstOrNull { it.isBasePart }

    val ws = DataModelTreeOps.findService(services, "Workspace")
    val gravity = ws?.attributes?.get("Gravity")?.toFloatOrNull()?.coerceIn(1f, 600f) ?: 196.2f
    val fallenHeight = ws?.attributes?.get("FallenPartsDestroyHeight")?.toFloatOrNull() ?: FALLEN_PARTS_DESTROY_HEIGHT

    val walkSpeed = (humanoidNode?.attributes?.get("WalkSpeed")?.toFloatOrNull() ?: 16f).coerceIn(0f, 150f)
    val jumpPower = (humanoidNode?.attributes?.get("JumpPower")?.toFloatOrNull() ?: 50f).coerceIn(0f, 300f)
    val maxHealth = (humanoidNode?.attributes?.get("MaxHealth")?.toFloatOrNull() ?: 100f).coerceAtLeast(1f)
    var health = (humanoidNode?.attributes?.get("Health")?.toFloatOrNull() ?: state.health).coerceIn(0f, maxHealth)
    state.maxHealth = maxHealth
    state.health = health

    val noCollisionPairs = collectNoCollisionPairs(services)
    val worldParts = collectWorldParts(services, charPartIds)
    val solidParts =
      worldParts.filter { wp ->
        wp.canCollide &&
          wp.className != "NegateOperation" &&
          charPartIds.none { cId -> (cId to wp.id) in noCollisionPairs }
      }

    var diedNow = false
    var respawnedNow = false

    // Handle active death/respawn timer
    if (state.isDead || health <= 0f) {
      if (!state.isDead) {
        state.isDead = true
        state.respawnTimerSec = 1.15f
        state.emoteKind = null
        state.emoteRemainingSec = 0f
        state.animState = CharacterAnimState.Dead
        state.velocity = Vector3.Zero
        diedNow = true
      } else {
        state.respawnTimerSec -= dt
        if (state.respawnTimerSec <= 0f) {
          val nextSpawn = findSpawnFeetPosition(services, null)
          state.spawnFeetPosition = nextSpawn
          state.feetPosition = nextSpawn
          state.velocity = Vector3.Zero
          state.isDead = false
          state.isGrounded = true
          state.health = maxHealth
          health = maxHealth
          state.animState = CharacterAnimState.Idle
          state.activeTouchIds.clear()
          respawnedNow = true
        }
      }
      val posed =
        poseAndCommitCharacter(
          services = services,
          charModel = charModel,
          humanoidNode = humanoidNode,
          state = state,
          dt = dt,
        )
      return PlaytestStepOutput(posed, state, emptyList(), diedTriggered = diedNow, respawnTriggered = respawnedNow)
    }

    // Cancel emote on movement or jump
    val inputMag = hypot(moveInputRight.toDouble(), moveInputForward.toDouble()).toFloat().coerceIn(0f, 1f)
    if (inputMag > 0.08f || jumpRequested) {
      state.emoteKind = null
      state.emoteRemainingSec = 0f
    } else if (state.emoteRemainingSec > 0f) {
      state.emoteRemainingSec -= dt
      if (state.emoteRemainingSec <= 0f) {
        state.emoteKind = null
      }
    }

    // Camera-relative horizontal movement direction
    val yawRad = Math.toRadians(cameraYawDeg.toDouble())
    val camFwdX = (-sin(yawRad)).toFloat()
    val camFwdZ = (-cos(yawRad)).toFloat()
    val camRightX = cos(yawRad).toFloat()
    val camRightZ = (-sin(yawRad)).toFloat()

    val rawMoveX = camFwdX * moveInputForward + camRightX * moveInputRight
    val rawMoveZ = camFwdZ * moveInputForward + camRightZ * moveInputRight
    val rawLen = hypot(rawMoveX.toDouble(), rawMoveZ.toDouble()).toFloat()
    val dirX = if (rawLen > 1e-4f) rawMoveX / rawLen else 0f
    val dirZ = if (rawLen > 1e-4f) rawMoveZ / rawLen else 0f

    val targetVx = dirX * walkSpeed * inputMag
    val targetVz = dirZ * walkSpeed * inputMag

    // Jump & gravity
    var vy = state.velocity.y
    if (state.isGrounded && jumpRequested) {
      vy = jumpPower
      state.isGrounded = false
    } else {
      vy -= gravity * dt
    }

    var fx = state.feetPosition.x
    var fy = state.feetPosition.y
    var fz = state.feetPosition.z

    // Horizontal integration with substep + step-up + X/Z wall slide
    val moveDx = targetVx * dt
    val moveDz = targetVz * dt
    val totalHoriz = hypot(moveDx.toDouble(), moveDz.toDouble()).toFloat()
    val steps = max(1, (totalHoriz / 0.35f).toInt().coerceAtMost(8))
    val stepDx = moveDx / steps
    val stepDz = moveDz / steps

    for (s in 0 until steps) {
      if (abs(stepDx) > 1e-5f) {
        val candX = fx + stepDx
        if (!collidesBodyAt(candX, fy + STEP_UP_MAX, fz, CHAR_HEIGHT - STEP_UP_MAX, solidParts)) {
          val stepFloor = findHighestFloorWithinFootprint(candX, fz, fy, fy + STEP_UP_MAX, solidParts)
          fx = candX
          if (stepFloor != null && stepFloor > fy && stepFloor <= fy + STEP_UP_MAX + 0.05f && vy <= 1f) {
            fy = stepFloor
            state.isGrounded = true
          }
        } else {
          // Blocked on X
        }
      }
      if (abs(stepDz) > 1e-5f) {
        val candZ = fz + stepDz
        if (!collidesBodyAt(fx, fy + STEP_UP_MAX, candZ, CHAR_HEIGHT - STEP_UP_MAX, solidParts)) {
          val stepFloor = findHighestFloorWithinFootprint(fx, candZ, fy, fy + STEP_UP_MAX, solidParts)
          fz = candZ
          if (stepFloor != null && stepFloor > fy && stepFloor <= fy + STEP_UP_MAX + 0.05f && vy <= 1f) {
            fy = stepFloor
            state.isGrounded = true
          }
        }
      }
    }

    // Vertical integration
    val prevFeetY = fy
    val nextFeetY = fy + vy * dt

    if (vy <= 0f) {
      val supportY = findHighestFloorWithinFootprint(fx, fz, nextFeetY - 0.15f, prevFeetY + STEP_UP_MAX, solidParts)
      if (supportY != null && nextFeetY <= supportY + 0.08f) {
        fy = supportY
        vy = 0f
        state.isGrounded = true
      } else {
        fy = nextFeetY
        state.isGrounded = false
      }
    } else {
      // Rising: check ceiling hit
      val ceilingHit = collidesBodyAt(fx, nextFeetY + 0.5f, fz, CHAR_HEIGHT - 0.5f, solidParts)
      if (ceilingHit) {
        vy = 0f
      } else {
        fy = nextFeetY
      }
      state.isGrounded = false
    }

    state.feetPosition = Vector3(fx, fy, fz)
    state.velocity = Vector3(targetVx, vy, targetVz)

    // Void check
    if (fy < fallenHeight) {
      state.health = 0f
      state.isDead = true
      state.respawnTimerSec = 1.0f
      state.animState = CharacterAnimState.Dead
      state.velocity = Vector3.Zero
      diedNow = true
      val posed = poseAndCommitCharacter(services, charModel, humanoidNode, state, dt)
      return PlaytestStepOutput(posed, state, emptyList(), diedTriggered = true, respawnTriggered = false)
    }

    // Character yaw alignment (Shift Lock faces camera direction; otherwise smooth turn to movement)
    if (isShiftLock) {
      state.yawDeg = cameraYawDeg
    } else if (inputMag > 0.05f && rawLen > 1e-4f) {
      val targetYaw = (atan2((-dirX).toDouble(), (-dirZ).toDouble()) * 180.0 / PI).toFloat()
      state.yawDeg = lerpAngleDeg(state.yawDeg, targetYaw, (dt * 14f).coerceIn(0f, 1f))
    }

    // Animation state classification
    val horizSpeed = hypot(targetVx.toDouble(), targetVz.toDouble()).toFloat()
    state.animState =
      when {
        !state.isGrounded && vy > 2.5f -> CharacterAnimState.Jump
        !state.isGrounded && vy <= 2.5f -> CharacterAnimState.Fall
        horizSpeed > 0.7f -> CharacterAnimState.Walk
        state.emoteKind != null && state.emoteRemainingSec > 0f -> state.emoteKind!!
        else -> CharacterAnimState.Idle
      }

    // Touch detection against ALL non-character BaseParts (including CanCollide=false triggers/killbricks)
    val hullPart =
      RobloxInstance(
        id = rootPart?.id ?: state.characterModelId,
        className = "Part",
        name = "TouchHull",
        position = Vector3(fx, fy + CHAR_HEIGHT * 0.5f, fz),
        size = Vector3(CHAR_HALF_W * 2f + 0.16f, CHAR_HEIGHT + 0.16f, CHAR_HALF_D * 2f + 0.16f),
        orientation = Vector3(0f, state.yawDeg, 0f),
      )
    val charTouchTargetId = rootPart?.id ?: charPartIds.firstOrNull() ?: state.characterModelId
    val nowTouching = mutableSetOf<String>()
    val newlyTouched = mutableListOf<Pair<String, String>>()
    for (wp in worldParts) {
      if (wp.className == "NegateOperation") continue
      val canTouch = wp.attributes["CanTouch"]?.toBooleanStrictOrNull() ?: true
      if (!canTouch) continue
      if (ViewportMath3D.obbsOverlap(hullPart, wp, skinTolerance = 0f)) {
        nowTouching.add(wp.id)
        if (wp.id !in state.activeTouchIds) {
          newlyTouched.add(wp.id to charTouchTargetId)
        }
      }
    }
    state.activeTouchIds.clear()
    state.activeTouchIds.addAll(nowTouching)

    val posedServices = poseAndCommitCharacter(services, charModel, humanoidNode, state, dt)
    return PlaytestStepOutput(
      updatedServices = posedServices,
      characterState = state,
      newlyTouchedWorldPartIds = newlyTouched,
      diedTriggered = diedNow,
      respawnTriggered = respawnedNow,
    )
  }

  private fun collectWorldParts(
    services: List<RobloxInstance>,
    excludedIds: Set<String>,
  ): List<RobloxInstance> {
    val ws = DataModelTreeOps.findService(services, "Workspace") ?: return emptyList()
    return DataModelTreeOps.collectAllParts(listOf(ws)).filter { it.id !in excludedIds }
  }

  private fun collectNoCollisionPairs(services: List<RobloxInstance>): Set<Pair<String, String>> {
    val ws = DataModelTreeOps.findService(services, "Workspace") ?: return emptySet()
    val allParts = DataModelTreeOps.collectAllParts(listOf(ws))
    val byId = allParts.associateBy { it.id }
    val byName = allParts.groupBy { it.name.lowercase() }
    val result = mutableSetOf<Pair<String, String>>()
    fun walk(nodes: List<RobloxInstance>, parentPart: RobloxInstance?) {
      for (n in nodes) {
        if (n.className == "NoCollisionConstraint") {
          val enabled = n.attributes["Enabled"]?.toBooleanStrictOrNull() ?: true
          if (enabled) {
            val p0 = n.attributes["Part0Id"]?.let { byId[it] }
              ?: n.attributes["Part0"]?.lowercase()?.let { byName[it]?.firstOrNull() }
              ?: parentPart
            val p1 = n.attributes["Part1Id"]?.let { byId[it] }
              ?: n.attributes["Part1"]?.lowercase()?.let { byName[it]?.firstOrNull() }
            if (p0 != null && p1 != null) {
              result.add(p0.id to p1.id)
              result.add(p1.id to p0.id)
            }
          }
        }
        val nextParent = if (n.isBasePart) n else parentPart
        if (n.children.isNotEmpty()) walk(n.children, nextParent)
      }
    }
    walk(ws.children, null)
    return result
  }

  private fun collidesBodyAt(
    fx: Float,
    bottomY: Float,
    fz: Float,
    boxHeight: Float,
    solidParts: List<RobloxInstance>,
  ): Boolean {
    if (boxHeight <= 0.1f) return false
    val charBox =
      RobloxInstance(
        className = "Part",
        name = "BodyCollider",
        position = Vector3(fx, bottomY + boxHeight * 0.5f, fz),
        size = Vector3(CHAR_HALF_W * 2f, boxHeight, CHAR_HALF_D * 2f),
      )
    return solidParts.any { solid -> ViewportMath3D.obbsOverlap(charBox, solid, skinTolerance = 0.03f) }
  }

  private fun supportHeightAt(
    parts: List<RobloxInstance>,
    x: Float,
    z: Float,
    maxReferenceY: Float,
  ): Float? = findHighestFloorWithinFootprint(x, z, -1000f, maxReferenceY, parts.filter { it.canCollide && it.className != "NegateOperation" })

  private fun findHighestFloorWithinFootprint(
    fx: Float,
    fz: Float,
    minY: Float,
    maxY: Float,
    solidParts: List<RobloxInstance>,
  ): Float? {
    var bestTop: Float? = null
    val offsets = arrayOf(
      0f to 0f,
      CHAR_HALF_W * 0.72f to 0f,
      -CHAR_HALF_W * 0.72f to 0f,
      0f to CHAR_HALF_D * 0.72f,
      0f to -CHAR_HALF_D * 0.72f,
    )
    for (p in solidParts) {
      // Quick broadphase AABB check
      val maxExtent = max(p.size.x, max(p.size.y, p.size.z)) * 0.9f + CHAR_HALF_W
      if (abs(fx - p.position.x) > maxExtent || abs(fz - p.position.z) > maxExtent) continue
      if (p.position.y - maxExtent > maxY || p.position.y + maxExtent < minY) continue

      val basis = ViewportMath3D.orientationToBasis(p.orientation)
      val hx = p.size.x * 0.5f
      val hy = p.size.y * 0.5f
      val hz = p.size.z * 0.5f

      // Fast exact path for flat / axis-aligned parts
      val isUpright = abs(p.orientation.x) < 1f && abs(p.orientation.z) < 1f
      if (isUpright) {
        val yaw = p.orientation.y
        for ((ox, oz) in offsets) {
          val wx = fx + ox
          val wz = fz + oz
          val dx = wx - p.position.x
          val dz = wz - p.position.z
          val localX: Float
          val localZ: Float
          if (abs(yaw) < 0.5f) {
            localX = dx
            localZ = dz
          } else {
            localX = dx * basis.right.x + dz * basis.right.z
            localZ = dx * basis.back.x + dz * basis.back.z
          }
          if (abs(localX) <= hx + 0.04f && abs(localZ) <= hz + 0.04f) {
            val topY =
              if (p.className == "WedgePart" || p.shape == com.example.engine.PartType.Wedge) {
                val frac = ((localZ + hz) / max(0.01f, p.size.z)).coerceIn(0f, 1f)
                p.position.y - hy + frac * p.size.y
              } else {
                p.position.y + hy
              }
            if (topY in minY..maxY && (bestTop == null || topY > bestTop)) {
              bestTop = topY
            }
          }
        }
      } else {
        // Rotated OBB / tilted obstacle: cast downward ray inside footprint
        for ((ox, oz) in offsets) {
          val ray = com.example.engine.Ray3D(
            origin = Vector3(fx + ox, maxY + 1.5f, fz + oz),
            dir = Vector3(0f, -1f, 0f),
          )
          val t = ViewportMath3D.intersectRayPart(ray, p)
          if (t != null) {
            val hitY = ray.origin.y - t
            if (hitY in minY..maxY && (bestTop == null || hitY > bestTop)) {
              bestTop = hitY
            }
          }
        }
      }
    }
    return bestTop
  }

  private fun lerpAngleDeg(fromDeg: Float, toDeg: Float, alpha: Float): Float {
    var diff = (toDeg - fromDeg) % 360f
    if (diff > 180f) diff -= 360f
    if (diff < -180f) diff += 360f
    return fromDeg + diff * alpha
  }

  private fun poseAndCommitCharacter(
    services: List<RobloxInstance>,
    charModel: RobloxInstance,
    humanoidNode: RobloxInstance?,
    state: CharacterRuntimeState,
    dt: Float,
  ): List<RobloxInstance> {
    val speed = hypot(state.velocity.x.toDouble(), state.velocity.z.toDouble()).toFloat()
    val freq =
      when (state.animState) {
        CharacterAnimState.Walk -> (7.5f + speed * 0.28f).coerceIn(6f, 14f)
        CharacterAnimState.Dance -> 8.5f
        CharacterAnimState.Wave -> 10f
        CharacterAnimState.Idle -> 2.2f
        else -> 4f
      }
    state.animTimeSec += dt * freq
    val phase = state.animTimeSec

    var armSwingX = 0f
    var legSwingX = 0f
    var rightArmZ = 0f
    var leftArmZ = 0f
    var kneeBendX = 0f
    var elbowBendX = 0f
    var torsoBobY = 0f
    var headYaw = 0f
    var headPitch = 0f
    var fallTiltZ = 0f

    when (state.animState) {
      CharacterAnimState.Idle -> {
        torsoBobY = sin(phase) * 0.03f
        rightArmZ = 3.5f + sin(phase) * 1.2f
        leftArmZ = -3.5f - sin(phase) * 1.2f
        armSwingX = sin(phase * 0.7f) * 2.5f
      }
      CharacterAnimState.Walk -> {
        val amp = (speed / 16f).coerceIn(0.45f, 1.3f)
        legSwingX = sin(phase) * 44f * amp
        armSwingX = -sin(phase) * 40f * amp
        kneeBendX = (abs(sin(phase)) * 22f * amp).coerceIn(0f, 35f)
        elbowBendX = (10f + abs(cos(phase)) * 12f * amp).coerceIn(0f, 30f)
        torsoBobY = abs(sin(phase)) * 0.14f * amp
      }
      CharacterAnimState.Jump -> {
        armSwingX = 145f
        rightArmZ = 16f
        leftArmZ = -16f
        legSwingX = 18f
        kneeBendX = -24f
      }
      CharacterAnimState.Fall -> {
        armSwingX = 125f
        rightArmZ = 24f
        leftArmZ = -24f
        legSwingX = -12f
        kneeBendX = -18f
        headPitch = -8f
      }
      CharacterAnimState.Dance -> {
        torsoBobY = abs(sin(phase * 1.4f)) * 0.35f
        armSwingX = sin(phase) * 55f
        rightArmZ = 95f + sin(phase * 1.5f) * 35f
        leftArmZ = -95f + cos(phase * 1.5f) * 35f
        legSwingX = sin(phase) * 22f
        headYaw = sin(phase * 0.75f) * 14f
      }
      CharacterAnimState.Wave -> {
        armSwingX = 10f
        rightArmZ = 142f + sin(phase * 1.6f) * 22f
        leftArmZ = -5f
        headYaw = -10f
      }
      CharacterAnimState.Dead -> {
        fallTiltZ = 82f
        torsoBobY = -1.65f
      }
    }

    val charBasis = ViewportMath3D.orientationToBasis(Vector3(0f, state.yawDeg, fallTiltZ))
    val baseOrigin = state.feetPosition + Vector3(0f, torsoBobY, 0f)

    fun toWorldPos(localPosFromFeet: Vector3): Vector3 =
      baseOrigin +
        charBasis.right * localPosFromFeet.x +
        charBasis.up * localPosFromFeet.y +
        charBasis.back * localPosFromFeet.z

    fun toWorldOrient(localOrientDeg: Vector3): Vector3 =
      Vector3(localOrientDeg.x, state.yawDeg + localOrientDeg.y, fallTiltZ + localOrientDeg.z)

    fun poseLimbSingle(
      pivotLocal: Vector3,
      length: Float,
      localOrientDeg: Vector3,
    ): Pair<Vector3, Vector3> {
      val b = ViewportMath3D.orientationToBasis(localOrientDeg)
      val downDir = b.up * -1f
      val centerLocal = pivotLocal + downDir * (length * 0.5f)
      return toWorldPos(centerLocal) to toWorldOrient(localOrientDeg)
    }

    fun poseLimbThree(
      pivotLocal: Vector3,
      upperLen: Float,
      lowerLen: Float,
      tipLen: Float,
      upperOrient: Vector3,
      lowerDeltaX: Float,
    ): List<Pair<Vector3, Vector3>> {
      val bUpper = ViewportMath3D.orientationToBasis(upperOrient)
      val dirUpper = bUpper.up * -1f
      val upperCenter = pivotLocal + dirUpper * (upperLen * 0.5f)
      val midJoint = pivotLocal + dirUpper * upperLen

      val lowerOrient = Vector3(upperOrient.x + lowerDeltaX, upperOrient.y, upperOrient.z)
      val bLower = ViewportMath3D.orientationToBasis(lowerOrient)
      val dirLower = bLower.up * -1f
      val lowerCenter = midJoint + dirLower * (lowerLen * 0.5f)
      val tipJoint = midJoint + dirLower * lowerLen
      val tipCenter = tipJoint + dirLower * (tipLen * 0.5f)

      return listOf(
        toWorldPos(upperCenter) to toWorldOrient(upperOrient),
        toWorldPos(lowerCenter) to toWorldOrient(lowerOrient),
        toWorldPos(tipCenter) to toWorldOrient(lowerOrient),
      )
    }

    val updatedChildren =
      if (state.rigType == GameAvatarType.R6) {
        val lArmPose = poseLimbSingle(Vector3(-1.5f, 4.0f, 0f), 2.0f, Vector3(-armSwingX, 0f, leftArmZ))
        val rArmPose = poseLimbSingle(Vector3(1.5f, 4.0f, 0f), 2.0f, Vector3(armSwingX, 0f, rightArmZ))
        val lLegPose = poseLimbSingle(Vector3(-0.5f, 2.0f, 0f), 2.0f, Vector3(legSwingX, 0f, 0f))
        val rLegPose = poseLimbSingle(Vector3(0.5f, 2.0f, 0f), 2.0f, Vector3(-legSwingX, 0f, 0f))
        charModel.children.map { ch ->
          when (ch.id) {
            humanoidNode?.id -> ch.copy(attributes = ch.attributes + ("Health" to state.health.toInt().toString()))
            else -> when (ch.name) {
              "HumanoidRootPart" -> ch.copy(position = toWorldPos(Vector3(0f, 3.0f, 0f)), orientation = toWorldOrient(Vector3.Zero))
              "Torso" -> ch.copy(position = toWorldPos(Vector3(0f, 3.0f, 0f)), orientation = toWorldOrient(Vector3.Zero))
              "Head" -> ch.copy(position = toWorldPos(Vector3(0f, 4.5f, 0f)), orientation = toWorldOrient(Vector3(headPitch, headYaw, 0f)))
              "Hat" -> ch.copy(position = toWorldPos(Vector3(0f, 5.15f, 0f)), orientation = toWorldOrient(Vector3(headPitch, headYaw, 0f)))
              "Left Arm" -> ch.copy(position = lArmPose.first, orientation = lArmPose.second)
              "Right Arm" -> ch.copy(position = rArmPose.first, orientation = rArmPose.second)
              "Left Leg" -> ch.copy(position = lLegPose.first, orientation = lLegPose.second)
              "Right Leg" -> ch.copy(position = rLegPose.first, orientation = rLegPose.second)
              else -> ch
            }
          }
        }
      } else {
        val lArm = poseLimbThree(Vector3(-1.5f, 3.9f, 0f), 0.8f, 0.7f, 0.3f, Vector3(-armSwingX, 0f, leftArmZ), elbowBendX)
        val rArm = poseLimbThree(Vector3(1.5f, 3.9f, 0f), 0.8f, 0.7f, 0.3f, Vector3(armSwingX, 0f, rightArmZ), if (state.animState == CharacterAnimState.Wave) 12f else elbowBendX)
        val lLeg = poseLimbThree(Vector3(-0.5f, 2.0f, 0f), 0.8f, 0.7f, 0.3f, Vector3(legSwingX, 0f, 0f), -kneeBendX)
        val rLeg = poseLimbThree(Vector3(0.5f, 2.0f, 0f), 0.8f, 0.7f, 0.3f, Vector3(-legSwingX, 0f, 0f), -kneeBendX)
        charModel.children.map { ch ->
          when (ch.id) {
            humanoidNode?.id -> ch.copy(attributes = ch.attributes + ("Health" to state.health.toInt().toString()))
            else -> when (ch.name) {
              "HumanoidRootPart" -> ch.copy(position = toWorldPos(Vector3(0f, 3.0f, 0f)), orientation = toWorldOrient(Vector3.Zero))
              "LowerTorso" -> ch.copy(position = toWorldPos(Vector3(0f, 2.2f, 0f)), orientation = toWorldOrient(Vector3.Zero))
              "UpperTorso" -> ch.copy(position = toWorldPos(Vector3(0f, 3.2f, 0f)), orientation = toWorldOrient(Vector3.Zero))
              "Head" -> ch.copy(position = toWorldPos(Vector3(0f, 4.6f, 0f)), orientation = toWorldOrient(Vector3(headPitch, headYaw, 0f)))
              "Hat" -> ch.copy(position = toWorldPos(Vector3(0f, 5.3f, 0f)), orientation = toWorldOrient(Vector3(headPitch, headYaw, 0f)))
              "LeftUpperArm" -> ch.copy(position = lArm[0].first, orientation = lArm[0].second)
              "LeftLowerArm" -> ch.copy(position = lArm[1].first, orientation = lArm[1].second)
              "LeftHand" -> ch.copy(position = lArm[2].first, orientation = lArm[2].second)
              "RightUpperArm" -> ch.copy(position = rArm[0].first, orientation = rArm[0].second)
              "RightLowerArm" -> ch.copy(position = rArm[1].first, orientation = rArm[1].second)
              "RightHand" -> ch.copy(position = rArm[2].first, orientation = rArm[2].second)
              "LeftUpperLeg" -> ch.copy(position = lLeg[0].first, orientation = lLeg[0].second)
              "LeftLowerLeg" -> ch.copy(position = lLeg[1].first, orientation = lLeg[1].second)
              "LeftFoot" -> ch.copy(position = lLeg[2].first, orientation = lLeg[2].second)
              "RightUpperLeg" -> ch.copy(position = rLeg[0].first, orientation = rLeg[0].second)
              "RightLowerLeg" -> ch.copy(position = rLeg[1].first, orientation = rLeg[1].second)
              "RightFoot" -> ch.copy(position = rLeg[2].first, orientation = rLeg[2].second)
              else -> ch
            }
          }
        }
      }

    return DataModelTreeOps.updateNode(services, charModel.id) { model ->
      model.copy(children = updatedChildren)
    }
  }
}
