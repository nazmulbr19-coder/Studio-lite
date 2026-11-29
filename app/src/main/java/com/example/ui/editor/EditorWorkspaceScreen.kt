package com.example.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.ViewSidebar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.DockZone
import com.example.data.PanelDockState
import com.example.data.StudioPanelId
import com.example.engine.DataModelTreeOps
import com.example.engine.PlaceTemplateType
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBlueBright
import com.example.ui.theme.StudioBlueDockOverlay
import com.example.ui.theme.StudioBluePrimary
import com.example.ui.theme.StudioDivider
import com.example.ui.theme.StudioPanelBorder
import com.example.ui.theme.StudioPanelHeader
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel
import kotlin.math.roundToInt

@Composable
fun EditorWorkspaceScreen(
  state: StudioUiState,
  viewModel: StudioViewModel,
  onOpenFilePicker: () -> Unit,
  onImportModelPicker: () -> Unit,
  onInstallPluginFilePicker: () -> Unit,
) {
  BackHandler {
    if (state.isPlaytesting && state.isEscapeMenuOpen) {
      viewModel.setEscapeMenuOpen(false)
    } else if (state.isPlaytesting) {
      viewModel.setEscapeMenuOpen(true)
    } else if (state.isViewportFullscreen) {
      viewModel.toggleViewportFullscreen()
    } else {
      viewModel.requestNavigateHome()
    }
  }

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .background(StudioBackground)
        .statusBarsPadding()
        .navigationBarsPadding()
  ) {
    StudioRibbonBar(
      state = state,
      onSelectRibbonTab = viewModel::selectRibbonTab,
      onSelectTool = viewModel::selectEditorTool,
      onUndo = viewModel::undo,
      onRedo = viewModel::redo,
      onToggleFullscreen = viewModel::toggleViewportFullscreen,
      onOpenHomeStartPage = viewModel::requestNavigateHome,
      onNewPlace = viewModel::requestNewPlace,
      onOpenFilePicker = onOpenFilePicker,
      onOpenFromRoblox = { viewModel.setOpenFromRobloxDialogVisible(true) },
      onSavePlace = viewModel::savePlaceToDevice,
      onExportPlace = { viewModel.openSaveFormatDialog(isSelection = false) },
      onPublishToRoblox = { publishAs -> viewModel.openPublishDialog(publishAs) },
      onOpenVersionHistory = { viewModel.setVersionHistoryDialogVisible(true) },
      onExportSelection = {
        viewModel.openSaveFormatDialog(isSelection = true)
      },
      onImportModelToToolbox = onImportModelPicker,
      onOpenInstallPluginRoblox = { viewModel.setInstallPluginRobloxDialogVisible(true) },
      onInstallPluginFromFile = onInstallPluginFilePicker,
      onOpenPluginManager = { viewModel.setPluginManagerDialogVisible(true) },
      onReloadPlugins = viewModel::reloadPlugins,
      onRunPlugin = viewModel::runInstalledPlugin,
      onOpenPluginsStore = viewModel::openToolboxToPlugins,
      onClickPluginToolbarButton = viewModel::clickPluginToolbarButton,
      onOpenPlaytestAvatar = { viewModel.setPlaytestAvatarDialogVisible(true) },
      onOpenGameSettings = { viewModel.setGameSettingsModalVisible(true) },
      onOpenSettingsModal = { viewModel.setSettingsModalVisible(true) },
      onOpenAccountModal = { viewModel.setAccountModalVisible(true) },
      onOpenAboutModal = { viewModel.setAboutModalVisible(true) },
      onInsertPart = { cls, shape -> viewModel.insertObject(cls, null, shape) },
      onInsertObjectModal = { viewModel.openInsertObjectModal(state.selectedInstanceId) },
      onCut = viewModel::cutSelectedInstance,
      onCopy = viewModel::copySelectedInstance,
      onPaste = viewModel::pasteIntoSelectedOrWorkspace,
      onDuplicate = viewModel::duplicateSelectedInstance,
      onDelete = viewModel::deleteSelectedInstance,
      onToggleRotateSnap = { enabled ->
        viewModel.updateSettings { it.copy(gridSnapRotateEnabled = enabled) }
      },
      onUpdateRotateSnapDeg = { deg ->
        viewModel.updateSettings { it.copy(gridSnapRotateDegrees = deg) }
      },
      onToggleMoveSnap = { enabled ->
        viewModel.updateSettings { it.copy(gridSnapMoveEnabled = enabled) }
      },
      onUpdateMoveSnapStuds = { studs ->
        viewModel.updateSettings { it.copy(gridSnapMoveStuds = studs) }
      },
      onToggleCollisions = {
        viewModel.updateSettings { it.copy(collisionsEnabled = !it.collisionsEnabled) }
      },
      onOpenColorPicker = { viewModel.openColorPicker(state.selectedInstanceId) },
      onOpenMaterialPicker = { viewModel.openMaterialPicker() },
      onOpenSurfacePicker = { viewModel.openSurfacePicker(state.selectedInstanceId) },
      onCsgOperation = viewModel::applyCsgOperation,
      onCreateConstraint = viewModel::createPartConstraint,
      onInsertAttachmentOrParticle = viewModel::insertAttachmentOrParticle,
      onOpenRigBuilder = { viewModel.setRigBuilderDialogVisible(true) },
      onOpenAnimationEditor = { viewModel.setAnimationEditorDialogVisible(true) },
      onOpenAccessoryFitting = { viewModel.setAccessoryFittingDialogVisible(true) },
      onTogglePanel = viewModel::togglePanel,
      onHideAllPanels = viewModel::hideAllPanels,
      onResetLayout = viewModel::resetPanelLayout,
      onToggleShadows = { viewModel.updateSettings { it.copy(showShadows = !it.showShadows) } },
      onResetCamera = viewModel::resetCamera,
      onOpenFlySpeedModal = { viewModel.setFlySpeedModalVisible(true) },
      onClearOutput = viewModel::clearOutput,
      onFocusCommandBar = viewModel::focusCommandBar,
      onTogglePlaytest = viewModel::togglePlaytest,
    )

    DockWorkspaceArea(
      state = state,
      viewModel = viewModel,
      modifier = Modifier.weight(1f).fillMaxWidth(),
    )
  }

  // Editor-specific dialogs
  state.colorPickerTargetId?.let { targetId ->
    val targetInst = DataModelTreeOps.findById(state.document.rootServices, targetId)
    if (targetInst != null) {
      ColorPickerDialog(
        initialColor = targetInst.color,
        onConfirm = { c3, bcName ->
          viewModel.applyColorToInstance(targetId, c3, bcName)
          viewModel.closeColorPicker()
        },
        onDismiss = viewModel::closeColorPicker,
      )
    }
  }

  if (state.insertObjectTargetParentId != null) {
    InsertObjectDialog(
      onSelectClass = { cls -> viewModel.insertObject(cls, state.insertObjectTargetParentId) },
      onDismiss = viewModel::closeInsertObjectModal,
    )
  }

  if (state.showMaterialPicker) {
    val primaryPart =
      (state.selectedInstanceIds + listOfNotNull(state.selectedInstanceId))
        .mapNotNull { DataModelTreeOps.findById(state.document.rootServices, it) }
        .firstOrNull { it.isBasePart }
    MaterialPickerDialog(
      initialMaterial = primaryPart?.material ?: com.example.engine.RobloxMaterial.Plastic,
      onSelect = { mat -> viewModel.applyMaterialToSelected(mat) },
      onDismiss = viewModel::closeMaterialPicker,
    )
  }

  state.surfacePickerTargetId?.let { targetId ->
    SurfacePickerDialog(
      onApply = { face, surface -> viewModel.applySurfaceToInstance(targetId, face, surface) },
      onDismiss = viewModel::closeSurfacePicker,
    )
  }

  if (state.showOpenFromRobloxDialog) {
    OpenFromRobloxDialog(
      activeAccount = state.activeAccount,
      cloudGames = state.cloudUserGames,
      localGames = state.localSavedGames,
      onOpenPlace = viewModel::openCloudOrLocalPlace,
      onOpenAccountModal = { viewModel.setAccountModalVisible(true) },
      onDismiss = { viewModel.setOpenFromRobloxDialogVisible(false) },
    )
  }

  if (state.showPublishDialog) {
    PublishToRobloxDialog(
      initialTitle = state.document.title,
      initialUniverseId = state.document.universeId,
      initialPlaceId = state.document.placeId,
      savedOpenCloudKey = state.settings.openCloudApiKey,
      publishAsMode = state.publishAsMode,
      activeAccount = state.activeAccount,
      onConfirm = viewModel::publishPlaceToRoblox,
      onDismiss = viewModel::closePublishDialog,
    )
  }

  if (state.showVersionHistoryDialog) {
    VersionHistoryDialog(
      placeTitle = state.document.title,
      linkedPlaceId = state.document.placeId,
      versions = state.placeVersions,
      onRestore = viewModel::restorePlaceVersion,
      onDownloadCloudVersion = viewModel::downloadCloudVersion,
      onDismiss = { viewModel.setVersionHistoryDialogVisible(false) },
    )
  }

  if (state.showInstallPluginRobloxDialog) {
    InstallPluginRobloxDialog(
      onInstall = viewModel::installPluginFromRoblox,
      onDismiss = { viewModel.setInstallPluginRobloxDialogVisible(false) },
    )
  }

  if (state.showPluginManagerDialog) {
    PluginManagerDialog(
      plugins = state.installedPlugins,
      onToggleEnabled = viewModel::togglePluginEnabled,
      onRemove = viewModel::removePlugin,
      onInstallFromRoblox = { viewModel.setInstallPluginRobloxDialogVisible(true) },
      onInstallFromFile = onInstallPluginFilePicker,
      onDismiss = { viewModel.setPluginManagerDialogVisible(false) },
    )
  }

  if (state.showRigBuilderDialog) {
    RigBuilderDialog(
      onInsertRig = viewModel::insertCharacterRig,
      onDismiss = { viewModel.setRigBuilderDialogVisible(false) },
    )
  }

  if (state.showAnimationEditorDialog) {
    AnimationEditorDialog(
      onCreateKeyframeSequence = {
        viewModel.insertObject("KeyframeSequence", state.selectedInstanceId)
      },
      onCreateAnimationInstance = {
        viewModel.insertObject("Animation", state.selectedInstanceId)
      },
      onDismiss = { viewModel.setAnimationEditorDialogVisible(false) },
    )
  }

  if (state.showAccessoryFittingDialog) {
    AccessoryFittingDialog(
      onInsertAccessory = { viewModel.insertObject("Accessory", state.selectedInstanceId) },
      onInsertAttachment = { viewModel.insertObject("Attachment", state.selectedInstanceId) },
      onDismiss = { viewModel.setAccessoryFittingDialogVisible(false) },
    )
  }

  state.renameTargetId?.let { renameId ->
    val targetInst = DataModelTreeOps.findById(state.document.rootServices, renameId)
    if (targetInst != null) {
      RenameObjectDialog(
        currentName = targetInst.name,
        onConfirm = { newName -> viewModel.renameInstance(renameId, newName) },
        onDismiss = viewModel::closeRenameDialog,
      )
    }
  }

  state.editingScriptId?.let { scriptId ->
    val scriptInst = DataModelTreeOps.findById(state.document.rootServices, scriptId)
    if (scriptInst != null) {
      ScriptEditorModal(
        scriptInstance = scriptInst,
        onSaveSource = { src -> viewModel.saveScriptSource(scriptId, src) },
        onRunScript = { src -> viewModel.runScriptInstance(scriptId, src) },
        onDismiss = viewModel::closeScriptEditor,
      )
    }
  }
}

