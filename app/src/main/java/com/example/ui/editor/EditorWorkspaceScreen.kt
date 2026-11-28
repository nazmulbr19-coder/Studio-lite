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
  onExportPlacePicker: () -> Unit,
) {
  BackHandler {
    if (state.isViewportFullscreen) {
      viewModel.toggleViewportFullscreen()
    } else {
      viewModel.navigateToHomeStartPage()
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
      onOpenHomeStartPage = viewModel::navigateToHomeStartPage,
      onNewPlace = { viewModel.openTemplate(PlaceTemplateType.Baseplate) },
      onOpenFilePicker = onOpenFilePicker,
      onSavePlace = viewModel::savePlaceToDevice,
      onExportPlace = onExportPlacePicker,
      onOpenGameSettings = { viewModel.setGameSettingsModalVisible(true) },
      onOpenSettingsModal = { viewModel.setSettingsModalVisible(true) },
      onOpenAccountModal = { viewModel.setAccountModalVisible(true) },
      onOpenAboutModal = { viewModel.setAboutModalVisible(true) },
      onInsertPart = { cls, shape -> viewModel.insertObject(cls, "SVC_Workspace", shape) },
      onInsertObjectModal = { viewModel.openInsertObjectModal(state.selectedInstanceId) },
      onCopy = viewModel::copySelectedInstance,
      onPaste = viewModel::pasteIntoSelectedOrWorkspace,
      onDuplicate = viewModel::duplicateSelectedInstance,
      onDelete = viewModel::deleteSelectedInstance,
      onToggleCollisions = {
        viewModel.updateSettings { it.copy(collisionsEnabled = !it.collisionsEnabled) }
      },
      onOpenColorPicker = { viewModel.openColorPicker(state.selectedInstanceId) },
      onApplyMaterial = viewModel::applyMaterialToSelected,
      onOpenSurfacePicker = { viewModel.openSurfacePicker(state.selectedInstanceId) },
      onTogglePanel = viewModel::togglePanel,
      onHideAllPanels = viewModel::hideAllPanels,
      onResetLayout = viewModel::resetPanelLayout,
      onToggleShadows = { viewModel.updateSettings { it.copy(showShadows = !it.showShadows) } },
      onResetCamera = viewModel::resetCamera,
      onOpenFlySpeedModal = { viewModel.setFlySpeedModalVisible(true) },
      onClearOutput = viewModel::clearOutput,
      onLogPlaytestNotice = {
        viewModel.logOutput(
          "Playtest (${state.document.avatarType.displayName}) queued — full R6/R15 runtime arrives in Playtest phase.",
        )
        viewModel.showToast("Playtest preview logged in Output")
      },
    )

    // Workspace Area with Docked & Floating Panels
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

  state.surfacePickerTargetId?.let { targetId ->
    SurfacePickerDialog(
      onApply = { face, surface -> viewModel.applySurfaceToInstance(targetId, face, surface) },
      onDismiss = viewModel::closeSurfacePicker,
    )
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
    val sideWidth = (maxWidth * 0.34f).coerceIn(170.dp, 280.dp)
    val vertHeight = (maxHeight * 0.25f).coerceIn(120.dp, 210.dp)

    Column(modifier = Modifier.fillMaxSize()) {
      if (topPanels.isNotEmpty()) {
        Row(
          modifier = Modifier.fillMaxWidth().height(vertHeight),
          horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          topPanels.forEach { panel ->
            DockablePanelCard(
              panel = panel,
              state = state,
              viewModel = viewModel,
              workspaceOrigin = workspaceOrigin,
              workspaceSize = workspaceSize,
              modifier = Modifier.weight(1f).fillMaxHeight(),
            )
          }
        }
      }

      Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
        if (leftPanels.isNotEmpty()) {
          Column(
            modifier = Modifier.width(sideWidth).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            leftPanels.forEach { panel ->
              DockablePanelCard(
                panel = panel,
                state = state,
                viewModel = viewModel,
                workspaceOrigin = workspaceOrigin,
                workspaceSize = workspaceSize,
                modifier = Modifier.fillMaxWidth().weight(1f),
              )
            }
          }
        }

        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
          Viewport3DCanvas(
            services = state.document.rootServices,
            selectedInstanceId = state.selectedInstanceId,
            activeTool = state.activeTool,
            camera = state.camera,
            showShadows = state.settings.showShadows,
            onOrbitCamera = viewModel::orbitCamera,
            onZoomCamera = viewModel::zoomCamera,
            onMoveCameraLocal = viewModel::moveCameraLocal,
            onResetCamera = viewModel::resetCamera,
            onSelectInstance = viewModel::selectInstance,
          )
        }

        if (rightPanels.isNotEmpty()) {
          Column(
            modifier = Modifier.width(sideWidth).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            rightPanels.forEach { panel ->
              DockablePanelCard(
                panel = panel,
                state = state,
                viewModel = viewModel,
                workspaceOrigin = workspaceOrigin,
                workspaceSize = workspaceSize,
                modifier = Modifier.fillMaxWidth().weight(1f),
              )
            }
          }
        }
      }

      if (bottomPanels.isNotEmpty()) {
        Row(
          modifier = Modifier.fillMaxWidth().height(vertHeight),
          horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          bottomPanels.forEach { panel ->
            DockablePanelCard(
              panel = panel,
              state = state,
              viewModel = viewModel,
              workspaceOrigin = workspaceOrigin,
              workspaceSize = workspaceSize,
              modifier = Modifier.weight(1f).fillMaxHeight(),
            )
          }
        }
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
          onResizeDrag = { dxPx, dyPx ->
            with(density) {
              viewModel.resizeFloatingPanel(panel.panelId, dxPx.toDp().value, dyPx.toDp().value)
            }
          },
          modifier = Modifier.fillMaxSize(),
        )
      }
    }

    // Blue Dock Drop-Zone Overlay when dragging any panel title bar
    if (state.draggingPanel != null) {
      DockDropZoneOverlay(hoveredZone = state.hoveredDockZone)
    }
  }
}

