package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.engine.DataModelTreeOps
import com.example.engine.GameAvatarType
import com.example.engine.PlaceTemplateType
import com.example.engine.Vector3
import com.example.ui.theme.MobileStudioTheme
import com.example.viewmodel.StudioViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w960dp-h540dp-land")
class StudioUiIntegrationTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private fun createViewModel(): StudioViewModel =
    StudioViewModel(ApplicationProvider.getApplicationContext<Application>())

  private fun waitUntilCondition(timeoutMs: Long = 8_000L, predicate: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (!predicate() && System.currentTimeMillis() < deadline) {
      ShadowLooper.idleMainLooper()
      composeTestRule.waitForIdle()
      if (predicate()) break
      Thread.sleep(25L)
    }
    ShadowLooper.idleMainLooper()
    composeTestRule.waitForIdle()
    assertTrue("Condition timed out after ${timeoutMs}ms", predicate())
  }

  @Test
  fun startPageTabs_andTemplateLaunch_enterEditorCleanly() {
    val vm = createViewModel()
    composeTestRule.setContent {
      MobileStudioTheme {
        MobileStudioRoot(viewModel = vm, onLaunchExternalUri = {})
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("start_nav_recent").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("start_nav_mygames").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("start_nav_sharedwithme").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("start_nav_groupgames").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("start_nav_home").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("banner_new_baseplate").assertIsDisplayed().performClick()
    waitUntilCondition { vm.uiState.value.isInEditor }
    composeTestRule.onNodeWithTag("viewport_3d_canvas").assertIsDisplayed()
  }

  @Test
  fun multiSelectionUndoRedo_andNestedModelUngroupDelete_areAtomic() {
    val vm = createViewModel()
    composeTestRule.setContent {
      MobileStudioTheme {
        MobileStudioRoot(viewModel = vm, onLaunchExternalUri = {})
      }
    }
    vm.openTemplate(PlaceTemplateType.EmptyPlace, "AuditPlace")
    waitUntilCondition { vm.uiState.value.isInEditor }

    // Toggle Model/Part mode twice via viewport button
    val initialWhole = vm.uiState.value.settings.selectModelsWhole
    composeTestRule.onNodeWithTag("viewport_model_mode_toggle").performClick()
    composeTestRule.waitForIdle()
    assertEquals(!initialWhole, vm.uiState.value.settings.selectModelsWhole)
    composeTestRule.onNodeWithTag("viewport_model_mode_toggle").performClick()
    composeTestRule.waitForIdle()
    assertEquals(initialWhole, vm.uiState.value.settings.selectModelsWhole)

    // Insert 2 parts into Workspace
    vm.insertObject("Part", parentId = "SVC_Workspace")
    val idA = vm.uiState.value.selectedInstanceId!!
    vm.insertObject("Part", parentId = "SVC_Workspace")
    val idB = vm.uiState.value.selectedInstanceId!!

    val partA0 = DataModelTreeOps.findById(vm.uiState.value.document.rootServices, idA)!!
    val partB0 = DataModelTreeOps.findById(vm.uiState.value.document.rootServices, idB)!!

    // Atomic multi-selection gizmo move + undo + redo
    vm.selectInstances(listOf(idA, idB))
    vm.beginGizmoTransform()
    vm.applyGizmoTransformFrame(
      mapOf(
        idA to partA0.copy(position = partA0.position + Vector3(4f, 0f, 0f)),
        idB to partB0.copy(position = partB0.position + Vector3(4f, 0f, 0f)),
      )
    )
    vm.commitGizmoTransform("Move 2 parts (+4 studs)")

    val movedA = DataModelTreeOps.findById(vm.uiState.value.document.rootServices, idA)!!
    val movedB = DataModelTreeOps.findById(vm.uiState.value.document.rootServices, idB)!!
    assertEquals(partA0.position.x + 4f, movedA.position.x, 1e-3f)
    assertEquals(partB0.position.x + 4f, movedB.position.x, 1e-3f)

    vm.undo()
    val undoneA = DataModelTreeOps.findById(vm.uiState.value.document.rootServices, idA)!!
    val undoneB = DataModelTreeOps.findById(vm.uiState.value.document.rootServices, idB)!!
    assertEquals(partA0.position.x, undoneA.position.x, 1e-3f)
    assertEquals(partB0.position.x, undoneB.position.x, 1e-3f)

    vm.redo()
    val redoneA = DataModelTreeOps.findById(vm.uiState.value.document.rootServices, idA)!!
    assertEquals(partA0.position.x + 4f, redoneA.position.x, 1e-3f)

    // Group into Model, then ungroup while also having a nested child selected (nested filter check)
    vm.selectInstances(listOf(idA, idB))
    vm.groupSelectedIntoModel()
    val outerModelId = vm.uiState.value.selectedInstanceId!!
    val outerModel = DataModelTreeOps.findById(vm.uiState.value.document.rootServices, outerModelId)!!
    assertEquals("Model", outerModel.className)
    assertEquals(2, outerModel.children.size)

    vm.selectInstances(listOf(outerModelId, idA))
    vm.ungroupSelectedContainer()
    assertNull(DataModelTreeOps.findById(vm.uiState.value.document.rootServices, outerModelId))
    assertNotNull(DataModelTreeOps.findById(vm.uiState.value.document.rootServices, idA))
    assertNotNull(DataModelTreeOps.findById(vm.uiState.value.document.rootServices, idB))
  }

  @Test
  fun gameSettingsR6_andPlaytestLifecycle_openEscapeMenuAndRestoreDataModel() {
    val vm = createViewModel()
    composeTestRule.setContent {
      MobileStudioTheme {
        MobileStudioRoot(viewModel = vm, onLaunchExternalUri = {})
      }
    }
    vm.openTemplate(PlaceTemplateType.Baseplate, "PlaytestAudit")
    waitUntilCondition { vm.uiState.value.isInEditor }

    // Switch avatar type to R6 via Game Settings API & verify sync
    vm.updateGameSettings(
      title = "PlaytestAudit",
      avatarType = GameAvatarType.R6,
      gravity = 196.2f,
      walkSpeed = 20f,
      jumpPower = 55f,
    )
    assertEquals(GameAvatarType.R6, vm.uiState.value.document.avatarType)
    assertEquals(GameAvatarType.R6, vm.uiState.value.settings.playtestAvatarRig)

    // Start Playtest -> R6 rig spawned in Workspace
    vm.startPlaytest(atCamera = false)
    waitUntilCondition { vm.uiState.value.isPlaytesting }

    val charModelId = vm.uiState.value.playtestCharacterModelId
    assertNotNull(charModelId)
    val charModel = DataModelTreeOps.findById(vm.uiState.value.document.rootServices, charModelId)
    assertNotNull(charModel)
    assertTrue(charModel!!.children.any { it.name == "Torso" })
    assertEquals(GameAvatarType.R6, vm.uiState.value.playtestStats.rigType)

    // Open Escape Menu and verify solo server message + Leave
    composeTestRule.onNodeWithTag("playtest_roblox_menu_btn").assertIsDisplayed().performClick()
    waitUntilCondition { vm.uiState.value.isEscapeMenuOpen }
    composeTestRule.onNodeWithTag("playtest_escape_menu").assertIsDisplayed()
    composeTestRule
      .onNodeWithText("Playtest in Mobile Studio only you are in this server.")
      .performScrollTo()
      .assertIsDisplayed()

    composeTestRule.onNodeWithTag("escape_leave_btn").performClick()
    waitUntilCondition { !vm.uiState.value.isPlaytesting }
    assertFalse(vm.uiState.value.isPlaytesting)
    assertNull(DataModelTreeOps.findById(vm.uiState.value.document.rootServices, charModelId))
  }

  @Test
  fun luauCommandBar_createsInstanceAndLogsToOutput() {
    val vm = createViewModel()
    composeTestRule.setContent {
      MobileStudioTheme {
        MobileStudioRoot(viewModel = vm, onLaunchExternalUri = {})
      }
    }
    vm.openTemplate(PlaceTemplateType.EmptyPlace, "LuauAudit")
    waitUntilCondition { vm.uiState.value.isInEditor }

    vm.runLuaCommand("""local p = Instance.new("Part"); p.Name = "LuaHardenedPart"; p.Parent = workspace; print("LUAU_OK")""")
    ShadowLooper.idleMainLooper()
    composeTestRule.waitForIdle()
    val ws = DataModelTreeOps.findService(vm.uiState.value.document.rootServices, "Workspace")!!
    assertTrue(ws.children.any { it.name == "LuaHardenedPart" })
    assertTrue(vm.uiState.value.outputLogs.any { it.message.contains("LUAU_OK") })
  }
}
