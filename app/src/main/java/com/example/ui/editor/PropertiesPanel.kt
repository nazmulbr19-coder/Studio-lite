package com.example.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.BrickColor
import com.example.engine.NormalId
import com.example.engine.PartType
import com.example.engine.RobloxInstance
import com.example.engine.RobloxMaterial
import com.example.engine.SurfaceType
import com.example.engine.Vector3
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBlueBright
import com.example.ui.theme.StudioBluePrimary
import com.example.ui.theme.StudioDivider
import com.example.ui.theme.StudioPanelBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@Composable
fun PropertiesPanelContent(
  selectedInstances: List<RobloxInstance>,
  parentName: String,
  searchQuery: String,
  onSearchChange: (String) -> Unit,
  onUpdateSelected: ((RobloxInstance) -> RobloxInstance) -> Unit,
  onOpenColorPicker: (String) -> Unit,
  onOpenSurfacePicker: (String) -> Unit,
  onOpenScriptEditor: (String) -> Unit = {},
) {
  val selected = selectedInstances.firstOrNull()
  if (selected == null) {
    Column(modifier = Modifier.fillMaxSize().background(StudioSurface)) {
      PropertiesSearchField(value = searchQuery, onValueChange = onSearchChange)
      Box(modifier = Modifier.fillMaxSize().padding(14.dp), contentAlignment = Alignment.Center) {
        Text(
          text = "Select an instance in Explorer or Viewport to inspect and edit Properties.",
          style = MaterialTheme.typography.bodySmall,
          color = StudioTextSecondary,
        )
      }
    }
    return
  }

  val isMulti = selectedInstances.size > 1
  val q = searchQuery.trim()
  fun matches(category: String, vararg keys: String): Boolean {
    if (q.isEmpty()) return true
    if (category.contains(q, ignoreCase = true)) return true
    return keys.any { it.contains(q, ignoreCase = true) }
  }

  val anyBasePart = selectedInstances.any { it.isBasePart }
  val isTeamOrSpawn = selected.className == "SpawnLocation" || selected.className == "Team"
  val isLightingClass =
    selected.className in listOf("Lighting", "PointLight", "SpotLight", "SurfaceLight", "Sky", "Atmosphere")
  val isTextureOrDecal = selected.className == "Texture" || selected.className == "Decal"
  val isScriptClass = selected.className in listOf("Script", "LocalScript", "ModuleScript")
  val isUiClass =
    selected.className.startsWith("UI") ||
      selected.className in
      listOf(
        "ScreenGui",
        "BillboardGui",
        "SurfaceGui",
        "Frame",
        "ScrollingFrame",
        "CanvasGroup",
        "TextLabel",
        "TextButton",
        "TextBox",
        "ImageLabel",
        "ImageButton",
      )

  Column(modifier = Modifier.fillMaxSize().background(StudioSurface)) {
    PropertiesSearchField(value = searchQuery, onValueChange = onSearchChange)

    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .background(StudioSurfaceVariant)
          .padding(horizontal = 10.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text =
          if (isMulti) "${selectedInstances.size} objects selected"
          else "${selected.className} - \"${selected.name}\"",
        style = MaterialTheme.typography.titleSmall,
        color = StudioBlueBright,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
    }
    HorizontalDivider(color = StudioDivider)

    Column(
      modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (matches("Data", "Name", "ClassName", "Parent", "Archivable")) {
        CollapsiblePropertySection("Data") {
          if (!isMulti && !selected.isService) {
            PropTextRow(
              label = "Name",
              value = selected.name,
              onCommit = { next ->
                val trimmed = next.trim()
                if (trimmed.isNotEmpty()) onUpdateSelected { it.copy(name = trimmed) }
              },
            )
          } else {
            PropStaticRow("Name", if (isMulti) "<multiple>" else selected.name)
          }
          PropStaticRow(
            "ClassName",
            if (isMulti && selectedInstances.map { it.className }.distinct().size > 1) "<multiple>"
            else selected.className,
          )
          PropStaticRow("Parent", if (selected.isService) "game" else parentName)
          val archivable = selected.attributes["Archivable"]?.toBooleanStrictOrNull() ?: true
          PropCheckboxRow(
            label = "Archivable",
            checked = archivable,
            onChange = { c ->
              onUpdateSelected { it.copy(attributes = it.attributes + ("Archivable" to c.toString())) }
            },
          )
        }
      }

      if ((anyBasePart || selected.className == "Team") &&
        matches("Appearance", "Color", "BrickColor", "Material", "Transparency", "Reflectance", "CastShadow")
      ) {
        CollapsiblePropertySection("Appearance") {
          val rgb = selected.color.toRgbTriple()
          PropActionRow(
            label = "Color",
            valueText = "[${rgb.first}, ${rgb.second}, ${rgb.third}]",
            swatchColor = selected.color.toComposeColor(),
            onClick = { onOpenColorPicker(selected.id) },
          )
          PropDropdownRow(
            label = "BrickColor",
            selectedLabel = selected.brickColorName,
            options = BrickColor.palette64,
            itemLabel = { "${it.name} (#${it.id})" },
            itemSwatch = { it.color3.toComposeColor() },
            onSelect = { bc ->
              onUpdateSelected { inst ->
                val attrs =
                  if (inst.className == "Team" || inst.className == "SpawnLocation") {
                    inst.attributes + ("TeamColor" to bc.name)
                  } else inst.attributes
                inst.copy(color = bc.color3, brickColorName = bc.name, attributes = attrs)
              }
            },
          )
          if (anyBasePart) {
            PropDropdownRow(
              label = "Material",
              selectedLabel = selected.material.displayName,
              options = RobloxMaterial.partMaterials,
              itemLabel = { it.displayName },
              onSelect = { mat -> onUpdateSelected { if (it.isBasePart) it.copy(material = mat) else it } },
            )
            PropTextRow(
              label = "Transparency",
              value = selected.transparency.toString(),
              onCommit = { txt ->
                txt.toFloatOrNull()?.let { f ->
                  onUpdateSelected { if (it.isBasePart) it.copy(transparency = f.coerceIn(0f, 1f)) else it }
                }
              },
            )
            PropTextRow(
              label = "Reflectance",
              value = selected.reflectance.toString(),
              onCommit = { txt ->
                txt.toFloatOrNull()?.let { f ->
                  onUpdateSelected { if (it.isBasePart) it.copy(reflectance = f.coerceIn(0f, 1f)) else it }
                }
              },
            )
            PropCheckboxRow(
              label = "CastShadow",
              checked = selected.castShadow,
              onChange = { c -> onUpdateSelected { if (it.isBasePart) it.copy(castShadow = c) else it } },
            )
          }
        }
      }

      if (anyBasePart && matches("Transform", "Position", "Size", "Orientation")) {
        CollapsiblePropertySection("Transform") {
          PropTextRow(
            label = "Position",
            value = selected.position.formatted(),
            onCommit = { txt ->
              Vector3.parse(txt)?.let { v -> onUpdateSelected { if (it.isBasePart) it.copy(position = v) else it } }
            },
          )
          PropTextRow(
            label = "Size",
            value = selected.size.formatted(),
            onCommit = { txt ->
              Vector3.parse(txt)?.let { v ->
                val safe = Vector3(v.x.coerceAtLeast(0.2f), v.y.coerceAtLeast(0.2f), v.z.coerceAtLeast(0.2f))
                onUpdateSelected { if (it.isBasePart) it.copy(size = safe) else it }
              }
            },
          )
          PropTextRow(
            label = "Orientation",
            value = selected.orientation.formatted(),
            onCommit = { txt ->
              Vector3.parse(txt)?.let { v -> onUpdateSelected { if (it.isBasePart) it.copy(orientation = v) else it } }
            },
          )
        }
      }

      if (anyBasePart && matches("Part", "Behavior", "Shape", "Anchored", "CanCollide", "Locked")) {
        CollapsiblePropertySection("Part") {
          if (selected.className == "Part") {
            PropDropdownRow(
              label = "Shape",
              selectedLabel = selected.shape.displayName,
              options = PartType.entries,
              itemLabel = { it.displayName },
              onSelect = { shape -> onUpdateSelected { if (it.className == "Part") it.copy(shape = shape) else it } },
            )
          }
          PropCheckboxRow(
            label = "Anchored",
            checked = selected.anchored,
            onChange = { c -> onUpdateSelected { if (it.isBasePart) it.copy(anchored = c) else it } },
          )
          PropCheckboxRow(
            label = "CanCollide",
            checked = selected.canCollide,
            onChange = { c -> onUpdateSelected { if (it.isBasePart) it.copy(canCollide = c) else it } },
          )
          PropCheckboxRow(
            label = "Locked",
            checked = selected.locked,
            onChange = { c -> onUpdateSelected { if (it.isBasePart) it.copy(locked = c) else it } },
          )
          if (selected.className == "UnionOperation" || selected.className == "IntersectOperation") {
            val usePartColor = selected.attributes["UsePartColor"]?.toBooleanStrictOrNull() ?: false
            PropCheckboxRow(
              label = "UsePartColor",
              checked = usePartColor,
              onChange = { c ->
                onUpdateSelected {
                  if (it.className == "UnionOperation" || it.className == "IntersectOperation") {
                    it.copy(attributes = it.attributes + ("UsePartColor" to c.toString()))
                  } else it
                }
              },
            )
            PropStaticRow("CSGSourceCount", selected.attributes["CSGSourceCount"] ?: selected.children.size.toString())
          }
        }
      }

      if (anyBasePart &&
        matches("Surface", "TopSurface", "BottomSurface", "FrontSurface", "BackSurface", "LeftSurface", "RightSurface")
      ) {
        CollapsiblePropertySection("Surface", defaultExpanded = false) {
          val faces: List<Triple<String, SurfaceType, (RobloxInstance, SurfaceType) -> RobloxInstance>> =
            listOf(
              Triple("TopSurface", selected.topSurface) { i, s -> i.copy(topSurface = s) },
              Triple("BottomSurface", selected.bottomSurface) { i, s -> i.copy(bottomSurface = s) },
              Triple("FrontSurface", selected.frontSurface) { i, s -> i.copy(frontSurface = s) },
              Triple("BackSurface", selected.backSurface) { i, s -> i.copy(backSurface = s) },
              Triple("LeftSurface", selected.leftSurface) { i, s -> i.copy(leftSurface = s) },
              Triple("RightSurface", selected.rightSurface) { i, s -> i.copy(rightSurface = s) },
            )
          faces.forEach { (faceLabel, currentSurface, updater) ->
            PropDropdownRow(
              label = faceLabel,
              selectedLabel = currentSurface.displayName,
              options = SurfaceType.selectableTypes,
              itemLabel = { it.displayName },
              onSelect = { s -> onUpdateSelected { if (it.isBasePart) updater(it, s) else it } },
            )
          }
          PropActionRow(
            label = "Quick Apply",
            valueText = "All faces picker...",
            onClick = { onOpenSurfacePicker(selected.id) },
          )
        }
      }

      if (isTeamOrSpawn && matches("Teams", "Neutral", "Duration", "AllowTeamChangeOnTouch", "TeamColor", "AutoAssignable")) {
        CollapsiblePropertySection("Teams") {
          if (selected.className == "SpawnLocation") {
            val neutral = selected.attributes["Neutral"]?.toBooleanStrictOrNull() ?: true
            val allowChange = selected.attributes["AllowTeamChangeOnTouch"]?.toBooleanStrictOrNull() ?: false
            val duration = selected.attributes["Duration"] ?: "0"
            PropCheckboxRow("Neutral", neutral) { c ->
              onUpdateSelected { it.copy(attributes = it.attributes + ("Neutral" to c.toString())) }
            }
            PropCheckboxRow("AllowTeamChangeOnTouch", allowChange) { c ->
              onUpdateSelected { it.copy(attributes = it.attributes + ("AllowTeamChangeOnTouch" to c.toString())) }
            }
            PropTextRow("Duration", duration) { txt ->
              txt.toFloatOrNull()?.let { f ->
                onUpdateSelected { it.copy(attributes = it.attributes + ("Duration" to f.coerceAtLeast(0f).toString())) }
              }
            }
          }
          if (selected.className == "Team") {
            val autoAssign = selected.attributes["AutoAssignable"]?.toBooleanStrictOrNull() ?: true
            PropCheckboxRow("AutoAssignable", autoAssign) { c ->
              onUpdateSelected { it.copy(attributes = it.attributes + ("AutoAssignable" to c.toString())) }
            }
          }
          val teamColorName = selected.attributes["TeamColor"] ?: selected.brickColorName
          PropDropdownRow(
            label = "TeamColor",
            selectedLabel = teamColorName,
            options = BrickColor.palette64,
            itemLabel = { "${it.name} (#${it.id})" },
            itemSwatch = { it.color3.toComposeColor() },
            onSelect = { bc ->
              onUpdateSelected {
                it.copy(color = bc.color3, brickColorName = bc.name, attributes = it.attributes + ("TeamColor" to bc.name))
              }
            },
          )
        }
      }

      if (isLightingClass && matches("Lighting", "Brightness", "ClockTime", "GlobalShadows", "Technology", "Range", "Angle", "Shadows")) {
        CollapsiblePropertySection("Lighting") {
          if (selected.className == "Lighting") {
            PropTextRow("Brightness", selected.attributes["Brightness"] ?: "3") { txt ->
              txt.toFloatOrNull()?.let { f -> onUpdateSelected { it.copy(attributes = it.attributes + ("Brightness" to f.coerceIn(0f, 10f).toString())) } }
            }
            PropTextRow("ClockTime", selected.attributes["ClockTime"] ?: "14.5") { txt ->
              txt.toFloatOrNull()?.let { f -> onUpdateSelected { it.copy(attributes = it.attributes + ("ClockTime" to f.coerceIn(0f, 24f).toString())) } }
            }
            val shadows = selected.attributes["GlobalShadows"]?.toBooleanStrictOrNull() ?: true
            PropCheckboxRow("GlobalShadows", shadows) { c ->
              onUpdateSelected { it.copy(attributes = it.attributes + ("GlobalShadows" to c.toString())) }
            }
            PropDropdownRow(
              label = "Technology",
              selectedLabel = selected.attributes["Technology"] ?: "ShadowMap",
              options = listOf("ShadowMap", "Future", "Voxel", "Compatibility"),
              itemLabel = { it },
              onSelect = { tech -> onUpdateSelected { it.copy(attributes = it.attributes + ("Technology" to tech)) } },
            )
          }
          selected.attributes.filterKeys {
            it !in setOf("Archivable", "Brightness", "ClockTime", "GlobalShadows", "Technology")
          }.forEach { (k, v) ->
            AttributeAutoEditorRow(k, v, onUpdateSelected)
          }
        }
      }

      if (isTextureOrDecal && matches("Texture", "Decal", "Face", "StudsPerTileU", "StudsPerTileV")) {
        CollapsiblePropertySection(selected.className) {
          PropDropdownRow(
            label = "Face",
            selectedLabel = selected.attributes["Face"] ?: "Top",
            options = NormalId.entries,
            itemLabel = { it.displayName },
            onSelect = { face -> onUpdateSelected { it.copy(attributes = it.attributes + ("Face" to face.displayName)) } },
          )
          PropTextRow("Texture", selected.attributes["Texture"] ?: "") { txt ->
            onUpdateSelected { it.copy(attributes = it.attributes + ("Texture" to txt)) }
          }
          if (selected.className == "Texture") {
            PropTextRow("StudsPerTileU", selected.attributes["StudsPerTileU"] ?: "2") { txt ->
              txt.toFloatOrNull()?.let { f -> onUpdateSelected { it.copy(attributes = it.attributes + ("StudsPerTileU" to f.coerceAtLeast(0.1f).toString())) } }
            }
            PropTextRow("StudsPerTileV", selected.attributes["StudsPerTileV"] ?: "2") { txt ->
              txt.toFloatOrNull()?.let { f -> onUpdateSelected { it.copy(attributes = it.attributes + ("StudsPerTileV" to f.coerceAtLeast(0.1f).toString())) } }
            }
          }
        }
      }

      if (isScriptClass && matches("Script", "Disabled", "RunContext", "Source")) {
        CollapsiblePropertySection("Behavior & Source") {
          Button(
            onClick = { onOpenScriptEditor(selected.id) },
            colors = ButtonDefaults.buttonColors(containerColor = StudioBluePrimary),
            shape = RoundedCornerShape(7.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp).testTag("open_script_editor_btn"),
          ) {
            Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Open Luau Script Editor", fontSize = 12.sp)
          }
          if (selected.className != "ModuleScript") {
            val disabled = selected.attributes["Disabled"]?.toBooleanStrictOrNull() ?: false
            PropCheckboxRow("Disabled", disabled) { c ->
              onUpdateSelected { it.copy(attributes = it.attributes + ("Disabled" to c.toString())) }
            }
          }
          if (selected.className == "Script") {
            PropDropdownRow(
              label = "RunContext",
              selectedLabel = selected.attributes["RunContext"] ?: "Legacy",
              options = listOf("Legacy", "Server", "Client"),
              itemLabel = { it },
              onSelect = { rc -> onUpdateSelected { it.copy(attributes = it.attributes + ("RunContext" to rc)) } },
            )
          }
          PropMultilineRow("Source", selected.attributes["Source"] ?: "-- Luau script") { code ->
            onUpdateSelected { it.copy(attributes = it.attributes + ("Source" to code)) }
          }
        }
      }

      if ((selected.className == "WeldConstraint" || selected.className == "NoCollisionConstraint") &&
        matches("Constraint", "Enabled", "Part0", "Part1")
      ) {
        CollapsiblePropertySection("Constraint") {
          val enabled = selected.attributes["Enabled"]?.toBooleanStrictOrNull() ?: true
          PropCheckboxRow("Enabled", enabled) { c ->
            onUpdateSelected { it.copy(attributes = it.attributes + ("Enabled" to c.toString())) }
          }
          PropTextRow("Part0", selected.attributes["Part0"] ?: "") { txt ->
            onUpdateSelected { it.copy(attributes = it.attributes + ("Part0" to txt) - "Part0Id") }
          }
          PropTextRow("Part1", selected.attributes["Part1"] ?: "") { txt ->
            onUpdateSelected { it.copy(attributes = it.attributes + ("Part1" to txt) - "Part1Id") }
          }
        }
      }

      if (isUiClass && matches("UI", "Text", "Layout", "Visible", "Enabled", "Size", "Position", "Font")) {
        CollapsiblePropertySection("UI & Layout") {
          selected.attributes.filterKeys { it != "Archivable" }.forEach { (k, v) ->
            when (k) {
              "Font" -> {
                PropDropdownRow(
                  label = "Font",
                  selectedLabel = v,
                  options = listOf("SourceSans", "SourceSansBold", "GothamMedium", "GothamBold", "Roboto", "RobotoMono", "Nunito", "FredokaOne", "Code"),
                  itemLabel = { it },
                  onSelect = { f -> onUpdateSelected { it.copy(attributes = it.attributes + ("Font" to f)) } },
                )
              }
              "TextXAlignment" -> {
                PropDropdownRow(
                  label = "TextXAlignment",
                  selectedLabel = v,
                  options = listOf("Left", "Center", "Right"),
                  itemLabel = { it },
                  onSelect = { x -> onUpdateSelected { it.copy(attributes = it.attributes + ("TextXAlignment" to x)) } },
                )
              }
              "TextYAlignment" -> {
                PropDropdownRow(
                  label = "TextYAlignment",
                  selectedLabel = v,
                  options = listOf("Top", "Center", "Bottom"),
                  itemLabel = { it },
                  onSelect = { y -> onUpdateSelected { it.copy(attributes = it.attributes + ("TextYAlignment" to y)) } },
                )
              }
              "ScrollingDirection" -> {
                PropDropdownRow(
                  label = "ScrollingDirection",
                  selectedLabel = v,
                  options = listOf("X", "Y", "XY"),
                  itemLabel = { it },
                  onSelect = { d -> onUpdateSelected { it.copy(attributes = it.attributes + ("ScrollingDirection" to d)) } },
                )
              }
              "ApplyStrokeMode" -> {
                PropDropdownRow(
                  label = "ApplyStrokeMode",
                  selectedLabel = v,
                  options = listOf("Contextual", "Border"),
                  itemLabel = { it },
                  onSelect = { m -> onUpdateSelected { it.copy(attributes = it.attributes + ("ApplyStrokeMode" to m)) } },
                )
              }
              else -> AttributeAutoEditorRow(k, v, onUpdateSelected)
            }
          }
        }
      }

      val isConstraintClass =
        selected.className == "WeldConstraint" || selected.className == "NoCollisionConstraint"
      val handledKeys =
        setOf(
          "Archivable",
          "TeamColor",
          "Neutral",
          "Duration",
          "AllowTeamChangeOnTouch",
          "AutoAssignable",
          "Brightness",
          "ClockTime",
          "GlobalShadows",
          "Technology",
          "Face",
          "Texture",
          "StudsPerTileU",
          "StudsPerTileV",
          "Disabled",
          "RunContext",
          "Source",
          "CsgFragments",
          "CSGSourceCount",
          "UsePartColor",
          "OriginalClassName",
          "OriginalTransparency",
          "OriginalColor",
          "Part0Id",
          "Part1Id",
        )
      val extraAttrs =
        if (isUiClass || isLightingClass || isConstraintClass) emptyMap()
        else selected.attributes.filterKeys { it !in handledKeys && (q.isEmpty() || it.contains(q, true)) }
      if (extraAttrs.isNotEmpty() && matches("Attributes", *extraAttrs.keys.toTypedArray())) {
        CollapsiblePropertySection("Properties & Attributes") {
          extraAttrs.forEach { (k, v) -> AttributeAutoEditorRow(k, v, onUpdateSelected) }
        }
      }
    }
  }
}

