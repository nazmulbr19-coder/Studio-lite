package com.example.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CenterFocusWeak
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DockZone
import com.example.data.InstalledPlugin
import com.example.data.StudioPanelId
import androidx.compose.ui.text.style.TextOverflow
import com.example.engine.BrickColor
import com.example.engine.Color3
import com.example.engine.EditorTool
import com.example.engine.NormalId
import com.example.engine.PartType
import com.example.engine.PlaceTemplates
import com.example.engine.RobloxMaterial
import com.example.engine.StudioRibbonTab
import com.example.engine.SurfaceType
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBlueBright
import com.example.ui.theme.StudioBluePrimary
import com.example.ui.theme.StudioDivider
import com.example.ui.theme.StudioPanelBorder
import com.example.ui.theme.StudioPanelHeader
import com.example.ui.theme.StudioPlayGreen
import com.example.ui.theme.StudioStopRed
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.viewmodel.StudioUiState

@Composable
fun StudioRibbonBar(
  state: StudioUiState,
  onSelectRibbonTab: (StudioRibbonTab) -> Unit,
  onSelectTool: (EditorTool) -> Unit,
  onUndo: () -> Unit,
  onRedo: () -> Unit,
  onToggleFullscreen: () -> Unit,
  onOpenHomeStartPage: () -> Unit,
  onNewPlace: () -> Unit,
  onOpenFilePicker: () -> Unit,
  onOpenFromRoblox: () -> Unit,
  onSavePlace: () -> Unit,
  onExportPlace: () -> Unit,
  onPublishToRoblox: (Boolean) -> Unit,
  onOpenVersionHistory: () -> Unit,
  onExportSelection: () -> Unit,
  onImportModelToToolbox: () -> Unit,
  onOpenInstallPluginRoblox: () -> Unit,
  onInstallPluginFromFile: () -> Unit,
  onOpenPluginManager: () -> Unit,
  onReloadPlugins: () -> Unit,
  onRunPlugin: (InstalledPlugin) -> Unit,
  onOpenPluginsStore: () -> Unit = {},
  onClickPluginToolbarButton: (String, String) -> Unit = { _, _ -> },
  onOpenPlaytestAvatar: () -> Unit,
  onOpenGameSettings: () -> Unit,
  onOpenSettingsModal: () -> Unit,
  onOpenAccountModal: () -> Unit,
  onOpenAboutModal: () -> Unit,
  onInsertPart: (String, PartType?) -> Unit,
  onInsertObjectModal: () -> Unit,
  onCut: () -> Unit,
  onCopy: () -> Unit,
  onPaste: () -> Unit,
  onDuplicate: () -> Unit,
  onDelete: () -> Unit,
  onToggleRotateSnap: (Boolean) -> Unit,
  onUpdateRotateSnapDeg: (Float) -> Unit,
  onToggleMoveSnap: (Boolean) -> Unit,
  onUpdateMoveSnapStuds: (Float) -> Unit,
  onToggleCollisions: () -> Unit,
  onOpenColorPicker: () -> Unit,
  onOpenMaterialPicker: () -> Unit,
  onOpenSurfacePicker: () -> Unit,
  onCsgOperation: (String) -> Unit,
  onCreateConstraint: (String) -> Unit,
  onInsertAttachmentOrParticle: (String) -> Unit,
  onOpenRigBuilder: () -> Unit,
  onOpenAnimationEditor: () -> Unit,
  onOpenAccessoryFitting: () -> Unit,
  onTogglePanel: (StudioPanelId) -> Unit,
  onHideAllPanels: () -> Unit,
  onResetLayout: () -> Unit,
  onToggleShadows: () -> Unit,
  onResetCamera: () -> Unit,
  onOpenFlySpeedModal: () -> Unit,
  onClearOutput: () -> Unit,
  onFocusCommandBar: () -> Unit,
  onTogglePlaytest: (Boolean) -> Unit,
) {
  var showFileMenu by remember { mutableStateOf(false) }

  Column(
    modifier = Modifier.fillMaxWidth().background(StudioSurface).border(0.5.dp, StudioDivider)
  ) {
    // Top Tabs + Quick Controls
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        StudioRibbonTab.entries.forEach { tab ->
          val active = tab == state.activeRibbonTab && tab != StudioRibbonTab.File
          Box {
            Surface(
              onClick = {
                if (tab == StudioRibbonTab.File) showFileMenu = true
                else onSelectRibbonTab(tab)
              },
              color = if (active) StudioBluePrimary else Color.Transparent,
              shape = RoundedCornerShape(6.dp),
              modifier = Modifier.testTag("ribbon_tab_${tab.name.lowercase()}"),
            ) {
              Text(
                text = tab.title,
                style = MaterialTheme.typography.labelLarge,
                color = if (active) Color.White else StudioTextPrimary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              )
            }

            if (tab == StudioRibbonTab.File) {
              DropdownMenu(
                expanded = showFileMenu,
                onDismissRequest = { showFileMenu = false },
                modifier = Modifier.height(420.dp),
              ) {
                DropdownMenuItem(
                  text = { Text("Home (Start Page)") },
                  onClick = {
                    showFileMenu = false
                    onOpenHomeStartPage()
                  },
                )
                DropdownMenuItem(
                  text = { Text("New Place") },
                  onClick = {
                    showFileMenu = false
                    onNewPlace()
                  },
                )
                DropdownMenuItem(
                  text = { Text("Open File... (.rbxl / .rbxm)") },
                  onClick = {
                    showFileMenu = false
                    onOpenFilePicker()
                  },
                )
                DropdownMenuItem(
                  text = { Text("Open from Roblox (My Games)...") },
                  onClick = {
                    showFileMenu = false
                    onOpenFromRoblox()
                  },
                )
                HorizontalDivider()
                DropdownMenuItem(
                  text = { Text("Save / Save to Roblox") },
                  onClick = {
                    showFileMenu = false
                    onSavePlace()
                  },
                )
                DropdownMenuItem(
                  text = { Text("Save As... / Save a Copy to This Device...") },
                  onClick = {
                    showFileMenu = false
                    onExportPlace()
                  },
                )
                DropdownMenuItem(
                  text = { Text("Publish to Roblox...") },
                  onClick = {
                    showFileMenu = false
                    onPublishToRoblox(false)
                  },
                )
                DropdownMenuItem(
                  text = { Text("Publish to Roblox As...") },
                  onClick = {
                    showFileMenu = false
                    onPublishToRoblox(true)
                  },
                )
                DropdownMenuItem(
                  text = { Text("Download / Version History...") },
                  onClick = {
                    showFileMenu = false
                    onOpenVersionHistory()
                  },
                )
                HorizontalDivider()
                DropdownMenuItem(
                  text = { Text("Export Selection (.rbxm)...") },
                  onClick = {
                    showFileMenu = false
                    onExportSelection()
                  },
                )
                DropdownMenuItem(
                  text = { Text("Import Model into Toolbox...") },
                  onClick = {
                    showFileMenu = false
                    onImportModelToToolbox()
                  },
                )
                DropdownMenuItem(
                  text = { Text("Install Plugin from Roblox (ID or link)...") },
                  onClick = {
                    showFileMenu = false
                    onOpenInstallPluginRoblox()
                  },
                )
                DropdownMenuItem(
                  text = { Text("Install Plugin from File...") },
                  onClick = {
                    showFileMenu = false
                    onInstallPluginFromFile()
                  },
                )
                HorizontalDivider()
                DropdownMenuItem(
                  text = { Text("Playtest Avatar...") },
                  onClick = {
                    showFileMenu = false
                    onOpenPlaytestAvatar()
                  },
                )
                DropdownMenuItem(
                  text = { Text("Game Settings (Avatar: ${state.document.avatarType.displayName})...") },
                  onClick = {
                    showFileMenu = false
                    onOpenGameSettings()
                  },
                )
                DropdownMenuItem(
                  text = { Text("Studio Settings...") },
                  onClick = {
                    showFileMenu = false
                    onOpenSettingsModal()
                  },
                )
                DropdownMenuItem(
                  text = { Text("Roblox Account...") },
                  onClick = {
                    showFileMenu = false
                    onOpenAccountModal()
                  },
                )
                DropdownMenuItem(
                  text = { Text("About Mobile Studio (v2.5)") },
                  onClick = {
                    showFileMenu = false
                    onOpenAboutModal()
                  },
                )
              }
            }
          }
        }
      }

      IconButton(
        onClick = onUndo,
        enabled = state.canUndo && !state.isPlaytesting,
        modifier = Modifier.size(34.dp).testTag("ribbon_undo"),
      ) {
        Icon(
          Icons.AutoMirrored.Filled.Undo,
          contentDescription = "Undo",
          tint =
            if (state.canUndo && !state.isPlaytesting) StudioTextPrimary
            else StudioTextSecondary.copy(alpha = 0.35f),
          modifier = Modifier.size(18.dp),
        )
      }
      IconButton(
        onClick = onRedo,
        enabled = state.canRedo && !state.isPlaytesting,
        modifier = Modifier.size(34.dp).testTag("ribbon_redo"),
      ) {
        Icon(
          Icons.AutoMirrored.Filled.Redo,
          contentDescription = "Redo",
          tint =
            if (state.canRedo && !state.isPlaytesting) StudioTextPrimary
            else StudioTextSecondary.copy(alpha = 0.35f),
          modifier = Modifier.size(18.dp),
        )
      }
      IconButton(
        onClick = onToggleFullscreen,
        modifier = Modifier.size(34.dp).testTag("ribbon_fullscreen"),
      ) {
        Icon(
          if (state.isViewportFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
          contentDescription = "Toggle Fullscreen",
          tint = StudioTextPrimary,
          modifier = Modifier.size(19.dp),
        )
      }
      Spacer(modifier = Modifier.width(2.dp))
      Surface(
        onClick = { onTogglePlaytest(false) },
        color = if (state.isPlaytesting) StudioStopRed else StudioPlayGreen,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.testTag("ribbon_play"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            if (state.isPlaytesting) Icons.Default.Stop else Icons.Default.PlayArrow,
            contentDescription = if (state.isPlaytesting) "Stop" else "Play",
            tint = Color.White,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(2.dp))
          Text(
            if (state.isPlaytesting) "Stop" else "Play",
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
          )
        }
      }
    }

    // Active Ribbon Strip (hidden when viewport is fullscreen)
    if (!state.isViewportFullscreen) {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(StudioPanelHeader)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        when (state.activeRibbonTab) {
          StudioRibbonTab.Home, StudioRibbonTab.File -> {
            RibbonToolButton("Paste", Icons.Default.ContentPaste) { onPaste() }
            RibbonToolButton("Cut", Icons.Default.ContentCut) { onCut() }
            RibbonToolButton("Copy", Icons.Default.ContentCopy) { onCopy() }
            RibbonToolButton("Duplicate", Icons.Default.AddBox) { onDuplicate() }
            RibbonToolButton("Delete", Icons.Default.Delete) { onDelete() }
            RibbonToolButton("Select", Icons.Default.TouchApp, state.activeTool == EditorTool.Select) {
              onSelectTool(EditorTool.Select)
            }
            RibbonToolButton("Move", Icons.Default.OpenWith, state.activeTool == EditorTool.Move) {
              onSelectTool(EditorTool.Move)
            }
            RibbonToolButton("Scale", Icons.Default.ZoomOutMap, state.activeTool == EditorTool.Scale) {
              onSelectTool(EditorTool.Scale)
            }
            RibbonToolButton("Rotate", Icons.Default.RotateRight, state.activeTool == EditorTool.Rotate) {
              onSelectTool(EditorTool.Rotate)
            }
            RibbonSnapControl(
              label = "Rotate",
              unitSuffix = "°",
              checked = state.settings.gridSnapRotateEnabled,
              value = state.settings.gridSnapRotateDegrees,
              onToggle = onToggleRotateSnap,
              onCommitValue = onUpdateRotateSnapDeg,
            )
            RibbonSnapControl(
              label = "Move",
              unitSuffix = "s",
              checked = state.settings.gridSnapMoveEnabled,
              value = state.settings.gridSnapMoveStuds,
              onToggle = onToggleMoveSnap,
              onCommitValue = onUpdateMoveSnapStuds,
            )
            RibbonToolButton("Collisions", Icons.Default.GridOn, state.settings.collisionsEnabled) {
              onToggleCollisions()
            }
            RibbonToolButton("Part", Icons.Default.ViewInAr) { onInsertPart("Part", PartType.Block) }
            RibbonToolButton("Script", Icons.Default.Code) { onInsertPart("Script", null) }
            RibbonToolButton("UI", Icons.Default.Layers) { onInsertPart("ScreenGui", null) }
            RibbonToolButton("Objects", Icons.Default.Widgets) { onInsertObjectModal() }
          }

          StudioRibbonTab.Model -> {
            RibbonToolButton("Block", Icons.Default.ViewInAr) { onInsertPart("Part", PartType.Block) }
            RibbonToolButton("Sphere", Icons.Default.CenterFocusWeak) { onInsertPart("Part", PartType.Ball) }
            RibbonToolButton("Cylinder", Icons.Default.Widgets) { onInsertPart("Part", PartType.Cylinder) }
            RibbonToolButton("Wedge Parts", Icons.Default.AddBox) { onInsertPart("WedgePart", PartType.Wedge) }
            RibbonToolButton("Corner", Icons.Default.AddBox) { onInsertPart("CornerWedgePart", PartType.CornerWedge) }
            RibbonToolButton("Truss", Icons.Default.GridOn) { onInsertPart("TrussPart", null) }
            RibbonToolButton("Spawn", Icons.Default.Apps) { onInsertPart("SpawnLocation", null) }
            RibbonToolButton("Color", Icons.Default.Palette) { onOpenColorPicker() }
            RibbonToolButton("Material", Icons.Default.Tune) { onOpenMaterialPicker() }
            RibbonToolButton("Surface", Icons.Default.GridOn) { onOpenSurfacePicker() }
            RibbonToolButton("Union", Icons.Default.MergeType) { onCsgOperation("Union") }
            RibbonToolButton("Intersect", Icons.Default.Layers) { onCsgOperation("Intersect") }
            RibbonToolButton("Negate", Icons.Default.VisibilityOff) { onCsgOperation("Negate") }
            RibbonToolButton("Separate", Icons.Default.OpenWith) { onCsgOperation("Separate") }
            RibbonToolButton("Weld", Icons.Default.Link) { onCreateConstraint("WeldConstraint") }
            RibbonToolButton("No Collision", Icons.Default.LinkOff) { onCreateConstraint("NoCollisionConstraint") }
            RibbonToolButton("Attachment", Icons.Default.AddBox) { onInsertAttachmentOrParticle("Attachment") }
            RibbonToolButton("Particle", Icons.Default.AutoAwesome) { onInsertAttachmentOrParticle("ParticleEmitter") }
          }

          StudioRibbonTab.Avatar -> {
            RibbonToolButton("Rig Builder", Icons.Default.AccessibilityNew) { onOpenRigBuilder() }
            RibbonToolButton("R6 / R15 (${state.document.avatarType.displayName})", Icons.Default.Settings) {
              onOpenGameSettings()
            }
            RibbonToolButton("Animation Editor", Icons.Default.Animation) { onOpenAnimationEditor() }
            RibbonToolButton("Accessory Fitting", Icons.Default.Checkroom) { onOpenAccessoryFitting() }
            RibbonToolButton("Spawn", Icons.Default.Apps) { onInsertPart("SpawnLocation", null) }
            RibbonToolButton("Account", Icons.Default.Widgets) { onOpenAccountModal() }
          }

          StudioRibbonTab.UI -> {
            listOf(
              "ScreenGui",
              "Frame",
              "ScrollingFrame",
              "CanvasGroup",
              "TextLabel",
              "TextButton",
              "TextBox",
              "ImageLabel",
              "ImageButton",
              "UICorner",
              "UIStroke",
              "UIGradient",
              "UIPadding",
            ).forEach { uiCls ->
              RibbonToolButton(uiCls, Icons.Default.Layers) { onInsertPart(uiCls, null) }
            }
          }

          StudioRibbonTab.Test -> {
            RibbonToolButton(
              label = if (state.isPlaytesting) "Stop" else "Play",
              icon = if (state.isPlaytesting) Icons.Default.Stop else Icons.Default.PlayArrow,
              active = state.isPlaytesting,
            ) { onTogglePlaytest(false) }
            RibbonToolButton("Play Here", Icons.Default.CenterFocusWeak, state.isPlaytesting) {
              if (!state.isPlaytesting) onTogglePlaytest(true) else onTogglePlaytest(false)
            }
            RibbonToolButton("Avatar", Icons.Default.AccessibilityNew) { onOpenPlaytestAvatar() }
            RibbonToolButton("Clear Output", Icons.Default.Delete) { onClearOutput() }
            RibbonToolButton("Command", Icons.Default.Terminal) { onFocusCommandBar() }
          }

          StudioRibbonTab.View -> {
            RibbonToolButton(
              "Explorer",
              Icons.Default.AccountTree,
              state.panelStates[StudioPanelId.Explorer]?.zone != DockZone.Hidden,
            ) {
              onTogglePanel(StudioPanelId.Explorer)
            }
            RibbonToolButton(
              "Properties",
              Icons.Default.Tune,
              state.panelStates[StudioPanelId.Properties]?.zone != DockZone.Hidden,
            ) {
              onTogglePanel(StudioPanelId.Properties)
            }
            RibbonToolButton(
              "Toolbox",
              Icons.Default.Widgets,
              state.panelStates[StudioPanelId.Toolbox]?.zone != DockZone.Hidden,
            ) {
              onTogglePanel(StudioPanelId.Toolbox)
            }
            RibbonToolButton(
              "Output",
              Icons.Default.Terminal,
              state.panelStates[StudioPanelId.Output]?.zone != DockZone.Hidden,
            ) {
              onTogglePanel(StudioPanelId.Output)
            }
            RibbonToolButton("Hide All", Icons.Default.VisibilityOff) { onHideAllPanels() }
            RibbonToolButton("Reset Layout", Icons.Default.Refresh) { onResetLayout() }
            RibbonToolButton("Shadows", Icons.Default.WbSunny, state.settings.showShadows) { onToggleShadows() }
            RibbonToolButton("Reset Cam", Icons.Default.CenterFocusWeak) { onResetCamera() }
            val speedLabel =
              if (state.settings.flySpeedMultiplier >= 1f)
                "Fly x${state.settings.flySpeedMultiplier.toInt()}"
              else "Fly x${state.settings.flySpeedMultiplier}"
            RibbonToolButton(speedLabel, Icons.Default.Speed) { onOpenFlySpeedModal() }
            RibbonToolButton("Settings", Icons.Default.Settings) { onOpenSettingsModal() }
          }

          StudioRibbonTab.Plugins -> {
            RibbonToolButton("Manage", Icons.Default.Settings) { onOpenPluginManager() }
            RibbonToolButton("From Roblox", Icons.Default.Extension) { onOpenInstallPluginRoblox() }
            RibbonToolButton("From File", Icons.Default.AddBox) { onInstallPluginFromFile() }
            RibbonToolButton(
              "Store",
              Icons.Default.Widgets,
              state.panelStates[StudioPanelId.Toolbox]?.zone != DockZone.Hidden,
            ) { onOpenPluginsStore() }
            RibbonToolButton("Reload", Icons.Default.Refresh) { onReloadPlugins() }
            val activeIds = state.installedPlugins.filter { it.enabled }.map { it.id }.toSet()
            val toolbarBtns = state.pluginToolbarButtons.filter { it.pluginId in activeIds }
            val pluginsWithBtns = toolbarBtns.map { it.pluginId }.toSet()
            toolbarBtns.forEach { btn ->
              RibbonToolButton(btn.text, Icons.Default.Extension, btn.active) {
                onClickPluginToolbarButton(btn.pluginId, btn.buttonId)
              }
            }
            state.installedPlugins.filter { it.enabled && it.id !in pluginsWithBtns }.forEach { plugin ->
              RibbonToolButton(plugin.ribbonLabel, Icons.Default.Extension, plugin.actionCount > 0) {
                onRunPlugin(plugin)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun RibbonSnapControl(
  label: String,
  unitSuffix: String,
  checked: Boolean,
  value: Float,
  onToggle: (Boolean) -> Unit,
  onCommitValue: (Float) -> Unit,
) {
  val formatted =
    if (value % 1f == 0f) value.toInt().toString() else value.toString()
  var text by remember(formatted) { mutableStateOf(formatted) }

  Surface(
    color = StudioSurfaceVariant,
    shape = RoundedCornerShape(7.dp),
    modifier = Modifier.border(1.dp, StudioPanelBorder, RoundedCornerShape(7.dp)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Checkbox(
        checked = checked,
        onCheckedChange = onToggle,
        colors = CheckboxDefaults.colors(checkedColor = StudioBluePrimary),
        modifier = Modifier.size(20.dp).testTag("snap_check_${label.lowercase()}"),
      )
      Spacer(modifier = Modifier.width(3.dp))
      Text(label, style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
      Spacer(modifier = Modifier.width(4.dp))
      BasicTextField(
        value = text,
        onValueChange = { raw ->
          text = raw
          raw.toFloatOrNull()?.takeIf { it > 0f }?.let(onCommitValue)
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        textStyle = TextStyle(
          color = StudioTextPrimary,
          fontSize = 11.sp,
          fontFamily = JetBrainsMono,
          textAlign = TextAlign.Center,
        ),
        cursorBrush = SolidColor(StudioBluePrimary),
        modifier =
          Modifier
            .width(34.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(StudioBackground)
            .padding(horizontal = 3.dp, vertical = 2.dp)
            .testTag("snap_input_${label.lowercase()}"),
      )
      Text(unitSuffix, style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
    }
  }
}

@Composable
private fun RibbonToolButton(
  label: String,
  icon: ImageVector,
  active: Boolean = false,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    color = if (active) StudioBluePrimary.copy(alpha = 0.25f) else StudioSurfaceVariant,
    shape = RoundedCornerShape(7.dp),
    modifier =
      Modifier
        .border(
          1.dp,
          if (active) StudioBluePrimary else StudioPanelBorder,
          RoundedCornerShape(7.dp),
        )
        .testTag("ribbon_btn_${label.lowercase().replace(" ", "_")}"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = if (active) StudioBlueBright else StudioTextPrimary,
        modifier = Modifier.size(15.dp),
      )
      Spacer(modifier = Modifier.width(5.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (active) Color.White else StudioTextPrimary,
      )
    }
  }
}

private fun parseHexOrRgbColor(raw: String): Color3? {
  Color3.fromHex(raw)?.let { return it }
  val nums =
    raw
      .trim()
      .removePrefix("[")
      .removeSuffix("]")
      .split(",", " ")
      .mapNotNull { it.trim().toIntOrNull() }
  if (nums.size == 3 && nums.all { it in 0..255 }) {
    return Color3.fromRgb(nums[0], nums[1], nums[2])
  }
  return null
}

@Composable
fun ColorPickerDialog(
  initialColor: Color3,
  onConfirm: (Color3, String) -> Unit,
  onDismiss: () -> Unit,
) {
  var r by remember(initialColor) { mutableFloatStateOf(initialColor.r) }
  var g by remember(initialColor) { mutableFloatStateOf(initialColor.g) }
  var b by remember(initialColor) { mutableFloatStateOf(initialColor.b) }
  var codeText by remember(initialColor) { mutableStateOf(initialColor.toHex()) }
  val current = Color3(r, g, b)
  val nearest = BrickColor.nearest(current)
  val rgb = current.toRgbTriple()

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    title = { Text("Color & BrickColor Picker", color = StudioTextPrimary) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Box(
            modifier =
              Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(current.toComposeColor())
                .border(1.5.dp, StudioPanelBorder, RoundedCornerShape(8.dp))
          )
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = "BrickColor #${nearest.id} • ${nearest.name}",
              style = MaterialTheme.typography.labelMedium,
              color = StudioBlueBright,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            OutlinedTextField(
              value = codeText,
              onValueChange = { txt ->
                codeText = txt
                parseHexOrRgbColor(txt)?.let {
                  r = it.r
                  g = it.g
                  b = it.b
                }
              },
              singleLine = true,
              label = { Text("Hex or R, G, B") },
              placeholder = { Text("#489748 or 91, 93, 105") },
              modifier = Modifier.fillMaxWidth().testTag("color_picker_input"),
            )
          }
        }

        Text(
          text = "R: ${rgb.first}   G: ${rgb.second}   B: ${rgb.third}   (${current.toHex()})",
          style = MaterialTheme.typography.bodySmall,
          color = StudioTextSecondary,
        )
        Slider(
          value = r,
          onValueChange = {
            r = it
            codeText = Color3(r, g, b).toHex()
          },
        )
        Slider(
          value = g,
          onValueChange = {
            g = it
            codeText = Color3(r, g, b).toHex()
          },
        )
        Slider(
          value = b,
          onValueChange = {
            b = it
            codeText = Color3(r, g, b).toHex()
          },
        )

        Text("BrickColor palette (64)", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
        LazyVerticalGrid(
          columns = GridCells.Fixed(8),
          modifier = Modifier.height(168.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          items(BrickColor.palette64, key = { it.id }) { bc ->
            val selectedSwatch = nearest.id == bc.id
            Box(
              modifier =
                Modifier
                  .size(26.dp)
                  .clip(RoundedCornerShape(4.dp))
                  .background(bc.color3.toComposeColor())
                  .border(
                    width = if (selectedSwatch) 2.dp else 1.dp,
                    color = if (selectedSwatch) Color.White else Color(0x50FFFFFF),
                    shape = RoundedCornerShape(4.dp),
                  )
                  .clickable {
                    r = bc.color3.r
                    g = bc.color3.g
                    b = bc.color3.b
                    codeText = bc.color3.toHex()
                  }
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(current, nearest.name) },
        colors = ButtonDefaults.buttonColors(containerColor = StudioBluePrimary),
        modifier = Modifier.testTag("color_picker_set"),
      ) {
        Text("SET")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("CANCEL") }
    },
  )
}

@Composable
fun InsertObjectDialog(
  onSelectClass: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var query by remember { mutableStateOf("") }
  var selectedCategory by remember { mutableStateOf("All") }
  val categories =
    remember {
      listOf("All") + PlaceTemplates.insertableClassCatalog.map { it.category }.distinct()
    }
  val filtered =
    remember(query, selectedCategory) {
      PlaceTemplates.insertableClassCatalog.filter { meta ->
        val catOk = selectedCategory == "All" || meta.category == selectedCategory
        val queryOk =
          query.isBlank() ||
            meta.className.contains(query, true) ||
            meta.category.contains(query, true) ||
            meta.summary.contains(query, true)
        catOk && queryOk
      }
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    title = { Text("Insert Object", color = StudioTextPrimary) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          placeholder = { Text("Search Roblox class...") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("insert_object_search"),
        )
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          categories.forEach { cat ->
            val active = cat == selectedCategory
            Surface(
              onClick = { selectedCategory = cat },
              color = if (active) StudioBluePrimary else StudioSurfaceVariant,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.border(0.5.dp, if (active) StudioBlueBright else StudioPanelBorder, RoundedCornerShape(14.dp)),
            ) {
              Text(
                text = cat,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) Color.White else StudioTextSecondary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              )
            }
          }
        }
        LazyColumn(modifier = Modifier.height(270.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
          items(filtered, key = { it.className }) { meta ->
            val (icon, tint) = classIconAndTint(meta.className)
            Surface(
              onClick = { onSelectClass(meta.className) },
              color = StudioSurfaceVariant,
              shape = RoundedCornerShape(7.dp),
              modifier = Modifier.fillMaxWidth().border(0.5.dp, StudioDivider, RoundedCornerShape(7.dp)),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(icon, contentDescription = meta.className, tint = tint, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(meta.className, style = MaterialTheme.typography.bodyMedium, color = StudioTextPrimary)
                    Surface(
                      color = StudioBackground,
                      shape = RoundedCornerShape(4.dp),
                    ) {
                      Text(
                        text = meta.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioBlueBright,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                      )
                    }
                  }
                  Text(
                    text = meta.summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL") } },
  )
}

@Composable
fun RenameObjectDialog(
  currentName: String,
  onConfirm: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var name by remember(currentName) { mutableStateOf(currentName) }
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    title = { Text("Rename Object", color = StudioTextPrimary) },
    text = {
      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text("Name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("rename_object_input"),
      )
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(name) },
        enabled = name.trim().isNotEmpty(),
        colors = ButtonDefaults.buttonColors(containerColor = StudioBluePrimary),
      ) {
        Text("Rename")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@Composable
fun MaterialPickerDialog(
  initialMaterial: RobloxMaterial,
  onSelect: (RobloxMaterial) -> Unit,
  onDismiss: () -> Unit,
) {
  var query by remember { mutableStateOf("") }
  val filtered =
    remember(query) {
      val q = query.trim()
      if (q.isEmpty()) RobloxMaterial.partMaterials
      else RobloxMaterial.partMaterials.filter { it.displayName.contains(q, ignoreCase = true) }
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    title = { Text("Select Material", color = StudioTextPrimary) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          placeholder = { Text("Search Enum.Material...") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("material_picker_search"),
        )
        LazyColumn(modifier = Modifier.height(290.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
          items(filtered, key = { it.value }) { mat ->
            val selected = mat == initialMaterial
            Surface(
              onClick = {
                onSelect(mat)
                onDismiss()
              },
              color = if (selected) StudioBluePrimary.copy(alpha = 0.25f) else StudioSurfaceVariant,
              shape = RoundedCornerShape(7.dp),
              modifier =
                Modifier
                  .fillMaxWidth()
                  .border(
                    1.dp,
                    if (selected) StudioBlueBright else StudioDivider,
                    RoundedCornerShape(7.dp),
                  )
                  .testTag("material_option_${mat.name.lowercase()}"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = mat.displayName,
                  style = MaterialTheme.typography.bodyMedium,
                  color = if (selected) Color.White else StudioTextPrimary,
                )
                Text(
                  text = "Roughness ${mat.roughness}",
                  style = MaterialTheme.typography.labelSmall,
                  color = StudioTextMuted,
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL") } },
  )
}

@Composable
fun SurfacePickerDialog(
  onApply: (NormalId?, SurfaceType) -> Unit,
  onDismiss: () -> Unit,
) {
  var isStepTwo by remember { mutableStateOf(false) }
  var selectedFace by remember { mutableStateOf<NormalId?>(null) }

  val faceChoices: List<Pair<String, NormalId?>> =
    listOf(
      "All faces" to null,
      "Top" to NormalId.Top,
      "Bottom" to NormalId.Bottom,
      "Front" to NormalId.Front,
      "Back" to NormalId.Back,
      "Left" to NormalId.Left,
      "Right" to NormalId.Right,
    )
  val orderedSurfaceTypes =
    listOf(
      SurfaceType.Smooth,
      SurfaceType.Glue,
      SurfaceType.Weld,
      SurfaceType.Studs,
      SurfaceType.Inlet,
      SurfaceType.Universal,
      SurfaceType.Hinge,
      SurfaceType.Motor,
    )
  val faceLabel = selectedFace?.displayName ?: "All faces"

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    title = {
      Text(
        text = if (!isStepTwo) "Surface - which face?" else "$faceLabel surface type",
        color = StudioTextPrimary,
      )
    },
    text = {
      if (!isStepTwo) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
          faceChoices.forEach { (label, face) ->
            Surface(
              onClick = {
                selectedFace = face
                isStepTwo = true
              },
              color = StudioSurfaceVariant,
              shape = RoundedCornerShape(8.dp),
              modifier =
                Modifier
                  .fillMaxWidth()
                  .border(0.5.dp, StudioDivider, RoundedCornerShape(8.dp))
                  .testTag("surface_face_${label.lowercase().replace(" ", "_")}"),
            ) {
              Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = StudioTextPrimary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              )
            }
          }
        }
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          orderedSurfaceTypes.forEach { st ->
            Surface(
              onClick = {
                onApply(selectedFace, st)
                onDismiss()
              },
              color = StudioSurfaceVariant,
              shape = RoundedCornerShape(8.dp),
              modifier =
                Modifier
                  .fillMaxWidth()
                  .border(0.5.dp, StudioDivider, RoundedCornerShape(8.dp))
                  .testTag("surface_type_${st.name.lowercase()}"),
            ) {
              Text(
                text = st.displayName,
                style = MaterialTheme.typography.bodyMedium,
                color = StudioTextPrimary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
              )
            }
          }
        }
      }
    },
    confirmButton = {
      if (isStepTwo) {
        TextButton(onClick = { isStepTwo = false }) { Text("Back") }
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL") } },
  )
}