@Composable
private fun DockWorkspaceArea(
  state: StudioUiState,
  viewModel: StudioViewModel,
  modifier: Modifier = Modifier,
) {
  val density = LocalDensity.current
  var workspaceSize by remember { mutableStateOf(IntSize.Zero) }
  var workspaceOrigin by remember { mutableStateOf(Offset.Zero) }
  var dragPreviewOffset by remember { mutableStateOf<Offset?>(null) }

  val topPanels =
    if (state.isViewportFullscreen) emptyList()
    else state.panelStates.values.filter { it.zone == DockZone.Top }
  val bottomPanels =
    if (state.isViewportFullscreen) emptyList()
    else state.panelStates.values.filter { it.zone == DockZone.Bottom }
  val leftPanels =
    if (state.isViewportFullscreen) emptyList()
    else state.panelStates.values.filter { it.zone == DockZone.Left }
  val rightPanels =
    if (state.isViewportFullscreen) emptyList()
    else state.panelStates.values.filter { it.zone == DockZone.Right }
  val floatingPanels =
    if (state.isViewportFullscreen) emptyList()
    else state.panelStates.values.filter { it.zone == DockZone.Floating }

  BoxWithConstraints(
    modifier =
      modifier.onGloballyPositioned { coords ->
        workspaceSize = coords.size
        workspaceOrigin = coords.positionInRoot()
      }
  ) {
    val metrics = state.dockMetrics
    val leftWidth = metrics.leftWidthDp.dp.coerceIn(140.dp, (maxWidth * 0.45f).coerceAtLeast(150.dp))
    val rightWidth = metrics.rightWidthDp.dp.coerceIn(140.dp, (maxWidth * 0.45f).coerceAtLeast(150.dp))
    val topHeight = metrics.topHeightDp.dp.coerceIn(100.dp, (maxHeight * 0.38f).coerceAtLeast(110.dp))
    val bottomHeight = metrics.bottomHeightDp.dp.coerceIn(100.dp, (maxHeight * 0.42f).coerceAtLeast(110.dp))

    Column(modifier = Modifier.fillMaxSize()) {
      if (topPanels.isNotEmpty()) {
        HorizontalPanelStack(
          panels = topPanels,
          splitRatio = metrics.topStackRatio,
          state = state,
          viewModel = viewModel,
          workspaceOrigin = workspaceOrigin,
          workspaceSize = workspaceSize,
          onDragPreview = { dragPreviewOffset = it },
          onSplitRatioDelta = { deltaRatio -> viewModel.adjustStackSplitRatio(DockZone.Top, deltaRatio) },
          modifier = Modifier.fillMaxWidth().height(topHeight),
        )
        PaneSplitDivider(
          isVertical = false,
          onDragDeltaPx = { dy ->
            with(density) { viewModel.adjustDockPaneSize(DockZone.Top, dy.toDp().value) }
          },
        )
      }

      Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
        if (leftPanels.isNotEmpty()) {
          VerticalPanelStack(
            panels = leftPanels,
            splitRatio = metrics.leftStackRatio,
            state = state,
            viewModel = viewModel,
            workspaceOrigin = workspaceOrigin,
            workspaceSize = workspaceSize,
            onDragPreview = { dragPreviewOffset = it },
            onSplitRatioDelta = { deltaRatio -> viewModel.adjustStackSplitRatio(DockZone.Left, deltaRatio) },
            modifier = Modifier.width(leftWidth).fillMaxHeight(),
          )
          PaneSplitDivider(
            isVertical = true,
            onDragDeltaPx = { dx ->
              with(density) { viewModel.adjustDockPaneSize(DockZone.Left, dx.toDp().value) }
            },
          )
        }

        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
          Viewport3DCanvas(
            services = state.document.rootServices,
            selectedInstanceId = state.selectedInstanceId,
            selectedInstanceIds = state.selectedInstanceIds,
            activeTool = state.activeTool,
            camera = state.camera,
            settings = state.settings,
            isPlaytesting = state.isPlaytesting,
            playtestCharacterModelId = state.playtestCharacterModelId,
            onOrbitCamera = viewModel::orbitCamera,
            onZoomCamera = viewModel::zoomCamera,
            onMoveCameraLocal = viewModel::moveCameraLocal,
            onResetCamera = viewModel::resetCamera,
            onPickInstance = viewModel::pickInstanceFromViewport,
            onToggleModelSelectionMode = viewModel::toggleModelSelectionMode,
            onOpenFlySpeedModal = { viewModel.setFlySpeedModalVisible(true) },
            onBeginGizmoTransform = viewModel::beginGizmoTransform,
            onUpdateGizmoTransform = viewModel::applyGizmoTransformFrame,
            onCommitGizmoTransform = viewModel::commitGizmoTransform,
            onSelectGui = { id -> viewModel.selectInstance(id) },
            onUpdateGuiInstance = viewModel::applyDirectGuiUpdate,
            onPlaytestButtonClick = viewModel::logPlaytestUiClick,
            playtestOverlay = {
              PlaytestOverlayUi(
                services = state.document.rootServices,
                activeAccount = state.activeAccount,
                settings = state.settings,
                camera = state.camera,
                playtestCharacterModelId = state.playtestCharacterModelId,
                isShiftLockActive = state.isShiftLockActive,
                isEscapeMenuOpen = state.isEscapeMenuOpen,
                activeEscapeMenuTab = state.activeEscapeMenuTab,
                isPlayerListVisible = state.isPlayerListVisible,
                isChatOpen = state.isChatOpen,
                chatMessages = state.chatMessages,
                activeBubbleChat = state.activeBubbleChat,
                playtestStats = state.playtestStats,
                onMoveInput = viewModel::setPlaytestMovementInput,
                onJump = viewModel::triggerPlaytestJump,
                onToggleShiftLock = viewModel::toggleShiftLock,
                onSetEscapeMenuOpen = viewModel::setEscapeMenuOpen,
                onSelectEscapeMenuTab = viewModel::selectEscapeMenuTab,
                onTogglePlayerList = viewModel::togglePlaytestPlayerList,
                onToggleChat = viewModel::togglePlaytestChat,
                onSendChatMessage = viewModel::sendPlaytestChatMessage,
                onResetCharacter = viewModel::resetPlaytestCharacter,
                onLeavePlaytest = viewModel::stopPlaytest,
                onUpdateSettings = viewModel::updateSettings,
              )
            },
          )
        }

        if (rightPanels.isNotEmpty()) {
          PaneSplitDivider(
            isVertical = true,
            onDragDeltaPx = { dx ->
              with(density) { viewModel.adjustDockPaneSize(DockZone.Right, dx.toDp().value) }
            },
          )
          VerticalPanelStack(
            panels = rightPanels,
            splitRatio = metrics.rightStackRatio,
            state = state,
            viewModel = viewModel,
            workspaceOrigin = workspaceOrigin,
            workspaceSize = workspaceSize,
            onDragPreview = { dragPreviewOffset = it },
            onSplitRatioDelta = { deltaRatio -> viewModel.adjustStackSplitRatio(DockZone.Right, deltaRatio) },
            modifier = Modifier.width(rightWidth).fillMaxHeight(),
          )
        }
      }

      if (bottomPanels.isNotEmpty()) {
        PaneSplitDivider(
          isVertical = false,
          onDragDeltaPx = { dy ->
            with(density) { viewModel.adjustDockPaneSize(DockZone.Bottom, dy.toDp().value) }
          },
        )
        HorizontalPanelStack(
          panels = bottomPanels,
          splitRatio = metrics.bottomStackRatio,
          state = state,
          viewModel = viewModel,
          workspaceOrigin = workspaceOrigin,
          workspaceSize = workspaceSize,
          onDragPreview = { dragPreviewOffset = it },
          onSplitRatioDelta = { deltaRatio -> viewModel.adjustStackSplitRatio(DockZone.Bottom, deltaRatio) },
          modifier = Modifier.fillMaxWidth().height(bottomHeight),
        )
      }
    }

    // Floating Windows Layer
    floatingPanels.forEach { panel ->
      Box(
        modifier =
          Modifier
            .offset { IntOffset(panel.floatX.roundToInt(), panel.floatY.roundToInt()) }
            .width(panel.floatWidthDp.dp)
            .height(panel.floatHeightDp.dp)
      ) {
        DockablePanelCard(
          panel = panel,
          state = state,
          viewModel = viewModel,
          workspaceOrigin = workspaceOrigin,
          workspaceSize = workspaceSize,
          isFloating = true,
          onDragPreview = { dragPreviewOffset = it },
          onResizeDrag = { dxPx, dyPx ->
            with(density) {
              viewModel.resizeFloatingPanel(panel.panelId, dxPx.toDp().value, dyPx.toDp().value)
            }
          },
          modifier = Modifier.fillMaxSize(),
        )
      }
    }

    // Plugin DockWidgetPluginGui Windows Layer
    if (!state.isViewportFullscreen) {
      val enabledPluginIds = state.installedPlugins.filter { it.enabled }.map { it.id }.toSet()
      state.pluginDockWidgets
        .filter { it.enabled && it.pluginId in enabledPluginIds }
        .forEach { widget ->
          PluginDockWidgetWindow(
            widget = widget,
            onMove = { dx, dy -> viewModel.movePluginWidget(widget.widgetId, dx, dy) },
            onResize = { dw, dh -> viewModel.resizePluginWidget(widget.widgetId, dw, dh) },
            onClose = { viewModel.setPluginWidgetEnabled(widget.widgetId, false) },
            onButtonClick = { btn -> viewModel.invokePluginWidgetButton(btn.id) },
            onTextChange = { node, txt -> viewModel.updatePluginWidgetText(node.id, txt) },
          )
        }
    }

    // Blue Dock Drop-Zone Overlay + Live Drag Preview Pill
    if (state.draggingPanel != null) {
      DockDropZoneOverlay(hoveredZone = state.hoveredDockZone)
      dragPreviewOffset?.let { pos ->
        Surface(
          color = StudioBluePrimary.copy(alpha = 0.88f),
          shape = RoundedCornerShape(10.dp),
          shadowElevation = 10.dp,
          modifier =
            Modifier
              .offset { IntOffset((pos.x - 65f).roundToInt(), (pos.y - 20f).roundToInt()) }
              .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(10.dp)),
        ) {
          Text(
            text = "${state.draggingPanel.title} -> ${state.hoveredDockZone?.name ?: "Float"}",
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun VerticalPanelStack(
  panels: List<PanelDockState>,
  splitRatio: Float,
  state: StudioUiState,
  viewModel: StudioViewModel,
  workspaceOrigin: Offset,
  workspaceSize: IntSize,
  onDragPreview: (Offset?) -> Unit,
  onSplitRatioDelta: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  BoxWithConstraints(modifier = modifier) {
    val totalPx = with(LocalDensity.current) { maxHeight.toPx().coerceAtLeast(1f) }
    Column(modifier = Modifier.fillMaxSize()) {
      if (panels.size == 2) {
        DockablePanelCard(
          panel = panels[0],
          state = state,
          viewModel = viewModel,
          workspaceOrigin = workspaceOrigin,
          workspaceSize = workspaceSize,
          onDragPreview = onDragPreview,
          modifier = Modifier.fillMaxWidth().weight(splitRatio),
        )
        PaneSplitDivider(
          isVertical = false,
          onDragDeltaPx = { dy -> onSplitRatioDelta(dy / totalPx) },
        )
        DockablePanelCard(
          panel = panels[1],
          state = state,
          viewModel = viewModel,
          workspaceOrigin = workspaceOrigin,
          workspaceSize = workspaceSize,
          onDragPreview = onDragPreview,
          modifier = Modifier.fillMaxWidth().weight(1f - splitRatio),
        )
      } else {
        panels.forEach { panel ->
          DockablePanelCard(
            panel = panel,
            state = state,
            viewModel = viewModel,
            workspaceOrigin = workspaceOrigin,
            workspaceSize = workspaceSize,
            onDragPreview = onDragPreview,
            modifier = Modifier.fillMaxWidth().weight(1f),
          )
        }
      }
    }
  }
}

@Composable
private fun HorizontalPanelStack(
  panels: List<PanelDockState>,
  splitRatio: Float,
  state: StudioUiState,
  viewModel: StudioViewModel,
  workspaceOrigin: Offset,
  workspaceSize: IntSize,
  onDragPreview: (Offset?) -> Unit,
  onSplitRatioDelta: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  BoxWithConstraints(modifier = modifier) {
    val totalPx = with(LocalDensity.current) { maxWidth.toPx().coerceAtLeast(1f) }
    Row(modifier = Modifier.fillMaxSize()) {
      if (panels.size == 2) {
        DockablePanelCard(
          panel = panels[0],
          state = state,
          viewModel = viewModel,
          workspaceOrigin = workspaceOrigin,
          workspaceSize = workspaceSize,
          onDragPreview = onDragPreview,
          modifier = Modifier.fillMaxHeight().weight(splitRatio),
        )
        PaneSplitDivider(
          isVertical = true,
          onDragDeltaPx = { dx -> onSplitRatioDelta(dx / totalPx) },
        )
        DockablePanelCard(
          panel = panels[1],
          state = state,
          viewModel = viewModel,
          workspaceOrigin = workspaceOrigin,
          workspaceSize = workspaceSize,
          onDragPreview = onDragPreview,
          modifier = Modifier.fillMaxHeight().weight(1f - splitRatio),
        )
      } else {
        panels.forEach { panel ->
          DockablePanelCard(
            panel = panel,
            state = state,
            viewModel = viewModel,
            workspaceOrigin = workspaceOrigin,
            workspaceSize = workspaceSize,
            onDragPreview = onDragPreview,
            modifier = Modifier.fillMaxHeight().weight(1f),
          )
        }
      }
    }
  }
}

@Composable
private fun PaneSplitDivider(
  isVertical: Boolean,
  onDragDeltaPx: (Float) -> Unit,
) {
  Box(
    modifier =
      (if (isVertical) Modifier.width(6.dp).fillMaxHeight()
      else Modifier.height(6.dp).fillMaxWidth())
        .background(StudioDivider)
        .pointerInput(isVertical) {
          detectDragGestures { change, dragAmount ->
            change.consume()
            onDragDeltaPx(if (isVertical) dragAmount.x else dragAmount.y)
          }
        },
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        (if (isVertical) Modifier.width(2.dp).height(26.dp)
        else Modifier.height(2.dp).width(26.dp))
          .clip(RoundedCornerShape(1.dp))
          .background(StudioPanelBorder)
    )
  }
}

@Composable
private fun DockablePanelCard(
  panel: PanelDockState,
  state: StudioUiState,
  viewModel: StudioViewModel,
  workspaceOrigin: Offset,
  workspaceSize: IntSize,
  onDragPreview: (Offset?) -> Unit,
  modifier: Modifier = Modifier,
  isFloating: Boolean = false,
  onResizeDrag: ((Float, Float) -> Unit)? = null,
) {
  var titleBarRootPos by remember { mutableStateOf(Offset.Zero) }
  var pointerLocal by remember { mutableStateOf(Offset.Zero) }
  var dragAccumX by remember { mutableFloatStateOf(0f) }
  var dragAccumY by remember { mutableFloatStateOf(0f) }

  Surface(
    color = StudioSurface,
    shape = RoundedCornerShape(if (isFloating) 10.dp else 0.dp),
    shadowElevation = if (isFloating) 12.dp else 0.dp,
    modifier =
      modifier
        .border(1.dp, StudioPanelBorder, RoundedCornerShape(if (isFloating) 10.dp else 0.dp))
        .testTag("panel_${panel.panelId.name.lowercase()}"),
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      Column(modifier = Modifier.fillMaxSize()) {
        // Draggable Title Bar with Dock/Float & Close controls
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(StudioPanelHeader)
              .onGloballyPositioned { titleBarRootPos = it.positionInRoot() }
              .pointerInput(panel.panelId, workspaceSize, workspaceOrigin) {
                detectDragGestures(
                  onDragStart = { startOffset ->
                    pointerLocal = startOffset
                    dragAccumX = 0f
                    dragAccumY = 0f
                    viewModel.startDraggingPanel(panel.panelId)
                    onDragPreview(titleBarRootPos + startOffset - workspaceOrigin)
                  },
                  onDrag = { change, dragAmount ->
                    change.consume()
                    dragAccumX += dragAmount.x
                    dragAccumY += dragAmount.y
                    if (isFloating) {
                      viewModel.moveFloatingPanel(panel.panelId, dragAmount.x, dragAmount.y)
                    }
                    val rootPt =
                      titleBarRootPos + pointerLocal + Offset(dragAccumX, dragAccumY) - workspaceOrigin
                    onDragPreview(rootPt)
                    val zone = hitTestDockZone(rootPt, workspaceSize)
                    viewModel.updateHoveredDockZone(zone)
                  },
                  onDragEnd = {
                    val rootPt =
                      titleBarRootPos + pointerLocal + Offset(dragAccumX, dragAccumY) - workspaceOrigin
                    val zone = hitTestDockZone(rootPt, workspaceSize) ?: DockZone.Floating
                    onDragPreview(null)
                    viewModel.completePanelDrop(
                      panelId = panel.panelId,
                      zone = zone,
                      floatX = (rootPt.x - 100f).coerceAtLeast(8f),
                      floatY = (rootPt.y - 16f).coerceAtLeast(8f),
                    )
                  },
                  onDragCancel = {
                    onDragPreview(null)
                    viewModel.completePanelDrop(panel.panelId, panel.zone, panel.floatX, panel.floatY)
                  },
                )
              }
              .padding(horizontal = 8.dp, vertical = 5.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Default.DragIndicator,
            contentDescription = "Drag panel to dock or float",
            tint = StudioTextSecondary,
            modifier = Modifier.size(15.dp),
          )
          Spacer(modifier = Modifier.width(5.dp))
          Text(
            text = panel.panelId.title,
            style = MaterialTheme.typography.titleSmall,
            color = StudioTextPrimary,
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = { viewModel.togglePanelFloatDock(panel.panelId) },
            modifier = Modifier.size(22.dp).testTag("dock_float_${panel.panelId.name.lowercase()}"),
          ) {
            Icon(
              imageVector = if (isFloating) Icons.Default.ViewSidebar else Icons.Default.PictureInPictureAlt,
              contentDescription = if (isFloating) "Dock ${panel.panelId.title}" else "Float ${panel.panelId.title}",
              tint = StudioTextSecondary,
              modifier = Modifier.size(13.dp),
            )
          }
          Spacer(modifier = Modifier.width(2.dp))
          IconButton(
            onClick = { viewModel.togglePanel(panel.panelId) },
            modifier = Modifier.size(22.dp).testTag("close_panel_${panel.panelId.name.lowercase()}"),
          ) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "Hide ${panel.panelId.title}",
              tint = StudioTextSecondary,
              modifier = Modifier.size(14.dp),
            )
          }
        }

        // Panel Body
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          when (panel.panelId) {
            StudioPanelId.Explorer ->
              ExplorerPanelContent(
                services = state.document.rootServices,
                selectedIds = state.selectedInstanceIds,
                isMultiSelectMode = state.isMultiSelectMode,
                hasClipboard = state.clipboardInstances.isNotEmpty(),
                expandedIds = state.expandedNodeIds,
                searchQuery = state.explorerSearchQuery,
                onSearchChange = viewModel::updateExplorerSearch,
                onToggleMultiSelectMode = viewModel::toggleMultiSelectMode,
                onSelect = viewModel::selectInstance,
                onToggleExpand = viewModel::toggleExpandNode,
                onInsertInto = { id -> viewModel.openInsertObjectModal(id) },
                onSelectChildren = viewModel::selectChildren,
                onExpandSubtree = { id ->
                  if (id == "ALL") viewModel.expandAllNodes() else viewModel.expandAllNodes(id)
                },
                onCollapseAll = viewModel::collapseAllNodes,
                onCut = { id ->
                  if (id !in state.selectedInstanceIds) viewModel.selectInstances(listOf(id))
                  viewModel.cutSelectedInstance()
                },
                onCopy = { id ->
                  if (id !in state.selectedInstanceIds) viewModel.selectInstances(listOf(id))
                  viewModel.copySelectedInstance()
                },
                onPasteInto = { id -> viewModel.pasteIntoSelectedOrWorkspace(id) },
                onDuplicate = { id ->
                  if (id !in state.selectedInstanceIds) viewModel.selectInstances(listOf(id))
                  viewModel.duplicateSelectedInstance()
                },
                onDelete = { id ->
                  if (id !in state.selectedInstanceIds) viewModel.selectInstances(listOf(id))
                  viewModel.deleteSelectedInstance()
                },
                onRename = viewModel::openRenameDialog,
                onGroupModel = { id ->
                  if (id !in state.selectedInstanceIds) viewModel.selectInstances(listOf(id))
                  viewModel.groupSelectedIntoModel()
                },
                onUngroup = { id ->
                  viewModel.selectInstances(listOf(id))
                  viewModel.ungroupSelectedContainer()
                },
                onZoomTo = viewModel::zoomToInstance,
                onExportSelection = { id ->
                  val target = DataModelTreeOps.findById(state.document.rootServices, id)
                  if (target == null || target.isService) {
                    viewModel.showToast("Select a non-service object to export")
                  } else {
                    viewModel.selectInstances(listOf(id))
                    viewModel.openSaveFormatDialog(isSelection = true)
                  }
                },
                onEditScript = viewModel::openScriptEditor,
              )

            StudioPanelId.Properties -> {
              val activeIds =
                state.selectedInstanceIds.ifEmpty { listOfNotNull(state.selectedInstanceId).toSet() }
              val selectedList =
                activeIds.mapNotNull { DataModelTreeOps.findById(state.document.rootServices, it) }
              val primary = selectedList.firstOrNull()
              val parentName =
                primary?.let { inst ->
                  DataModelTreeOps.findParentId(state.document.rootServices, inst.id)?.let { pid ->
                    DataModelTreeOps.findById(state.document.rootServices, pid)?.name
                  }
                } ?: "Workspace"
              PropertiesPanelContent(
                selectedInstances = selectedList,
                parentName = parentName,
                searchQuery = state.propertiesSearchQuery,
                onSearchChange = viewModel::updatePropertiesSearch,
                onUpdateSelected = viewModel::updateSelectedInstance,
                onOpenColorPicker = viewModel::openColorPicker,
                onOpenSurfacePicker = viewModel::openSurfacePicker,
                onOpenScriptEditor = viewModel::openScriptEditor,
              )
            }

            StudioPanelId.Output ->
              OutputPanelContent(
                logs = state.outputLogs,
                filter = state.outputFilter,
                commandHistory = state.commandHistory,
                focusCommandBarTick = state.commandBarFocusTick,
                onSelectFilter = viewModel::selectOutputFilter,
                onClear = viewModel::clearOutput,
                onRunCommand = viewModel::runLuaCommand,
              )

            StudioPanelId.Toolbox ->
              ToolboxPanelContent(
                activeTab = state.toolboxTab,
                activeCategory = state.toolboxCategory,
                activePriceFilter = state.toolboxPriceFilter,
                searchQuery = state.toolboxSearchQuery,
                catalogItems = state.toolboxCatalogItems,
                isLoadingCatalog = state.isLoadingToolboxCatalog,
                catalogStatusMessage = state.toolboxStatusMessage,
                catalogIsError = state.toolboxStatusIsError,
                importedModels = state.toolboxUserModels,
                installedPlugins = state.installedPlugins,
                onSelectTab = viewModel::selectToolboxTab,
                onSelectCategory = viewModel::selectToolboxCategory,
                onSelectPriceFilter = viewModel::selectToolboxPriceFilter,
                onSearchQueryChange = viewModel::updateToolboxSearchQuery,
                onSearchSubmit = viewModel::searchCreatorStore,
                onSelectCatalogItem = viewModel::selectToolboxCatalogItem,
                onInsertPart = { cls, shape -> viewModel.insertObject(cls, "SVC_Workspace", shape) },
                onInsertCustomModel = viewModel::insertToolboxModel,
                onRunPlugin = viewModel::runInstalledPlugin,
              )
          }
        }
      }

      if (isFloating && onResizeDrag != null) {
        Icon(
          imageVector = Icons.Default.OpenInFull,
          contentDescription = "Resize window",
          tint = StudioTextSecondary,
          modifier =
            Modifier
              .align(Alignment.BottomEnd)
              .size(20.dp)
              .padding(3.dp)
              .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                  change.consume()
                  onResizeDrag(dragAmount.x, dragAmount.y)
                }
              },
        )
      }
    }
  }
}