@Composable
private fun AttributeAutoEditorRow(
  key: String,
  value: String,
  onUpdateSelected: ((RobloxInstance) -> RobloxInstance) -> Unit,
) {
  val boolVal = value.toBooleanStrictOrNull()
  if (boolVal != null) {
    PropCheckboxRow(key, boolVal) { c ->
      onUpdateSelected { it.copy(attributes = it.attributes + (key to c.toString())) }
    }
  } else {
    PropTextRow(key, value) { next ->
      onUpdateSelected { it.copy(attributes = it.attributes + (key to next)) }
    }
  }
}

@Composable
private fun PropertiesSearchField(value: String, onValueChange: (String) -> Unit) {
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
      modifier = Modifier.fillMaxWidth().testTag("properties_search"),
      decorationBox = { inner ->
        if (value.isEmpty()) Text("Filter properties...", color = StudioTextMuted, fontSize = 12.sp)
        inner()
      },
    )
  }
}

@Composable
private fun CollapsiblePropertySection(
  title: String,
  defaultExpanded: Boolean = true,
  content: @Composable () -> Unit,
) {
  var expanded by remember(title) { mutableStateOf(defaultExpanded) }
  Surface(
    color = StudioSurfaceVariant,
    shape = RoundedCornerShape(8.dp),
    modifier = Modifier.fillMaxWidth().border(0.5.dp, StudioDivider, RoundedCornerShape(8.dp)),
  ) {
    Column(modifier = Modifier.padding(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = if (expanded) Icons.Default.ExpandMore else Icons.AutoMirrored.Filled.KeyboardArrowRight,
          contentDescription = title,
          tint = StudioTextSecondary,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(title, style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
      }
      AnimatedVisibility(visible = expanded) {
        Column(modifier = Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
          HorizontalDivider(color = StudioDivider)
          content()
        }
      }
    }
  }
}

@Composable
private fun PropStaticRow(label: String, value: String) {
  Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
    Text(value, style = MaterialTheme.typography.bodySmall, color = StudioTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

@Composable
private fun PropTextRow(label: String, value: String, onCommit: (String) -> Unit) {
  var editing by remember(label, value) { mutableStateOf(value) }
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(0.44f))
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
          .weight(0.56f)
          .clip(RoundedCornerShape(4.dp))
          .background(StudioBackground)
          .border(0.5.dp, StudioPanelBorder, RoundedCornerShape(4.dp))
          .padding(horizontal = 6.dp, vertical = 4.dp),
    )
  }
}

