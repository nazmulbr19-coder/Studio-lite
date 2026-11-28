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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CenterFocusWeak
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.DockZone
import com.example.data.StudioPanelId
import com.example.engine.BrickColor
import com.example.engine.Color3
import com.example.engine.EditorTool
import com.example.engine.GameAvatarType
import com.example.engine.NormalId
import com.example.engine.PartType
import com.example.engine.RobloxMaterial
import com.example.engine.StudioRibbonTab
import com.example.engine.SurfaceType
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBlueBright
import com.example.ui.theme.StudioBluePrimary
import com.example.ui.theme.StudioDivider
import com.example.ui.theme.StudioPanelBorder
import com.example.ui.theme.StudioPanelHeader
import com.example.ui.theme.StudioPlayGreen
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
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
  onSavePlace: () -> Unit,
  onExportPlace: () -> Unit,
  onOpenGameSettings: () -> Unit,
  onOpenSettingsModal: () -> Unit,
  onOpenAccountModal: () -> Unit,
  onOpenAboutModal: () -> Unit,
  onInsertPart: (String, PartType?) -> Unit,
  onInsertObjectModal: () -> Unit,
  onCopy: () -> Unit,
  onPaste: () -> Unit,
  onDuplicate: () -> Unit,
  onDelete: () -> Unit,
  onToggleCollisions: () -> Unit,
  onOpenColorPicker: () -> Unit,
  onApplyMaterial: (RobloxMaterial) -> Unit,
  onOpenSurfacePicker: () -> Unit,
  onTogglePanel: (StudioPanelId) -> Unit,
  onHideAllPanels: () -> Unit,
  onResetLayout: () -> Unit,
  onToggleShadows: () -> Unit,
  onResetCamera: () -> Unit,
  onOpenFlySpeedModal: () -> Unit,
  onClearOutput: () -> Unit,
  onLogPlaytestNotice: () -> Unit,
) {
  var showFileMenu by remember { mutableStateOf(false) }
  var showMaterialMenu by remember { mutableStateOf(false) }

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
              DropdownMenu(expanded = showFileMenu, onDismissRequest = { showFileMenu = false }) {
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
                  text = { Text("Open File... (.rbxl / .rbxlx)") },
                  onClick = {
                    showFileMenu = false
                    onOpenFilePicker()
                  },
                )
                DropdownMenuItem(
                  text = { Text("Save to This Device (.rbxlx)") },
                  onClick = {
                    showFileMenu = false
                    onSavePlace()
                  },
                )
                DropdownMenuItem(
                  text = { Text("Save a Copy / Export (.rbxlx)...") },
                  onClick = {
                    showFileMenu = false
                    onExportPlace()
                  },
                )
                HorizontalDivider()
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

      IconButton(onClick = onUndo, enabled = state.canUndo, modifier = Modifier.size(34.dp).testTag("ribbon_undo")) {
        Icon(
          Icons.AutoMirrored.Filled.Undo,
          contentDescription = "Undo",
          tint = if (state.canUndo) StudioTextPrimary else StudioTextSecondary.copy(alpha = 0.35f),
          modifier = Modifier.size(18.dp),
        )
      }
      IconButton(onClick = onRedo, enabled = state.canRedo, modifier = Modifier.size(34.dp).testTag("ribbon_redo")) {
        Icon(
          Icons.AutoMirrored.Filled.Redo,
          contentDescription = "Redo",
          tint = if (state.canRedo) StudioTextPrimary else StudioTextSecondary.copy(alpha = 0.35f),
          modifier = Modifier.size(18.dp),
        )
      }
      IconButton(onClick = onToggleFullscreen, modifier = Modifier.size(34.dp).testTag("ribbon_fullscreen")) {
        Icon(
          if (state.isViewportFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
          contentDescription = "Toggle Fullscreen",
          tint = StudioTextPrimary,
          modifier = Modifier.size(19.dp),
        )
      }
      Spacer(modifier = Modifier.width(2.dp))
      Surface(
        onClick = onLogPlaytestNotice,
        color = StudioPlayGreen,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.testTag("ribbon_play"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = Color.White, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(2.dp))
          Text("Play", style = MaterialTheme.typography.labelLarge, color = Color.White)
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
            RibbonToolButton("Copy", Icons.Default.ContentCopy) { onCopy() }
            RibbonToolButton("Paste", Icons.Default.ContentPaste) { onPaste() }
            RibbonToolButton("Duplicate", Icons.Default.AddBox) { onDuplicate() }
            RibbonToolButton("Delete", Icons.Default.Delete) { onDelete() }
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
            RibbonToolButton("Wedge", Icons.Default.AddBox) { onInsertPart("WedgePart", PartType.Wedge) }
            RibbonToolButton("Corner", Icons.Default.AddBox) { onInsertPart("CornerWedgePart", PartType.CornerWedge) }
            RibbonToolButton("Truss", Icons.Default.GridOn) { onInsertPart("TrussPart", null) }
            RibbonToolButton("Spawn", Icons.Default.Apps) { onInsertPart("SpawnLocation", null) }
            RibbonToolButton("Color", Icons.Default.Palette) { onOpenColorPicker() }
            Box {
              RibbonToolButton("Material", Icons.Default.Tune) { showMaterialMenu = true }
              DropdownMenu(expanded = showMaterialMenu, onDismissRequest = { showMaterialMenu = false }) {
                RobloxMaterial.partMaterials.take(20).forEach { mat ->
                  DropdownMenuItem(
                    text = { Text(mat.displayName) },
                    onClick = {
                      showMaterialMenu = false
                      onApplyMaterial(mat)
                    },
                  )
                }
              }
            }
            RibbonToolButton("Surface", Icons.Default.GridOn) { onOpenSurfacePicker() }
          }

          StudioRibbonTab.Avatar -> {
            RibbonToolButton("R6 / R15 (${state.document.avatarType.displayName})", Icons.Default.Settings) {
              onOpenGameSettings()
            }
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
            RibbonToolButton("Play", Icons.Default.PlayArrow, true) { onLogPlaytestNotice() }
            RibbonToolButton("Avatar", Icons.Default.Settings) { onOpenGameSettings() }
            RibbonToolButton("Clear Output", Icons.Default.Delete) { onClearOutput() }
            RibbonToolButton("Output", Icons.Default.Terminal) { onTogglePanel(StudioPanelId.Output) }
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
            RibbonToolButton("Objects", Icons.Default.Widgets) { onInsertObjectModal() }
            RibbonToolButton("Toolbox", Icons.Default.Apps) { onTogglePanel(StudioPanelId.Toolbox) }
          }
        }
      }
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

