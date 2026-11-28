package com.example.ui.editor

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.OutputLogEntry
import com.example.engine.OutputLogLevel
import com.example.engine.PartType
import com.example.engine.RobloxInstance
import com.example.engine.RobloxMaterial
import com.example.engine.Vector3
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
  selectedId: String?,
  expandedIds: Set<String>,
  searchQuery: String,
  onSearchChange: (String) -> Unit,
  onSelect: (String) -> Unit,
  onToggleExpand: (String) -> Unit,
  onInsertInto: (String) -> Unit,
  onExpandAll: () -> Unit,
  onDuplicate: (String) -> Unit,
  onDelete: (String) -> Unit,
  onGroupModel: (String) -> Unit,
  onZoomTo: (String) -> Unit,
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
    PanelSearchInput(
      value = searchQuery,
      onValueChange = onSearchChange,
      placeholder = "Filter workspace...",
      testTag = "explorer_search",
    )
    LazyColumn(modifier = Modifier.fillMaxSize()) {
      items(flatRows, key = { it.first.id }) { (node, depth) ->
        ExplorerRow(
          node = node,
          depth = depth,
          isSelected = node.id == selectedId,
          isExpanded = node.id in expandedIds,
          onClick = { onSelect(node.id) },
          onToggleExpand = { onToggleExpand(node.id) },
          onInsertInto = { onInsertInto(node.id) },
          onExpandAll = onExpandAll,
          onDuplicate = { onDuplicate(node.id) },
          onDelete = { onDelete(node.id) },
          onGroupModel = { onGroupModel(node.id) },
          onZoomTo = { onZoomTo(node.id) },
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
  isExpanded: Boolean,
  onClick: () -> Unit,
  onToggleExpand: () -> Unit,
  onInsertInto: () -> Unit,
  onExpandAll: () -> Unit,
  onDuplicate: () -> Unit,
  onDelete: () -> Unit,
  onGroupModel: () -> Unit,
  onZoomTo: () -> Unit,
) {
  var showMenu by remember { mutableStateOf(false) }

  Box {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .background(if (isSelected) StudioBluePrimary.copy(alpha = 0.28f) else Color.Transparent)
          .combinedClickable(onClick = onClick, onLongClick = {
            onClick()
            showMenu = true
          })
          .padding(start = (6 + depth * 14).dp, end = 6.dp, top = 5.dp, bottom = 5.dp)
          .testTag("explorer_node_${node.name}"),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (node.children.isNotEmpty()) {
        Icon(
          imageVector = if (isExpanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
          contentDescription = "Expand",
          tint = StudioTextSecondary,
          modifier = Modifier.size(16.dp).clickable { onToggleExpand() },
        )
      } else {
        Spacer(modifier = Modifier.width(16.dp))
      }
      Spacer(modifier = Modifier.width(4.dp))
      Icon(
        imageVector = classIcon(node.className),
        contentDescription = node.className,
        tint = if (node.isBasePart) StudioBlueBright else StudioTextSecondary,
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
      DropdownMenuItem(
        text = { Text("Insert Object...") },
        onClick = {
          showMenu = false
          onInsertInto()
        },
      )
      DropdownMenuItem(
        text = { Text("Expand All") },
        onClick = {
          showMenu = false
          onExpandAll()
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
          text = { Text("Group (Model)") },
          onClick = {
            showMenu = false
            onGroupModel()
          },
        )
        DropdownMenuItem(
          text = { Text("Zoom To") },
          onClick = {
            showMenu = false
            onZoomTo()
          },
        )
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

private fun classIcon(className: String): ImageVector =
  when (className) {
    "Workspace" -> Icons.Default.Inventory2
    "Lighting" -> Icons.Default.WbSunny
    "Part", "WedgePart", "CornerWedgePart", "TrussPart", "SpawnLocation" -> Icons.Default.ViewInAr
    "Script", "LocalScript", "ModuleScript" -> Icons.Default.Code
    "ScreenGui", "Frame", "TextLabel", "TextButton" -> Icons.Default.Layers
    else -> Icons.Default.Folder
  }

@Composable
fun PropertiesPanelContent(
  selected: RobloxInstance?,
  onUpdateSelected: ((RobloxInstance) -> RobloxInstance) -> Unit,
  onOpenColorPicker: (String) -> Unit,
  onOpenSurfacePicker: (String) -> Unit,
) {
  if (selected == null) {
    Box(modifier = Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
      Text("Select an instance in Explorer or Viewport.", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
    }
    return
  }

  var showMaterialMenu by remember { mutableStateOf(false) }

  Column(
    modifier = Modifier.fillMaxSize().background(StudioSurface).verticalScroll(rememberScrollState()).padding(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = "${selected.className} - \"${selected.name}\"",
      style = MaterialTheme.typography.titleSmall,
      color = StudioBlueBright,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )

    PropertySection("Data") {
      EditablePropertyRow(
        label = "Name",
        value = selected.name,
        onCommit = { next -> if (next.isNotBlank()) onUpdateSelected { it.copy(name = next) } },
      )
      StaticPropertyRow("ClassName", selected.className)
    }

    if (selected.isBasePart) {
      PropertySection("Appearance") {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clickable { onOpenColorPicker(selected.id) }
              .padding(vertical = 4.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Color", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
              modifier =
                Modifier
                  .size(16.dp)
                  .clip(RoundedCornerShape(4.dp))
                  .background(selected.color.toComposeColor())
                  .border(1.dp, StudioPanelBorder, RoundedCornerShape(4.dp))
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(selected.brickColorName, style = MaterialTheme.typography.bodySmall, color = StudioTextPrimary)
          }
        }

        Box {
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .clickable { showMaterialMenu = true }
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text("Material", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
            Text(selected.material.displayName, style = MaterialTheme.typography.bodySmall, color = StudioBlueBright)
          }
          DropdownMenu(expanded = showMaterialMenu, onDismissRequest = { showMaterialMenu = false }) {
            RobloxMaterial.partMaterials.take(18).forEach { mat ->
              DropdownMenuItem(
                text = { Text(mat.displayName) },
                onClick = {
                  showMaterialMenu = false
                  onUpdateSelected { it.copy(material = mat) }
                },
              )
            }
          }
        }

        EditablePropertyRow(
          label = "Transparency",
          value = selected.transparency.toString(),
          onCommit = { v ->
            v.toFloatOrNull()?.let { f ->
              onUpdateSelected { it.copy(transparency = f.coerceIn(0f, 1f)) }
            }
          },
        )
        SwitchPropertyRow(
          label = "CastShadow",
          checked = selected.castShadow,
          onChange = { c -> onUpdateSelected { it.copy(castShadow = c) } },
        )
      }

      PropertySection("Transform") {
        EditablePropertyRow(
          label = "Position",
          value = selected.position.formatted(),
          onCommit = { text ->
            Vector3.parse(text)?.let { v -> onUpdateSelected { it.copy(position = v) } }
          },
        )
        EditablePropertyRow(
          label = "Size",
          value = selected.size.formatted(),
          onCommit = { text ->
            Vector3.parse(text)?.let { v ->
              onUpdateSelected {
                it.copy(size = Vector3(v.x.coerceAtLeast(0.2f), v.y.coerceAtLeast(0.2f), v.z.coerceAtLeast(0.2f)))
              }
            }
          },
        )
        EditablePropertyRow(
          label = "Orientation",
          value = selected.orientation.formatted(),
          onCommit = { text ->
            Vector3.parse(text)?.let { v -> onUpdateSelected { it.copy(orientation = v) } }
          },
        )
      }

      PropertySection("Behavior & Surface") {
        SwitchPropertyRow(
          label = "Anchored",
          checked = selected.anchored,
          onChange = { c -> onUpdateSelected { it.copy(anchored = c) } },
        )
        SwitchPropertyRow(
          label = "CanCollide",
          checked = selected.canCollide,
          onChange = { c -> onUpdateSelected { it.copy(canCollide = c) } },
        )
        SwitchPropertyRow(
          label = "Locked",
          checked = selected.locked,
          onChange = { c -> onUpdateSelected { it.copy(locked = c) } },
        )
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clickable { onOpenSurfacePicker(selected.id) }
              .padding(vertical = 4.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text("TopSurface", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
          Text(selected.topSurface.displayName, style = MaterialTheme.typography.bodySmall, color = StudioBlueBright)
        }
      }
    } else if (selected.attributes.isNotEmpty()) {
      PropertySection("Attributes") {
        selected.attributes.forEach { (k, v) ->
          StaticPropertyRow(k, v)
        }
      }
    }
  }
}

@Composable
private fun PropertySection(title: String, content: @Composable () -> Unit) {
  Surface(
    color = StudioSurfaceVariant,
    shape = RoundedCornerShape(8.dp),
    modifier = Modifier.fillMaxWidth().border(0.5.dp, StudioDivider, RoundedCornerShape(8.dp)),
  ) {
    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(title, style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
      HorizontalDivider(color = StudioDivider)
      content()
    }
  }
}

@Composable
private fun StaticPropertyRow(label: String, value: String) {
  Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
    Text(value, style = MaterialTheme.typography.bodySmall, color = StudioTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

@Composable
private fun EditablePropertyRow(label: String, value: String, onCommit: (String) -> Unit) {
  var editing by remember(value) { mutableStateOf(value) }
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary, modifier = Modifier.weight(0.42f))
    BasicTextField(
      value = editing,
      onValueChange = {
        editing = it
        onCommit(it)
      },
      singleLine = true,
      textStyle = TextStyle(color = StudioTextPrimary, fontSize = 12.sp, fontFamily = JetBrainsMono),
      cursorBrush = SolidColor(StudioBluePrimary),
      modifier =
        Modifier
          .weight(0.58f)
          .clip(RoundedCornerShape(4.dp))
          .background(StudioBackground)
          .padding(horizontal = 6.dp, vertical = 3.dp),
    )
  }
}

@Composable
private fun SwitchPropertyRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
    Switch(checked = checked, onCheckedChange = onChange)
  }
}

@Composable
fun OutputPanelContent(
  logs: List<OutputLogEntry>,
  onClear: () -> Unit,
  onRunCommand: (String) -> Unit,
) {
  var cmd by remember { mutableStateOf("") }
  Column(modifier = Modifier.fillMaxSize().background(StudioBackground)) {
    LazyColumn(
      modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      items(logs, key = { it.id }) { entry ->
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
          color = color,
        )
      }
    }
    Row(
      modifier = Modifier.fillMaxWidth().background(StudioSurfaceVariant).padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      BasicTextField(
        value = cmd,
        onValueChange = { cmd = it },
        singleLine = true,
        textStyle = TextStyle(color = StudioTextPrimary, fontSize = 12.sp, fontFamily = JetBrainsMono),
        cursorBrush = SolidColor(StudioBluePrimary),
        modifier = Modifier.weight(1f).padding(vertical = 4.dp).testTag("output_command_input"),
        decorationBox = { inner ->
          if (cmd.isEmpty()) Text("Run a command (Lua)", color = StudioTextMuted, fontSize = 12.sp)
          inner()
        },
      )
      IconButton(
        onClick = {
          onRunCommand(cmd)
          cmd = ""
        },
        modifier = Modifier.size(30.dp).testTag("output_command_send"),
      ) {
        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Run command", tint = StudioBlueBright, modifier = Modifier.size(16.dp))
      }
      IconButton(onClick = onClear, modifier = Modifier.size(30.dp)) {
        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear Output", tint = StudioTextSecondary, modifier = Modifier.size(16.dp))
      }
    }
  }
}

@Composable
fun ToolboxPanelContent(
  onInsertPart: (String, PartType?) -> Unit,
) {
  var query by remember { mutableStateOf("") }
  val catalog =
    remember {
      listOf(
        Triple("Part (Block)", "Part", PartType.Block),
        Triple("Sphere", "Part", PartType.Ball),
        Triple("Cylinder", "Part", PartType.Cylinder),
        Triple("WedgePart", "WedgePart", PartType.Wedge),
        Triple("CornerWedgePart", "CornerWedgePart", PartType.CornerWedge),
        Triple("TrussPart", "TrussPart", null),
        Triple("SpawnLocation", "SpawnLocation", null),
        Triple("Script", "Script", null),
        Triple("LocalScript", "LocalScript", null),
        Triple("ScreenGui", "ScreenGui", null),
      )
    }
  val filtered =
    remember(query) {
      if (query.isBlank()) catalog else catalog.filter { it.first.contains(query, true) }
    }

  Column(modifier = Modifier.fillMaxSize().background(StudioSurface)) {
    PanelSearchInput(
      value = query,
      onValueChange = { query = it },
      placeholder = "Search Creator Store & Parts...",
      testTag = "toolbox_search",
    )
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      items(filtered) { (label, cls, shape) ->
        Surface(
          onClick = { onInsertPart(cls, shape) },
          color = StudioSurfaceVariant,
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier.fillMaxWidth().border(0.5.dp, StudioPanelBorder, RoundedCornerShape(8.dp)),
        ) {
          Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Default.Widgets, contentDescription = null, tint = StudioBlueBright, modifier = Modifier.size(18.dp))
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
}

@Composable
private fun PanelSearchInput(
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  testTag: String,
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