@Composable
private fun PropMultilineRow(label: String, value: String, onCommit: (String) -> Unit) {
  var editing by remember(label, value) { mutableStateOf(value) }
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
    BasicTextField(
      value = editing,
      onValueChange = {
        editing = it
        onCommit(it)
      },
      textStyle = TextStyle(color = StudioTextPrimary, fontSize = 11.sp, fontFamily = JetBrainsMono),
      cursorBrush = SolidColor(StudioBluePrimary),
      modifier =
        Modifier
          .fillMaxWidth()
          .heightIn(min = 68.dp, max = 140.dp)
          .clip(RoundedCornerShape(4.dp))
          .background(StudioBackground)
          .border(0.5.dp, StudioPanelBorder, RoundedCornerShape(4.dp))
          .padding(6.dp),
    )
  }
}

@Composable
private fun PropCheckboxRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 1.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Checkbox(
      checked = checked,
      onCheckedChange = onChange,
      colors = CheckboxDefaults.colors(checkedColor = StudioBluePrimary, uncheckedColor = StudioTextMuted),
      modifier = Modifier.size(22.dp),
    )
  }
}

@Composable
private fun PropActionRow(label: String, valueText: String, swatchColor: Color? = null, onClick: () -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 3.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (swatchColor != null) {
        Box(
          modifier =
            Modifier
              .size(15.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(swatchColor)
              .border(1.dp, StudioPanelBorder, RoundedCornerShape(4.dp))
        )
        Spacer(modifier = Modifier.width(6.dp))
      }
      Text(valueText, style = MaterialTheme.typography.bodySmall, color = StudioBlueBright)
    }
  }
}

@Composable
private fun <T> PropDropdownRow(
  label: String,
  selectedLabel: String,
  options: List<T>,
  itemLabel: (T) -> String,
  itemSwatch: ((T) -> Color)? = null,
  onSelect: (T) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  Box {
    Row(
      modifier = Modifier.fillMaxWidth().clickable { expanded = true }.padding(vertical = 3.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(label, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary, modifier = Modifier.weight(0.45f))
      Text(
        text = selectedLabel,
        style = MaterialTheme.typography.bodySmall,
        color = StudioBlueBright,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(0.55f),
      )
    }
    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      modifier = Modifier.heightIn(max = 320.dp),
    ) {
      options.forEach { option ->
        DropdownMenuItem(
          leadingIcon =
            itemSwatch?.let { sw ->
              {
                Box(
                  modifier =
                    Modifier
                      .size(14.dp)
                      .clip(RoundedCornerShape(3.dp))
                      .background(sw(option))
                      .border(0.5.dp, StudioPanelBorder, RoundedCornerShape(3.dp))
                )
              }
            },
          text = { Text(itemLabel(option)) },
          onClick = {
            expanded = false
            onSelect(option)
          },
        )
      }
    }
  }
}