@Composable
fun ColorPickerDialog(
  initialColor: Color3,
  onConfirm: (Color3, String) -> Unit,
  onDismiss: () -> Unit,
) {
  var r by remember(initialColor) { mutableFloatStateOf(initialColor.r) }
  var g by remember(initialColor) { mutableFloatStateOf(initialColor.g) }
  var b by remember(initialColor) { mutableFloatStateOf(initialColor.b) }
  var hexText by remember(initialColor) { mutableStateOf(initialColor.toHex()) }
  val current = Color3(r, g, b)
  val nearest = BrickColor.nearest(current)

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    title = { Text("Color & BrickColor Palette", color = StudioTextPrimary) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Box(
            modifier =
              Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(current.toComposeColor())
                .border(1.dp, StudioPanelBorder, RoundedCornerShape(8.dp))
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(nearest.name, style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
            OutlinedTextField(
              value = hexText,
              onValueChange = { txt ->
                hexText = txt
                Color3.fromHex(txt)?.let {
                  r = it.r
                  g = it.g
                  b = it.b
                }
              },
              singleLine = true,
              label = { Text("Hex") },
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
        Text("R: ${(r * 255).toInt()}  G: ${(g * 255).toInt()}  B: ${(b * 255).toInt()}", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
        Slider(value = r, onValueChange = { r = it; hexText = Color3(r, g, b).toHex() })
        Slider(value = g, onValueChange = { g = it; hexText = Color3(r, g, b).toHex() })
        Slider(value = b, onValueChange = { b = it; hexText = Color3(r, g, b).toHex() })

        Text("BrickColor palette", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
        LazyVerticalGrid(
          columns = GridCells.Fixed(8),
          modifier = Modifier.height(160.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          items(BrickColor.palette64, key = { it.id }) { bc ->
            Box(
              modifier =
                Modifier
                  .size(26.dp)
                  .clip(RoundedCornerShape(4.dp))
                  .background(bc.color3.toComposeColor())
                  .border(1.dp, Color(0x50FFFFFF), RoundedCornerShape(4.dp))
                  .clickable {
                    r = bc.color3.r
                    g = bc.color3.g
                    b = bc.color3.b
                    hexText = bc.color3.toHex()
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
  val classes =
    remember {
      listOf(
        "Part",
        "WedgePart",
        "CornerWedgePart",
        "TrussPart",
        "SpawnLocation",
        "Model",
        "Folder",
        "Script",
        "LocalScript",
        "ModuleScript",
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
        "Texture",
        "Decal",
        "Attachment",
        "ParticleEmitter",
        "WeldConstraint",
        "NoCollisionConstraint",
        "Team",
      )
    }
  val filtered = remember(query) { if (query.isBlank()) classes else classes.filter { it.contains(query, true) } }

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
        LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          items(filtered) { cls ->
            Surface(
              onClick = { onSelectClass(cls) },
              color = StudioSurfaceVariant,
              shape = RoundedCornerShape(6.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = cls,
                style = MaterialTheme.typography.bodyMedium,
                color = StudioTextPrimary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
              )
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
  var selectedFace by remember { mutableStateOf<NormalId?>(null) }
  val faces: List<Pair<String, NormalId?>> =
    listOf("All faces" to null) + NormalId.entries.map { it.displayName to it }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    title = { Text("Surface - which face?", color = StudioTextPrimary) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          faces.forEach { (label, face) ->
            val selected = selectedFace == face
            Surface(
              onClick = { selectedFace = face },
              color = if (selected) StudioBluePrimary else StudioSurfaceVariant,
              shape = RoundedCornerShape(8.dp),
            ) {
              Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) Color.White else StudioTextPrimary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              )
            }
          }
        }
        HorizontalDivider(color = StudioDivider)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          SurfaceType.selectableTypes.forEach { st ->
            Surface(
              onClick = {
                onApply(selectedFace, st)
                onDismiss()
              },
              color = StudioSurfaceVariant,
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.fillMaxWidth(),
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
    confirmButton = {},
    dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL") } },
  )
}