@Composable
private fun DockablePanelCard(
  panel: PanelDockState,
  state: StudioUiState,
  viewModel: StudioViewModel,
  workspaceOrigin: Offset,
  workspaceSize: IntSize,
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
        // Draggable Title Bar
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
                    val zone = hitTestDockZone(rootPt, workspaceSize)
                    viewModel.updateHoveredDockZone(zone)
                  },
                  onDragEnd = {
                    val rootPt =
                      titleBarRootPos + pointerLocal + Offset(dragAccumX, dragAccumY) - workspaceOrigin
                    val zone = hitTestDockZone(rootPt, workspaceSize) ?: DockZone.Floating
                    viewModel.completePanelDrop(
                      panelId = panel.panelId,
                      zone = zone,
                      floatX = (rootPt.x - 100f).coerceAtLeast(8f),
                      floatY = (rootPt.y - 16f).coerceAtLeast(8f),
                    )
                  },
                  onDragCancel = {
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
                selectedId = state.selectedInstanceId,
                expandedIds = state.expandedNodeIds,
                searchQuery = state.explorerSearchQuery,
                onSearchChange = viewModel::updateExplorerSearch,
                onSelect = viewModel::selectInstance,
                onToggleExpand = viewModel::toggleExpandNode,
                onInsertInto = { id -> viewModel.openInsertObjectModal(id) },
                onExpandAll = viewModel::expandAllNodes,
                onDuplicate = { id ->
                  viewModel.selectInstance(id)
                  viewModel.duplicateSelectedInstance()
                },
                onDelete = { id ->
                  viewModel.selectInstance(id)
                  viewModel.deleteSelectedInstance()
                },
                onGroupModel = { id ->
                  viewModel.selectInstance(id)
                  viewModel.groupSelectedIntoModel()
                },
                onZoomTo = viewModel::zoomToInstance,
              )

            StudioPanelId.Properties -> {
              val selected =
                DataModelTreeOps.findById(state.document.rootServices, state.selectedInstanceId)
              PropertiesPanelContent(
                selected = selected,
                onUpdateSelected = viewModel::updateSelectedInstance,
                onOpenColorPicker = viewModel::openColorPicker,
                onOpenSurfacePicker = viewModel::openSurfacePicker,
              )
            }

            StudioPanelId.Output ->
              OutputPanelContent(
                logs = state.outputLogs,
                onClear = viewModel::clearOutput,
                onRunCommand = viewModel::runLuaCommand,
              )

            StudioPanelId.Toolbox ->
              ToolboxPanelContent(
                onInsertPart = { cls, shape -> viewModel.insertObject(cls, "SVC_Workspace", shape) },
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
