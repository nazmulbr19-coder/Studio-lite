package com.example.engine.playtest

import com.example.engine.DataModelTreeOps
import com.example.engine.GameAvatarType
import com.example.engine.OutputLogLevel
import com.example.engine.PlaceTemplateType
import com.example.engine.PlaceTemplates
import com.example.engine.RobloxInstance
import com.example.engine.Vector3
import com.example.engine.luau.LuauEngineHost
import com.example.engine.luau.PluginDockWidgetRuntime
import com.example.engine.luau.PluginToolbarButtonRuntime
import com.example.engine.luau.RobloxLuauEngine
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaytestPhysicsTest {

  private fun createBaseplateWithCharacter(
    rigType: GameAvatarType = GameAvatarType.R6,
    feetOrigin: Vector3 = Vector3(0f, 1f, 0f),
    extraWorkspaceParts: List<RobloxInstance> = emptyList(),
  ): Pair<List<RobloxInstance>, CharacterRuntimeState> {
    var services = PlaceTemplates.create(PlaceTemplateType.Baseplate)
    val charRig = PlaceTemplates.createCharacterRig(
      rigType = rigType,
      origin = feetOrigin,
      rigName = "Player1",
      walkSpeed = 16f,
      jumpPower = 50f,
    )
    val ws = DataModelTreeOps.findService(services, "Workspace")!!
    services =
      DataModelTreeOps.updateNode(services, ws.id) { w ->
        w.copy(children = w.children + extraWorkspaceParts + charRig)
      }
    val humanoid = charRig.children.first { it.className == "Humanoid" }
    val state =
      CharacterRuntimeState(
        characterModelId = charRig.id,
        humanoidId = humanoid.id,
        rigType = rigType,
        feetPosition = feetOrigin,
        spawnFeetPosition = Vector3(0f, 1f, 0f),
        isGrounded = true,
      )
    return services to state
  }

  @Test
  fun gravityPullsAirborneCharacterOntoBaseplate() {
    val (initialServices, state) = createBaseplateWithCharacter(
      feetOrigin = Vector3(30f, 12f, 30f),
    )
    state.isGrounded = false

    var services = initialServices
    var sawFalling = false
    repeat(60) {
      val out = PlaytestPhysicsController.step(
        services = services,
        state = state,
        dtSec = 1f / 60f,
        moveInputRight = 0f,
        moveInputForward = 0f,
        jumpRequested = false,
        cameraYawDeg = 0f,
        isShiftLock = false,
      )
      services = out.updatedServices
      if (state.animState == CharacterAnimState.Fall) {
        sawFalling = true
      }
    }

    assertTrue("Expected character to enter Fall state while descending", sawFalling)
    assertTrue("Expected character to land on Baseplate", state.isGrounded)
    assertEquals(0f, state.feetPosition.y, 0.08f)
    assertEquals(CharacterAnimState.Idle, state.animState)
  }

  @Test
  fun jumpPowerImpulseLiftsCharacterAndTransitionsJumpToFall() {
    val (initialServices, state) = createBaseplateWithCharacter(
      feetOrigin = Vector3(0f, 1f, 0f),
    )

    val jumpOut = PlaytestPhysicsController.step(
      services = initialServices,
      state = state,
      dtSec = 1f / 60f,
      moveInputRight = 0f,
      moveInputForward = 0f,
      jumpRequested = true,
      cameraYawDeg = 0f,
      isShiftLock = false,
    )
    assertEquals(50f, state.velocity.y, 0.01f)
    assertFalse(state.isGrounded)
    assertEquals(CharacterAnimState.Jump, state.animState)
    assertTrue(state.feetPosition.y > 1.5f)

    var services = jumpOut.updatedServices
    var reachedApexAndFell = false
    repeat(40) {
      val stepOut = PlaytestPhysicsController.step(
        services = services,
        state = state,
        dtSec = 1f / 60f,
        moveInputRight = 0f,
        moveInputForward = 0f,
        jumpRequested = false,
        cameraYawDeg = 0f,
        isShiftLock = false,
      )
      services = stepOut.updatedServices
      if (state.animState == CharacterAnimState.Fall) {
        reachedApexAndFell = true
      }
    }
    assertTrue("Expected character to transition from Jump to Fall after apex", reachedApexAndFell)
  }

  @Test
  fun obbWallStopsMovementWhileSmallStepUpClimbs() {
    val tallWall = RobloxInstance(
      id = "WALL_1",
      className = "Part",
      name = "TallWall",
      position = Vector3(0f, 4f, -12f),
      size = Vector3(20f, 8f, 2f),
      anchored = true,
      canCollide = true,
    )
    val lowStep = RobloxInstance(
      id = "STEP_1",
      className = "Part",
      name = "SmallStep",
      position = Vector3(24f, 0.5f, -4f),
      size = Vector3(8f, 1f, 4f),
      anchored = true,
      canCollide = true,
    )

    // Test tall wall blocking forward movement along -Z
    val (wallServices0, wallState) = createBaseplateWithCharacter(
      feetOrigin = Vector3(0f, 1f, -6f),
      extraWorkspaceParts = listOf(tallWall),
    )
    var wallServices = wallServices0
    repeat(60) {
      wallServices = PlaytestPhysicsController.step(
        services = wallServices,
        state = wallState,
        dtSec = 1f / 60f,
        moveInputRight = 0.25f,
        moveInputForward = 1f,
        jumpRequested = false,
        cameraYawDeg = 0f,
        isShiftLock = false,
      ).updatedServices
    }
    // Wall front face is at Z = -11; character front half depth is 0.65 -> stopped before passing -10.35
    assertTrue("Character should not clip through tall wall: z=${wallState.feetPosition.z}", wallState.feetPosition.z > -11.2f)
    assertTrue("Character should slide along X while blocked on Z: x=${wallState.feetPosition.x}", wallState.feetPosition.x > 0.5f)

    // Test 1-stud step-up (14 frames @ 16 studs/s = 3.73 studs forward, placing feet on step spanning Z=-2..-6)
    val (stepServices0, stepState) = createBaseplateWithCharacter(
      feetOrigin = Vector3(24f, 0f, 0f),
      extraWorkspaceParts = listOf(lowStep),
    )
    var stepServices = stepServices0
    repeat(14) {
      stepServices = PlaytestPhysicsController.step(
        services = stepServices,
        state = stepState,
        dtSec = 1f / 60f,
        moveInputRight = 0f,
        moveInputForward = 1f,
        jumpRequested = false,
        cameraYawDeg = 0f,
        isShiftLock = false,
      ).updatedServices
    }
    assertEquals(1f, stepState.feetPosition.y, 0.08f)
  }

  @Test
  fun noCollisionConstraintLetsCharacterPassThroughSolidPart() {
    val barrier = RobloxInstance(
      id = "BARRIER_1",
      className = "Part",
      name = "GhostDoor",
      position = Vector3(0f, 3f, -10f),
      size = Vector3(20f, 6f, 2f),
      anchored = true,
      canCollide = true,
    )
    val (services0, state) = createBaseplateWithCharacter(
      feetOrigin = Vector3(0f, 1f, -6f),
      extraWorkspaceParts = listOf(barrier),
    )
    val charRoot = DataModelTreeOps.findById(services0, state.characterModelId)!!
      .children.first { it.name == "HumanoidRootPart" }
    val ncc = RobloxInstance(
      id = "NCC_1",
      className = "NoCollisionConstraint",
      name = "DoorPass",
      attributes = mapOf(
        "Part0Id" to charRoot.id,
        "Part1Id" to barrier.id,
        "Enabled" to "true",
      ),
    )
    val ws = DataModelTreeOps.findService(services0, "Workspace")!!
    var services = DataModelTreeOps.updateNode(services0, ws.id) { w ->
      w.copy(children = w.children + ncc)
    }

    repeat(50) {
      services = PlaytestPhysicsController.step(
        services = services,
        state = state,
        dtSec = 1f / 60f,
        moveInputRight = 0f,
        moveInputForward = 1f,
        jumpRequested = false,
        cameraYawDeg = 0f,
        isShiftLock = false,
      ).updatedServices
    }

    assertTrue("Expected character to pass through barrier at Z=-10, got z=${state.feetPosition.z}", state.feetPosition.z < -11.5f)
  }

  @Test
  fun fallingIntoVoidTriggersDeathAndRespawnsAtSpawnLocation() {
    val (services0, state) = createBaseplateWithCharacter(
      feetOrigin = Vector3(0f, -499.5f, 0f),
    )
    state.isGrounded = false
    state.velocity = Vector3(0f, -60f, 0f)

    val deathOut = PlaytestPhysicsController.step(
      services = services0,
      state = state,
      dtSec = 1f / 60f,
      moveInputRight = 0f,
      moveInputForward = 0f,
      jumpRequested = false,
      cameraYawDeg = 0f,
      isShiftLock = false,
    )
    assertTrue("Falling past -500 should trigger diedTriggered", deathOut.diedTriggered)
    assertTrue(state.isDead)
    assertEquals(CharacterAnimState.Dead, state.animState)

    var services = deathOut.updatedServices
    var respawned = false
    repeat(80) {
      val next = PlaytestPhysicsController.step(
        services = services,
        state = state,
        dtSec = 1f / 60f,
        moveInputRight = 0f,
        moveInputForward = 0f,
        jumpRequested = false,
        cameraYawDeg = 0f,
        isShiftLock = false,
      )
      services = next.updatedServices
      if (next.respawnTriggered) respawned = true
    }

    assertTrue("Character should respawn after death timer", respawned)
    assertFalse(state.isDead)
    assertEquals(100f, state.health, 0.01f)
    assertEquals(1f, state.feetPosition.y, 0.1f)
  }

  @Test
  fun touchedDetectsNonCollideTriggerAndShiftLockLocksYaw() {
    val lava = RobloxInstance(
      id = "KILL_BRICK",
      className = "Part",
      name = "KillBrick",
      position = Vector3(0f, 1.5f, -5f),
      size = Vector3(6f, 1f, 6f),
      anchored = true,
      canCollide = false,
      attributes = mapOf("CanTouch" to "true"),
    )
    val (services0, state) = createBaseplateWithCharacter(
      feetOrigin = Vector3(0f, 1f, -5f),
      extraWorkspaceParts = listOf(lava),
    )

    val out = PlaytestPhysicsController.step(
      services = services0,
      state = state,
      dtSec = 1f / 60f,
      moveInputRight = 0f,
      moveInputForward = 0f,
      jumpRequested = false,
      cameraYawDeg = 135f,
      isShiftLock = true,
    )

    assertEquals(135f, state.yawDeg, 0.01f)
    assertTrue(
      "Expected KillBrick touch event",
      out.newlyTouchedWorldPartIds.any { it.first == "KILL_BRICK" },
    )
  }

  @Test
  fun proceduralR6AndR15AnimationsPoseLimbsAndEmotes() {
    for (rigType in listOf(GameAvatarType.R6, GameAvatarType.R15)) {
      val (services0, state) = createBaseplateWithCharacter(rigType = rigType)
      val walkOut = PlaytestPhysicsController.step(
        services = services0,
        state = state,
        dtSec = 0.04f,
        moveInputRight = 0f,
        moveInputForward = 1f,
        jumpRequested = false,
        cameraYawDeg = 0f,
        isShiftLock = false,
      )
      assertEquals(CharacterAnimState.Walk, state.animState)
      val charModelWalk = DataModelTreeOps.findById(walkOut.updatedServices, state.characterModelId)!!
      val limbName = if (rigType == GameAvatarType.R6) "Right Arm" else "RightUpperArm"
      val limbWalk = charModelWalk.children.first { it.name == limbName }
      assertTrue("Expected $rigType limb to swing during walk", abs(limbWalk.orientation.x) > 1f)

      // Dance emote pose
      state.velocity = Vector3.Zero
      state.emoteKind = CharacterAnimState.Dance
      state.emoteRemainingSec = 3f
      val danceOut = PlaytestPhysicsController.step(
        services = walkOut.updatedServices,
        state = state,
        dtSec = 0.04f,
        moveInputRight = 0f,
        moveInputForward = 0f,
        jumpRequested = false,
        cameraYawDeg = 0f,
        isShiftLock = false,
      )
      assertEquals(CharacterAnimState.Dance, state.animState)
      val charModelDance = DataModelTreeOps.findById(danceOut.updatedServices, state.characterModelId)!!
      val limbDance = charModelDance.children.first { it.name == limbName }
      assertTrue("Expected $rigType arm angle raised for Dance", abs(limbDance.orientation.z) > 30f)

      // Wave emote pose
      state.emoteKind = CharacterAnimState.Wave
      state.emoteRemainingSec = 3f
      val waveOut = PlaytestPhysicsController.step(
        services = danceOut.updatedServices,
        state = state,
        dtSec = 0.04f,
        moveInputRight = 0f,
        moveInputForward = 0f,
        jumpRequested = false,
        cameraYawDeg = 0f,
        isShiftLock = false,
      )
      assertEquals(CharacterAnimState.Wave, state.animState)
      val charModelWave = DataModelTreeOps.findById(waveOut.updatedServices, state.characterModelId)!!
      val limbWave = charModelWave.children.first { it.name == limbName }
      assertTrue("Expected $rigType right arm raised for Wave", limbWave.orientation.z > 100f)
    }
  }

  @Test
  fun luauPlaytestTouchedKillbrickDamagesHumanoidAndFiresDied() {
    val lava = RobloxInstance(
      id = "LAVA_PAD",
      className = "Part",
      name = "LavaPad",
      position = Vector3(0f, 1.5f, 0f),
      size = Vector3(8f, 1f, 8f),
      anchored = true,
      canCollide = false,
      attributes = mapOf("CanTouch" to "true"),
    )
    val (services0, state) = createBaseplateWithCharacter(
      feetOrigin = Vector3(0f, 1f, 0f),
      extraWorkspaceParts = listOf(lava),
    )

    val playerInst = RobloxInstance(
      id = "PLR_Local",
      className = "Player",
      name = "Tester",
      attributes = mapOf(
        "UserId" to "42",
        "DisplayName" to "Tester",
        "CharacterId" to state.characterModelId,
      ),
    )
    val playersSvc = DataModelTreeOps.findService(services0, "Players")!!
    var services = DataModelTreeOps.updateNode(services0, playersSvc.id) { p ->
      p.copy(children = p.children + playerInst)
    }

    val logs = mutableListOf<Pair<String, OutputLogLevel>>()
    val host = object : LuauEngineHost {
      override fun getServices(): List<RobloxInstance> = services
      override fun commitServices(newServices: List<RobloxInstance>) {
        services = newServices
      }
      override fun getSelectedIds(): Set<String> = emptySet()
      override fun setSelectedIds(ids: Set<String>) {}
      override fun isPlaytesting(): Boolean = true
      override fun onSetWaypoint(name: String) {}
      override fun onLog(message: String, level: OutputLogLevel) {
        logs.add(message to level)
      }
      override fun onClearOutput() {
        logs.clear()
      }
      override fun onUpsertToolbarButton(button: PluginToolbarButtonRuntime) {}
      override fun onUpsertDockWidget(widget: PluginDockWidgetRuntime) {}
    }

    val engine = RobloxLuauEngine(host)
    engine.syncFromHost()
    engine.setPlaytestLocalPlayer(playerInst.id)

    val scriptRes = engine.executeScript(
      source =
        """
        local Players = game:GetService("Players")
        local lp = Players.LocalPlayer
        assert(lp ~= nil, "LocalPlayer missing")
        assert(lp.Character ~= nil, "LocalPlayer.Character missing")
        local hum = lp.Character:FindFirstChildOfClass("Humanoid")
        assert(hum ~= nil, "Humanoid missing")
        hum.Died:Connect(function()
          print("PlayerDiedSignalFired")
        end)
        local lava = workspace:FindFirstChild("LavaPad")
        lava.Touched:Connect(function(hit)
          local h = hit.Parent and hit.Parent:FindFirstChildOfClass("Humanoid")
          if h then
            h:TakeDamage(100)
          end
        end)
        """.trimIndent(),
      chunkName = "KillScript",
    )
    assertTrue("Luau killscript failed: ${scriptRes.exceptionOrNull()} | logs=$logs", scriptRes.isSuccess)

    val stepOut = PlaytestPhysicsController.step(
      services = services,
      state = state,
      dtSec = 1f / 60f,
      moveInputRight = 0f,
      moveInputForward = 0f,
      jumpRequested = false,
      cameraYawDeg = 0f,
      isShiftLock = false,
    )
    services = stepOut.updatedServices

    val touchedPairs = stepOut.newlyTouchedWorldPartIds
    assertTrue("Expected LAVA_PAD touch", touchedPairs.any { it.first == "LAVA_PAD" })
    for ((worldPartId, charPartId) in touchedPairs) {
      engine.firePartTouched(worldPartId, charPartId)
    }

    val charModelAfter = DataModelTreeOps.findById(services, state.characterModelId)!!
    val humAfter = charModelAfter.children.first { it.className == "Humanoid" }
    assertEquals("0", humAfter.attributes["Health"])
    assertTrue("Expected Humanoid.Died log, got $logs", logs.any { it.first.contains("PlayerDiedSignalFired") })
  }
}
