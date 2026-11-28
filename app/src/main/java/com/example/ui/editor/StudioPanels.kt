package com.example.ui.editor

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.InstalledPlugin
import com.example.data.OutputLogEntry
import com.example.data.OutputLogFilter
import com.example.data.ToolboxCatalogItem
import com.example.data.ToolboxCategory
import com.example.data.ToolboxPriceFilter
import com.example.data.ToolboxTab
import com.example.engine.OutputLogLevel
import com.example.engine.PartType
import com.example.engine.RobloxInstance
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBlueBright
import com.example.ui.theme.StudioBluePrimary
import com.example.ui.theme.StudioDivider
import com.example.ui.theme.StudioPanelBorder
import com.example.ui.theme.StudioPlayGreen
import com.example.ui.theme.StudioStopRed
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.ui.theme.StudioWarnAmber

@Composable
fun ExplorerPanelContent(
  services: List<RobloxInstance>,
  selectedIds: Set<String>,
  isMultiSelectMode: Boolean,
  hasClipboard: Boolean,
  expandedIds: Set<String>,
  searchQuery: String,
  onSearchChange: (String) -> Unit,
  onToggleMultiSelectMode: () -> Unit,
  onSelect: (String) -> Unit,
  onToggleExpand: (String) -> Unit,
  onInsertInto: (String) -> Unit,
  onSelectChildren: (String) -> Unit,
  onExpandSubtree: (String) -> Unit,
  onCollapseAll: () -> Unit,
  onCut: (String) -> Unit,
  onCopy: (String) -> Unit,
  onPasteInto: (String) -> Unit,
  onDuplicate: (String) -> Unit,
  onDelete: (String) -> Unit,
  onRename: (String) -> Unit,
  onGroupModel: (String) -> Unit,
  onUngroup: (String) -> Unit,
  onZoomTo: (String) -> Unit,
  onExportSelection: (String) -> Unit,
  onEditScript: (String) -> Unit = {},
) {
  val flatRows =
    remember(services, expandedIds, searchQuery) {
      val out = mutableListOf<Pair<RobloxInstance, Int>>()
      fun walk(list: List<RobloxInstance>, depth: Int) {
        for (node in list) {
          val matches =
            searchQuery.isBlank() ||
              node.name.contains(searchQuery, true) ||
              node.className.contains(searchQuery, true)
          if (matches) out.add(node to depth)
          if ((node.id in expandedIds || searchQuery.isNotBlank()) && node.children.isNotEmpty()) {
            walk(node.children, depth + 1)
          }
        }
      }
      walk(services, 0)
      out
    }

  Column(modifier = Modifier.fillMaxSize().background(StudioSurface)) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(modifier = Modifier.weight(1f)) {
        PanelSearchInput(
          value = searchQuery,
          onValueChange = onSearchChange,
          placeholder = "Filter workspace...",
          testTag = "explorer_search",
        )
      }
      IconButton(
        onClick = onToggleMultiSelectMode,
        modifier =
          Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (isMultiSelectMode) StudioBluePrimary.copy(alpha = 0.25f) else Color.Transparent)
            .testTag("explorer_multiselect_toggle"),
      ) {
        Icon(
          imageVector = Icons.Default.Checklist,
          contentDescription = if (isMultiSelectMode) "Disable Multi-Select" else "Enable Multi-Select",
          tint = if (isMultiSelectMode) StudioBlueBright else StudioTextSecondary,
          modifier = Modifier.size(16.dp),
        )
      }
      IconButton(
        onClick = { onExpandSubtree("ALL") },
        modifier = Modifier.size(26.dp),
      ) {
        Icon(
          imageVector = Icons.Default.UnfoldMore,
          contentDescription = "Expand All",
          tint = StudioTextSecondary,
          modifier = Modifier.size(15.dp),
        )
      }
      IconButton(
        onClick = onCollapseAll,
        modifier = Modifier.size(26.dp),
      ) {
        Icon(
          imageVector = Icons.Default.UnfoldLess,
          contentDescription = "Collapse All",
          tint = StudioTextSecondary,
          modifier = Modifier.size(15.dp),
        )
      }
    }

    if (selectedIds.size > 1 || isMultiSelectMode) {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(StudioBluePrimary.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text =
            if (isMultiSelectMode) "Multi-Select Active (${selectedIds.size})"
            else "${selectedIds.size} selected",
          style = MaterialTheme.typography.labelSmall,
          color = StudioBlueBright,
        )
        Text(
          text = if (isMultiSelectMode) "Tap to toggle" else "",
          style = MaterialTheme.typography.labelSmall,
          color = StudioTextMuted,
        )
      }
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
      items(flatRows, key = { it.first.id }) { (node, depth) ->
        ExplorerRow(
          node = node,
          depth = depth,
          isSelected = node.id in selectedIds,
          hasClipboard = hasClipboard,
          isExpanded = node.id in expandedIds,
          onClick = { onSelect(node.id) },
          onToggleExpand = { onToggleExpand(node.id) },
          onInsertInto = { onInsertInto(node.id) },
          onSelectChildren = { onSelectChildren(node.id) },
          onExpandSubtree = { onExpandSubtree(node.id) },
          onCollapseAll = onCollapseAll,
          onCut = { onCut(node.id) },
          onCopy = { onCopy(node.id) },
          onPasteInto = { onPasteInto(node.id) },
          onDuplicate = { onDuplicate(node.id) },
          onDelete = { onDelete(node.id) },
          onRename = { onRename(node.id) },
          onGroupModel = { onGroupModel(node.id) },
          onUngroup = { onUngroup(node.id) },
          onZoomTo = { onZoomTo(node.id) },
          onExportSelection = { onExportSelection(node.id) },
          onEditScript = { onEditScript(node.id) },
        )
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExplorerRow(
  node: RobloxInstance,
  depth: Int,
  isSelected: Boolean,
  hasClipboard: Boolean,
  isExpanded: Boolean,
  onClick: () -> Unit,
  onToggleExpand: () -> Unit,
  onInsertInto: () -> Unit,
  onSelectChildren: () -> Unit,
  onExpandSubtree: () -> Unit,
  onCollapseAll: () -> Unit,
  onCut: () -> Unit,
  onCopy: () -> Unit,
  onPasteInto: () -> Unit,
  onDuplicate: () -> Unit,
  onDelete: () -> Unit,
  onRename: () -> Unit,
  onGroupModel: () -> Unit,
  onUngroup: () -> Unit,
  onZoomTo: () -> Unit,
  onExportSelection: () -> Unit,
  onEditScript: () -> Unit,
) {
  var showMenu by remember { mutableStateOf(false) }
  val (icon, iconTint) = classIconAndTint(node.className)

  Box {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .background(if (isSelected) StudioBluePrimary.copy(alpha = 0.28f) else Color.Transparent)
          .combinedClickable(
            onClick = onClick,
            onLongClick = {
              if (!isSelected) onClick()
              showMenu = true
            },
          )
          .padding(start = (6 + depth * 14).dp, end = 6.dp, top = 5.dp, bottom = 5.dp)
          .testTag("explorer_node_${node.name}"),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (node.children.isNotEmpty()) {
        Icon(
          imageVector =
            if (isExpanded) Icons.Default.ExpandMore
            else Icons.AutoMirrored.Filled.KeyboardArrowRight,
          contentDescription = "Expand",
          tint = StudioTextSecondary,
          modifier = Modifier.size(16.dp).clickable { onToggleExpand() },
        )
      } else {
        Spacer(modifier = Modifier.width(16.dp))
      }
      Spacer(modifier = Modifier.width(4.dp))
      Icon(
        imageVector = icon,
        contentDescription = node.className,
        tint = iconTint,
        modifier = Modifier.size(15.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = node.name,
        style = MaterialTheme.typography.bodySmall,
        color = if (isSelected) Color.White else StudioTextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      if (node.className == "Script" || node.className == "LocalScript" || node.className == "ModuleScript") {
        IconButton(onClick = onEditScript, modifier = Modifier.size(22.dp)) {
          Icon(
            imageVector = Icons.Default.Edit,
            contentDescription = "Edit Script",
            tint = Color(0xFF4ADE80),
            modifier = Modifier.size(13.dp),
          )
        }
      }
      IconButton(onClick = onInsertInto, modifier = Modifier.size(22.dp)) {
        Icon(
          imageVector = Icons.Default.Add,
          contentDescription = "Insert Object",
          tint = StudioTextMuted,
          modifier = Modifier.size(14.dp),
        )
      }
    }

    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
      if (node.className == "Script" || node.className == "LocalScript" || node.className == "ModuleScript") {
        DropdownMenuItem(
          text = { Text("Edit Script...", color = Color(0xFF4ADE80)) },
          onClick = {
            showMenu = false
            onEditScript()
          },
        )
      }
      DropdownMenuItem(
        text = { Text("Insert Object...") },
        onClick = {
          showMenu = false
          onInsertInto()
        },
      )
      if (!node.isService) {
        DropdownMenuItem(
          text = { Text("Cut") },
          onClick = {
            showMenu = false
            onCut()
          },
        )
        DropdownMenuItem(
          text = { Text("Copy") },
          onClick = {
            showMenu = false
            onCopy()
          },
        )
      }
      DropdownMenuItem(
        text = { Text("Paste Into") },
        enabled = hasClipboard,
        onClick = {
          showMenu = false
          onPasteInto()
        },
      )
      if (!node.isService) {
        DropdownMenuItem(
          text = { Text("Duplicate") },
          onClick = {
            showMenu = false
            onDuplicate()
          },
        )
        DropdownMenuItem(
          text = { Text("Rename") },
          onClick = {
            showMenu = false
            onRename()
          },
        )
        DropdownMenuItem(
          text = { Text("Group (Model)") },
          onClick = {
            showMenu = false
            onGroupModel()
          },
        )
        if (node.className == "Model" || node.className == "Folder") {
          DropdownMenuItem(
            text = { Text("Ungroup") },
            onClick = {
              showMenu = false
              onUngroup()
            },
          )
        }
        if (node.isBasePart || node.className == "Model") {
          DropdownMenuItem(
            text = { Text("Zoom To") },
            onClick = {
              showMenu = false
              onZoomTo()
            },
          )
        }
        DropdownMenuItem(
          text = { Text("Save to File (.rbxm)...") },
          onClick = {
            showMenu = false
            onExportSelection()
          },
        )
      }
      if (node.children.isNotEmpty() || node.isService) {
        HorizontalDivider()
        DropdownMenuItem(
          text = { Text("Select Children") },
          onClick = {
            showMenu = false
            onSelectChildren()
          },
        )
        DropdownMenuItem(
          text = { Text("Expand All") },
          onClick = {
            showMenu = false
            onExpandSubtree()
          },
        )
        if (node.isService) {
          DropdownMenuItem(
            text = { Text("Collapse All") },
            onClick = {
              showMenu = false
              onCollapseAll()
            },
          )
        }
      }
      if (!node.isService) {
        HorizontalDivider()
        DropdownMenuItem(
          text = { Text("Delete", color = StudioStopRed) },
          onClick = {
            showMenu = false
            onDelete()
          },
        )
      }
    }
  }
}

internal fun classIconAndTint(className: String): Pair<ImageVector, Color> =
  when (className) {
    "Workspace" -> Icons.Default.Inventory2 to Color(0xFF60A5FA)
    "Players" -> Icons.Default.People to Color(0xFF34D399)
    "Lighting", "Sky", "Atmosphere" -> Icons.Default.WbSunny to Color(0xFFFBBF24)
    "PointLight", "SpotLight", "SurfaceLight" -> Icons.Default.Lightbulb to Color(0xFFFDE047)
    "MaterialService", "Texture", "Decal" -> Icons.Default.Image to Color(0xFFA78BFA)
    "ReplicatedFirst", "ReplicatedStorage", "Folder" -> Icons.Default.Folder to Color(0xFFF59E0B)
    "ServerScriptService", "Script" -> Icons.Default.Code to Color(0xFF4ADE80)
    "LocalScript" -> Icons.Default.Code to Color(0xFF38BDF8)
    "ModuleScript" -> Icons.Default.Code to Color(0xFFC084FC)
    "ServerStorage" -> Icons.Default.Inventory2 to Color(0xFF94A3B8)
    "StarterGui", "ScreenGui", "BillboardGui", "SurfaceGui", "Frame", "ScrollingFrame", "CanvasGroup",
    "TextLabel", "TextButton", "TextBox", "ImageLabel", "ImageButton",
    "UICorner", "UIStroke", "UIGradient", "UIPadding", "UIListLayout", "UIGridLayout" ->
      Icons.Default.Layers to Color(0xFF38BDF8)
    "StarterPack", "StarterPlayer", "Humanoid", "Accessory", "Animation", "KeyframeSequence" ->
      Icons.Default.AccessibilityNew to Color(0xFFFB7185)
    "Teams", "Team" -> Icons.Default.Groups to Color(0xFF2DD4BF)
    "SoundService", "Sound" -> Icons.Default.AudioFile to Color(0xFFF472B6)
    "Camera" -> Icons.Default.CameraAlt to Color(0xFFE2E8F0)
    "Terrain" -> Icons.Default.Terrain to Color(0xFF4ADE80)
    "SpawnLocation" -> Icons.Default.Flag to Color(0xFF60A5FA)
    "Model" -> Icons.Default.Category to Color(0xFFFB923C)
    "Part", "MeshPart", "WedgePart", "CornerWedgePart", "TrussPart", "Seat", "VehicleSeat",
    "UnionOperation", "IntersectOperation" -> Icons.Default.ViewInAr to StudioBlueBright
    "NegateOperation" -> Icons.Default.ViewInAr to Color(0xFFF87171)
    "ParticleEmitter", "Highlight" -> Icons.Default.AutoAwesome to Color(0xFFE879F9)
    "Attachment" -> Icons.Default.Place to Color(0xFFFACC15)
    "WeldConstraint", "NoCollisionConstraint", "HingeConstraint", "RopeConstraint" ->
      Icons.Default.Link to Color(0xFF93C5FD)
    "ClickDetector", "ProximityPrompt" -> Icons.Default.TouchApp to Color(0xFF34D399)
    "RemoteEvent", "RemoteFunction", "BindableEvent" -> Icons.Default.WifiTethering to Color(0xFFFBBF24)
    else -> Icons.Default.Widgets to StudioTextSecondary
  }

@Composable
fun OutputPanelContent(
  logs: List<OutputLogEntry>,
  filter: OutputLogFilter = OutputLogFilter.All,
  commandHistory: List<String> = emptyList(),
  focusCommandBarTick: Int = 0,
  onSelectFilter: (OutputLogFilter) -> Unit = {},
  onClear: () -> Unit,
  onRunCommand: (String) -> Unit,
) {
  var cmd by remember { mutableStateOf("") }
  var historyIdx by remember(commandHistory.size) { mutableIntStateOf(-1) }
  val focusRequester = remember { FocusRequester() }
  val listState = rememberLazyListState()

  val filteredLogs =
    remember(logs, filter) {
      when (filter) {
        OutputLogFilter.All -> logs
        OutputLogFilter.Messages -> logs.filter { it.level == OutputLogLevel.Info || it.level == OutputLogLevel.Print }
        OutputLogFilter.Warnings -> logs.filter { it.level == OutputLogLevel.Warning }
        OutputLogFilter.Errors -> logs.filter { it.level == OutputLogLevel.Error }
      }
    }

  LaunchedEffect(focusCommandBarTick) {
    if (focusCommandBarTick > 0) {
      runCatching { focusRequester.requestFocus() }
    }
  }
  LaunchedEffect(filteredLogs.size) {
    if (filteredLogs.isNotEmpty()) {
      runCatching { listState.scrollToItem(filteredLogs.lastIndex) }
    }
  }

  fun submitCmd() {
    val clean = cmd.trim()
    if (clean.isNotEmpty()) {
      onRunCommand(clean)
      cmd = ""
      historyIdx = -1
    }
  }

  Column(modifier = Modifier.fillMaxSize().background(StudioBackground)) {
    // Output Filter & Clear Strip
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .background(StudioSurface)
          .border(0.5.dp, StudioDivider)
          .padding(horizontal = 6.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        OutputLogFilter.entries.forEach { f ->
          val active = f == filter
          val count =
            when (f) {
              OutputLogFilter.All -> logs.size
              OutputLogFilter.Messages -> logs.count { it.level == OutputLogLevel.Info || it.level == OutputLogLevel.Print }
              OutputLogFilter.Warnings -> logs.count { it.level == OutputLogLevel.Warning }
              OutputLogFilter.Errors -> logs.count { it.level == OutputLogLevel.Error }
            }
          Surface(
            onClick = { onSelectFilter(f) },
            color = if (active) StudioBluePrimary.copy(alpha = 0.25f) else StudioSurfaceVariant,
            shape = RoundedCornerShape(10.dp),
            modifier =
              Modifier
                .border(0.5.dp, if (active) StudioBlueBright else StudioPanelBorder, RoundedCornerShape(10.dp))
                .testTag("output_filter_${f.name.lowercase()}"),
          ) {
            Text(
              text = if (count > 0 && f != OutputLogFilter.All) "${f.label} ($count)" else f.label,
              style = MaterialTheme.typography.labelSmall,
              color = if (active) Color.White else StudioTextSecondary,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            )
          }
        }
      }
      IconButton(onClick = onClear, modifier = Modifier.size(24.dp).testTag("output_clear_btn")) {
        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear Output", tint = StudioTextSecondary, modifier = Modifier.size(15.dp))
      }
    }

    LazyColumn(
      state = listState,
      modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      items(filteredLogs, key = { it.id }) { entry ->
        val color =
          when (entry.level) {
            OutputLogLevel.Info -> StudioTextSecondary
            OutputLogLevel.Warning -> StudioWarnAmber
            OutputLogLevel.Error -> StudioStopRed
            OutputLogLevel.Print -> StudioPlayGreen
          }
        Text(
          text = "[${entry.timestamp}] ${entry.message}",
          style = MaterialTheme.typography.labelSmall,
          fontFamily = JetBrainsMono,
          color = color,
        )
      }
    }

    // Roblox Command Bar ("Run a command (Lua)") with history navigation
    Row(
      modifier = Modifier.fillMaxWidth().background(StudioSurfaceVariant).padding(horizontal = 6.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(">", color = StudioBlueBright, fontFamily = JetBrainsMono, fontSize = 12.sp, modifier = Modifier.padding(end = 4.dp))
      BasicTextField(
        value = cmd,
        onValueChange = { cmd = it },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { submitCmd() }),
        textStyle = TextStyle(color = StudioTextPrimary, fontSize = 12.sp, fontFamily = JetBrainsMono),
        cursorBrush = SolidColor(StudioBluePrimary),
        modifier =
          Modifier
            .weight(1f)
            .padding(vertical = 4.dp)
            .focusRequester(focusRequester)
            .testTag("output_command_input"),
        decorationBox = { inner ->
          if (cmd.isEmpty()) Text("Run a command (Lua)", color = StudioTextMuted, fontSize = 12.sp)
          inner()
        },
      )
      if (commandHistory.isNotEmpty()) {
        IconButton(
          onClick = {
            val nextIdx = (historyIdx + 1).coerceAtMost(commandHistory.lastIndex)
            historyIdx = nextIdx
            cmd = commandHistory[commandHistory.lastIndex - nextIdx]
          },
          modifier = Modifier.size(26.dp),
        ) {
          Icon(Icons.Default.ExpandLess, contentDescription = "Previous command", tint = StudioTextSecondary, modifier = Modifier.size(16.dp))
        }
        IconButton(
          onClick = {
            val nextIdx = historyIdx - 1
            if (nextIdx < 0) {
              historyIdx = -1
              cmd = ""
            } else {
              historyIdx = nextIdx
              cmd = commandHistory[commandHistory.lastIndex - nextIdx]
            }
          },
          modifier = Modifier.size(26.dp),
        ) {
          Icon(Icons.Default.ExpandMore, contentDescription = "Next command", tint = StudioTextSecondary, modifier = Modifier.size(16.dp))
        }
      }
      IconButton(
        onClick = { submitCmd() },
        modifier = Modifier.size(28.dp).testTag("output_command_send"),
      ) {
        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Run command", tint = StudioBlueBright, modifier = Modifier.size(16.dp))
      }
    }
  }
}