private fun hitTestDockZone(pt: Offset, size: IntSize): DockZone? {
  if (size.width <= 0 || size.height <= 0) return null
  val rx = pt.x / size.width.toFloat()
  val ry = pt.y / size.height.toFloat()
  return when {
    rx < 0.18f -> DockZone.Left
    rx > 0.82f -> DockZone.Right
    ry < 0.18f -> DockZone.Top
    ry > 0.82f -> DockZone.Bottom
    rx in 0.34f..0.66f && ry in 0.34f..0.66f -> DockZone.Floating
    else -> DockZone.Floating
  }
}

@Composable
private fun DockDropZoneOverlay(hoveredZone: DockZone?) {
  Box(modifier = Modifier.fillMaxSize()) {
    DropZoneHighlight("Left", hoveredZone == DockZone.Left, Modifier.align(Alignment.CenterStart).fillMaxHeight().width(86.dp).padding(8.dp))
    DropZoneHighlight("Right", hoveredZone == DockZone.Right, Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(86.dp).padding(8.dp))
    DropZoneHighlight("Top", hoveredZone == DockZone.Top, Modifier.align(Alignment.TopCenter).fillMaxWidth().height(72.dp).padding(8.dp))
    DropZoneHighlight("Bottom", hoveredZone == DockZone.Bottom, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(72.dp).padding(8.dp))
    DropZoneHighlight("Float", hoveredZone == DockZone.Floating, Modifier.align(Alignment.Center).size(128.dp, 86.dp))
  }
}

@Composable
private fun DropZoneHighlight(label: String, isHovered: Boolean, modifier: Modifier) {
  Box(
    modifier =
      modifier
        .clip(RoundedCornerShape(12.dp))
        .background(if (isHovered) StudioBluePrimary.copy(alpha = 0.55f) else StudioBlueDockOverlay)
        .border(
          width = if (isHovered) 2.5.dp else 1.5.dp,
          color = if (isHovered) StudioBlueBright else StudioBluePrimary,
          shape = RoundedCornerShape(12.dp),
        ),
    contentAlignment = Alignment.Center,
  ) {
    Text(label, style = MaterialTheme.typography.titleSmall, color = Color.White)
  }
}