@Composable
fun ToolboxPanelContent(
  activeTab: ToolboxTab = ToolboxTab.CreatorStore,
  activeCategory: ToolboxCategory = ToolboxCategory.Models,
  activePriceFilter: ToolboxPriceFilter = ToolboxPriceFilter.Any,
  searchQuery: String = "",
  catalogItems: List<ToolboxCatalogItem> = emptyList(),
  isLoadingCatalog: Boolean = false,
  catalogStatusMessage: String? = null,
  catalogIsError: Boolean = false,
  importedModels: List<RobloxInstance> = emptyList(),
  installedPlugins: List<InstalledPlugin> = emptyList(),
  onSelectTab: (ToolboxTab) -> Unit = {},
  onSelectCategory: (ToolboxCategory) -> Unit = {},
  onSelectPriceFilter: (ToolboxPriceFilter) -> Unit = {},
  onSearchQueryChange: (String) -> Unit = {},
  onSearchSubmit: () -> Unit = {},
  onSelectCatalogItem: (ToolboxCatalogItem) -> Unit = {},
  onInsertPart: (String, PartType?) -> Unit,
  onInsertCustomModel: (RobloxInstance) -> Unit = {},
  onRunPlugin: (InstalledPlugin) -> Unit = {},
) {
  val partCatalog =
    remember {
      listOf(
        Triple("Part (Block)", "Part", PartType.Block),
        Triple("Sphere", "Part", PartType.Ball),
        Triple("Cylinder", "Part", PartType.Cylinder),
        Triple("WedgePart", "WedgePart", PartType.Wedge),
        Triple("CornerWedgePart", "CornerWedgePart", PartType.CornerWedge),
        Triple("TrussPart", "TrussPart", null),
        Triple("SpawnLocation", "SpawnLocation", null),
        Triple("Seat", "Seat", null),
        Triple("VehicleSeat", "VehicleSeat", null),
      )
    }
  val objectCatalog =
    remember {
      listOf(
        "Script" to "Server-side Luau Script",
        "LocalScript" to "Client-side Luau LocalScript",
        "ModuleScript" to "Reusable ModuleScript",
        "ScreenGui" to "Root 2D UI container",
        "Model" to "3D Model container",
        "Folder" to "Hierarchy folder",
        "PointLight" to "Omnidirectional point light",
        "ParticleEmitter" to "3D particle effect emitter",
        "Attachment" to "Part attachment pivot point",
        "WeldConstraint" to "Rigid constraint between parts",
      )
    }

  Column(modifier = Modifier.fillMaxSize().background(StudioSurface)) {
    // 4 Toolbox Tabs: Creator Store, Inventory, Parts, Objects
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .background(StudioBackground)
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 6.dp, vertical = 5.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      ToolboxTab.entries.forEach { tab ->
        val selected = tab == activeTab
        Surface(
          onClick = { onSelectTab(tab) },
          color = if (selected) StudioBluePrimary else StudioSurfaceVariant,
          shape = RoundedCornerShape(7.dp),
          modifier =
            Modifier
              .border(0.5.dp, if (selected) StudioBlueBright else StudioPanelBorder, RoundedCornerShape(7.dp))
              .testTag("toolbox_tab_${tab.name.lowercase()}"),
        ) {
          Text(
            text = tab.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) Color.White else StudioTextSecondary,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
          )
        }
      }
    }

    // Shared Search Input (submits Creator Store search on Enter/Search icon)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(end = 6.dp)) {
      Box(modifier = Modifier.weight(1f)) {
        PanelSearchInput(
          value = searchQuery,
          onValueChange = onSearchQueryChange,
          placeholder =
            when (activeTab) {
              ToolboxTab.CreatorStore -> "Search keyword or rbxassetid://..."
              ToolboxTab.Inventory -> "Filter imported models & plugins..."
              ToolboxTab.Parts -> "Filter parts..."
              ToolboxTab.Objects -> "Filter objects..."
            },
          testTag = "toolbox_search",
          onSubmit = onSearchSubmit,
        )
      }
      if (activeTab == ToolboxTab.CreatorStore) {
        IconButton(onClick = onSearchSubmit, modifier = Modifier.size(28.dp).testTag("toolbox_search_submit")) {
          Icon(Icons.Default.Search, contentDescription = "Search Creator Store", tint = StudioBlueBright, modifier = Modifier.size(16.dp))
        }
      }
    }

    when (activeTab) {
      ToolboxTab.CreatorStore -> {
        // Category Chips (Models, Plugins, Images, Audio, Meshes)
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 2.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          ToolboxCategory.entries.forEach { cat ->
            val sel = cat == activeCategory
            Surface(
              onClick = { onSelectCategory(cat) },
              color = if (sel) StudioBluePrimary.copy(alpha = 0.28f) else StudioSurfaceVariant,
              shape = RoundedCornerShape(10.dp),
              modifier =
                Modifier
                  .border(0.5.dp, if (sel) StudioBlueBright else StudioPanelBorder, RoundedCornerShape(10.dp))
                  .testTag("toolbox_cat_${cat.name.lowercase()}"),
            ) {
              Text(
                text = cat.label,
                style = MaterialTheme.typography.labelSmall,
                color = if (sel) Color.White else StudioTextSecondary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
          }
        }
        // Price Filter Chips
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          ToolboxPriceFilter.entries.forEach { pf ->
            val sel = pf == activePriceFilter
            Surface(
              onClick = { onSelectPriceFilter(pf) },
              color = if (sel) StudioPlayGreen.copy(alpha = 0.22f) else Color.Transparent,
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.border(0.5.dp, if (sel) StudioPlayGreen else StudioDivider, RoundedCornerShape(8.dp)),
            ) {
              Text(
                text = pf.label,
                style = MaterialTheme.typography.labelSmall,
                color = if (sel) StudioPlayGreen else StudioTextMuted,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
              )
            }
          }
        }

        if (isLoadingCatalog) {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
              CircularProgressIndicator(modifier = Modifier.size(24.dp), color = StudioBlueBright, strokeWidth = 2.5.dp)
              Text("Searching Roblox Creator Store...", style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
            }
          }
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxSize().padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            if (!catalogStatusMessage.isNullOrBlank()) {
              item {
                Surface(
                  color = if (catalogIsError) StudioStopRed.copy(alpha = 0.12f) else StudioSurfaceVariant,
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier.fillMaxWidth().border(0.5.dp, if (catalogIsError) StudioStopRed else StudioPanelBorder, RoundedCornerShape(8.dp)),
                ) {
                  Text(
                    text = catalogStatusMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (catalogIsError) Color(0xFFFCA5A5) else StudioTextSecondary,
                    modifier = Modifier.padding(10.dp),
                  )
                }
              }
            }
            items(catalogItems, key = { "CS_${it.assetId}" }) { item ->
              Surface(
                onClick = { onSelectCatalogItem(item) },
                color = StudioSurfaceVariant,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().border(0.5.dp, StudioPanelBorder, RoundedCornerShape(8.dp)),
              ) {
                Row(
                  modifier = Modifier.padding(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  if (!item.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                      model = item.thumbnailUrl,
                      contentDescription = item.name,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)).background(StudioBackground),
                    )
                  } else {
                    val icon =
                      when (item.category) {
                        ToolboxCategory.Plugins -> Icons.Default.Extension
                        ToolboxCategory.Images -> Icons.Default.Image
                        ToolboxCategory.Audio -> Icons.Default.AudioFile
                        else -> Icons.Default.ViewInAr
                      }
                    Box(
                      modifier = Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)).background(StudioBackground),
                      contentAlignment = Alignment.Center,
                    ) {
                      Icon(icon, contentDescription = null, tint = StudioBlueBright, modifier = Modifier.size(22.dp))
                    }
                  }
                  Spacer(modifier = Modifier.width(8.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(item.name, style = MaterialTheme.typography.bodySmall, color = StudioTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                      text = "by ${item.creatorName} • ${if (item.isFree) "Free" else "R$ ${item.priceRobux}"}",
                      style = MaterialTheme.typography.labelSmall,
                      color = if (item.isFree) StudioPlayGreen else StudioWarnAmber,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = if (item.category == ToolboxCategory.Plugins) "Tap to Install Plugin" else "Tap to Insert (ID ${item.assetId})",
                      style = MaterialTheme.typography.labelSmall,
                      color = StudioTextMuted,
                    )
                  }
                }
              }
            }
          }
        }
      }

      ToolboxTab.Inventory -> {
        val q = searchQuery
        val filteredImported = remember(q, importedModels) {
          if (q.isBlank()) importedModels else importedModels.filter { it.name.contains(q, true) }
        }
        val filteredPlugins = remember(q, installedPlugins) {
          if (q.isBlank()) installedPlugins else installedPlugins.filter { it.name.contains(q, true) }
        }
        LazyColumn(modifier = Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          if (filteredImported.isEmpty() && filteredPlugins.isEmpty()) {
            item {
              Text(
                text = "No imported .rbxm models or installed plugins yet. Use File -> Import Model or Creator Store -> Plugins.",
                style = MaterialTheme.typography.labelSmall,
                color = StudioTextMuted,
                modifier = Modifier.padding(8.dp),
              )
            }
          }
          items(filteredImported, key = { "IMP_${it.id}" }) { model ->
            Surface(
              onClick = { onInsertCustomModel(model) },
              color = StudioSurfaceVariant,
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.fillMaxWidth().border(1.dp, StudioBluePrimary.copy(alpha = 0.6f), RoundedCornerShape(8.dp)),
            ) {
              Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Inventory2, contentDescription = null, tint = StudioPlayGreen, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                  Text(model.name, style = MaterialTheme.typography.bodySmall, color = StudioTextPrimary)
                  Text("Imported ${model.className} • Tap to insert", style = MaterialTheme.typography.labelSmall, color = StudioBlueBright)
                }
              }
            }
          }
          items(filteredPlugins, key = { "PLG_${it.id}" }) { plg ->
            Surface(
              onClick = { onRunPlugin(plg) },
              color = StudioSurfaceVariant,
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.fillMaxWidth().border(0.5.dp, StudioPanelBorder, RoundedCornerShape(8.dp)),
            ) {
              Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Extension, contentDescription = null, tint = StudioBlueBright, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                  Text(plg.name, style = MaterialTheme.typography.bodySmall, color = StudioTextPrimary)
                  Text("${plg.sourceLabel} • Tap to run", style = MaterialTheme.typography.labelSmall, color = StudioTextMuted)
                }
              }
            }
          }
        }
      }

      ToolboxTab.Parts -> {
        val filtered = remember(searchQuery, partCatalog) {
          if (searchQuery.isBlank()) partCatalog else partCatalog.filter { it.first.contains(searchQuery, true) }
        }
        LazyColumn(modifier = Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          items(filtered) { (label, cls, shape) ->
            Surface(
              onClick = { onInsertPart(cls, shape) },
              color = StudioSurfaceVariant,
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.fillMaxWidth().border(0.5.dp, StudioPanelBorder, RoundedCornerShape(8.dp)),
            ) {
              Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                val (icon, tint) = classIconAndTint(cls)
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                  Text(label, style = MaterialTheme.typography.bodySmall, color = StudioTextPrimary)
                  Text("Tap to insert into Workspace", style = MaterialTheme.typography.labelSmall, color = StudioTextMuted)
                }
              }
            }
          }
        }
      }

      ToolboxTab.Objects -> {
        val filtered = remember(searchQuery, objectCatalog) {
          if (searchQuery.isBlank()) objectCatalog else objectCatalog.filter { it.first.contains(searchQuery, true) || it.second.contains(searchQuery, true) }
        }
        LazyColumn(modifier = Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          items(filtered) { (cls, summary) ->
            Surface(
              onClick = { onInsertPart(cls, null) },
              color = StudioSurfaceVariant,
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.fillMaxWidth().border(0.5.dp, StudioPanelBorder, RoundedCornerShape(8.dp)),
            ) {
              Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                val (icon, tint) = classIconAndTint(cls)
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                  Text(cls, style = MaterialTheme.typography.bodySmall, color = StudioTextPrimary)
                  Text(summary, style = MaterialTheme.typography.labelSmall, color = StudioTextMuted)
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PanelSearchInput(
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  testTag: String,
  onSubmit: (() -> Unit)? = null,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(6.dp)
        .clip(RoundedCornerShape(6.dp))
        .background(StudioBackground)
        .border(0.5.dp, StudioPanelBorder, RoundedCornerShape(6.dp))
        .padding(horizontal = 8.dp, vertical = 5.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(Icons.Default.Search, contentDescription = null, tint = StudioTextMuted, modifier = Modifier.size(14.dp))
    Spacer(modifier = Modifier.width(6.dp))
    BasicTextField(
      value = value,
      onValueChange = onValueChange,
      singleLine = true,
      keyboardOptions = KeyboardOptions(imeAction = if (onSubmit != null) ImeAction.Search else ImeAction.Done),
      keyboardActions = KeyboardActions(onSearch = { onSubmit?.invoke() }, onDone = { onSubmit?.invoke() }),
      textStyle = TextStyle(color = StudioTextPrimary, fontSize = 12.sp),
      cursorBrush = SolidColor(StudioBluePrimary),
      modifier = Modifier.fillMaxWidth().testTag(testTag),
      decorationBox = { inner ->
        if (value.isEmpty()) Text(placeholder, color = StudioTextMuted, fontSize = 12.sp)
        inner()
      },
    )
  }
}
