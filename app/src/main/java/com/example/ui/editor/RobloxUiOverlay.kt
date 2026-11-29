package com.example.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.engine.Color3
import com.example.engine.DataModelTreeOps
import com.example.engine.RobloxInstance
import com.example.ui.theme.StudioBlueBright
import com.example.ui.theme.StudioBluePrimary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val RENDERABLE_GUI_CLASSES =
  setOf(
    "Frame",
    "ScrollingFrame",
    "CanvasGroup",
    "TextLabel",
    "TextButton",
    "TextBox",
    "ImageLabel",
    "ImageButton",
  )

data class UDim2Parsed(
  val xScale: Float,
  val xOffset: Float,
  val yScale: Float,
  val yOffset: Float,
)

data class GuiLayoutRect(
  val leftDp: Float,
  val topDp: Float,
  val widthDp: Float,
  val heightDp: Float,
)

fun computeUdim2LayoutRect(
  sizeRaw: String?,
  posRaw: String?,
  anchorRaw: String?,
  parentWidthDp: Float,
  parentHeightDp: Float,
  forcedWidthDp: Float? = null,
  forcedHeightDp: Float? = null,
): GuiLayoutRect {
  val sizeUdim = parseUdim2(sizeRaw, UDim2Parsed(0f, 160f, 0f, 80f))
  val posUdim = parseUdim2(posRaw, UDim2Parsed(0f, 0f, 0f, 0f))
  val (anchorX, anchorY) = parseVec2(anchorRaw, 0f, 0f)
  val widthDpVal = forcedWidthDp ?: max(18f, sizeUdim.xScale * parentWidthDp + sizeUdim.xOffset)
  val heightDpVal = forcedHeightDp ?: max(18f, sizeUdim.yScale * parentHeightDp + sizeUdim.yOffset)
  val leftDpVal = posUdim.xScale * parentWidthDp + posUdim.xOffset - anchorX * widthDpVal
  val topDpVal = posUdim.yScale * parentHeightDp + posUdim.yOffset - anchorY * heightDpVal
  return GuiLayoutRect(
    leftDp = leftDpVal,
    topDp = topDpVal,
    widthDp = widthDpVal,
    heightDp = heightDpVal,
  )
}

@Composable
fun RobloxUiOverlay(
  services: List<RobloxInstance>,
  selectedIds: Set<String>,
  isPlaytesting: Boolean,
  onSelectGui: (String) -> Unit,
  onBeginGuiTransform: () -> Unit,
  onUpdateGuiInstance: (RobloxInstance) -> Unit,
  onCommitGuiTransform: (String) -> Unit,
  onPlaytestButtonClick: (RobloxInstance) -> Unit,
  modifier: Modifier = Modifier,
) {
  val guiContainer =
    remember(services, isPlaytesting) {
      val starterGui = DataModelTreeOps.findService(services, "StarterGui")
      if (isPlaytesting) {
        val players = DataModelTreeOps.findService(services, "Players")
        val player = players?.children?.firstOrNull { it.className == "Player" }
        val playerGui = player?.children?.firstOrNull { it.className == "PlayerGui" }
        val playerScreens = playerGui?.children?.filter { it.className == "ScreenGui" }.orEmpty()
        if (playerScreens.isNotEmpty()) playerGui else starterGui
      } else {
        starterGui
      }
    }
  val activeScreens =
    remember(guiContainer) {
      guiContainer?.children
        ?.filter {
          it.className == "ScreenGui" &&
            (it.attributes["Enabled"]?.toBooleanStrictOrNull() ?: true)
        }
        ?.sortedBy { it.attributes["DisplayOrder"]?.toIntOrNull() ?: 0 }
        .orEmpty()
    }
  if (activeScreens.isEmpty()) return

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val rootWidthDp = maxWidth
    val rootHeightDp = maxHeight
    activeScreens.forEach { screenGui ->
      val guiChildren =
        screenGui.children
          .filter { it.className in RENDERABLE_GUI_CLASSES }
          .sortedBy { it.attributes["ZIndex"]?.toIntOrNull() ?: 1 }
      Box(modifier = Modifier.fillMaxSize()) {
        guiChildren.forEach { child ->
          RenderGuiNode(
            node = child,
            parentWidthDp = rootWidthDp,
            parentHeightDp = rootHeightDp,
            selectedIds = selectedIds,
            isPlaytesting = isPlaytesting,
            onSelectGui = onSelectGui,
            onBeginGuiTransform = onBeginGuiTransform,
            onUpdateGuiInstance = onUpdateGuiInstance,
            onCommitGuiTransform = onCommitGuiTransform,
            onPlaytestButtonClick = onPlaytestButtonClick,
          )
        }
      }
    }
  }
}

@Composable
fun RenderGuiTreeContainer(
  rootNode: RobloxInstance,
  onButtonClick: (RobloxInstance) -> Unit,
  onTextChange: (RobloxInstance, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val wDp = maxWidth
    val hDp = maxHeight
    val children =
      rootNode.children
        .filter { it.className in RENDERABLE_GUI_CLASSES }
        .sortedBy { it.attributes["ZIndex"]?.toIntOrNull() ?: 1 }
    val listLayout = rootNode.children.firstOrNull { it.className == "UIListLayout" }
    val gridLayout = rootNode.children.firstOrNull { it.className == "UIGridLayout" }
    RenderGuiChildrenWithLayout(
      children = children,
      listLayout = listLayout,
      gridLayout = gridLayout,
      parentWidthDp = wDp,
      parentHeightDp = hDp,
      selectedIds = emptySet(),
      isPlaytesting = true,
      isLayoutChild = listLayout != null || gridLayout != null,
      onSelectGui = {},
      onBeginGuiTransform = {},
      onUpdateGuiInstance = { updated ->
        val txt = updated.attributes["Text"] ?: ""
        onTextChange(updated, txt)
      },
      onCommitGuiTransform = {},
      onPlaytestButtonClick = onButtonClick,
    )
  }
}

@Composable
private fun RenderGuiChildrenWithLayout(
  children: List<RobloxInstance>,
  listLayout: RobloxInstance?,
  gridLayout: RobloxInstance?,
  parentWidthDp: Dp,
  parentHeightDp: Dp,
  selectedIds: Set<String>,
  isPlaytesting: Boolean,
  isLayoutChild: Boolean,
  onSelectGui: (String) -> Unit,
  onBeginGuiTransform: () -> Unit,
  onUpdateGuiInstance: (RobloxInstance) -> Unit,
  onCommitGuiTransform: (String) -> Unit,
  onPlaytestButtonClick: (RobloxInstance) -> Unit,
) {
  val ordered =
    remember(children, listLayout, gridLayout) {
      val sortMode = (listLayout ?: gridLayout)?.attributes?.get("SortOrder") ?: "LayoutOrder"
      when {
        sortMode.equals("Name", true) -> children.sortedBy { it.name.lowercase() }
        sortMode.equals("LayoutOrder", true) -> children.sortedBy { it.attributes["LayoutOrder"]?.toIntOrNull() ?: 0 }
        else -> children
      }
    }

  if (listLayout != null) {
    val fillDir = listLayout.attributes["FillDirection"] ?: "Vertical"
    val (_, padPx) = parseUdim(listLayout.attributes["Padding"], 0f, 6f)
    val padDp = max(0f, padPx).dp
    val hAlignStr = (listLayout.attributes["HorizontalAlignment"] ?: "Left").lowercase()
    val vAlignStr = (listLayout.attributes["VerticalAlignment"] ?: "Top").lowercase()

    if (fillDir.equals("Horizontal", true)) {
      val vAlign = when (vAlignStr) {
        "center" -> Alignment.CenterVertically
        "bottom" -> Alignment.Bottom
        else -> Alignment.Top
      }
      val hArr = when (hAlignStr) {
        "center" -> Arrangement.spacedBy(padDp, Alignment.CenterHorizontally)
        "right" -> Arrangement.spacedBy(padDp, Alignment.End)
        else -> Arrangement.spacedBy(padDp, Alignment.Start)
      }
      Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = hArr,
        verticalAlignment = vAlign,
      ) {
        ordered.forEach { child ->
          RenderGuiNode(
            node = child,
            parentWidthDp = parentWidthDp,
            parentHeightDp = parentHeightDp,
            selectedIds = selectedIds,
            isPlaytesting = isPlaytesting,
            useFlowLayout = true,
            onSelectGui = onSelectGui,
            onBeginGuiTransform = onBeginGuiTransform,
            onUpdateGuiInstance = onUpdateGuiInstance,
            onCommitGuiTransform = onCommitGuiTransform,
            onPlaytestButtonClick = onPlaytestButtonClick,
          )
        }
      }
    } else {
      val hAlign = when (hAlignStr) {
        "center" -> Alignment.CenterHorizontally
        "right" -> Alignment.End
        else -> Alignment.Start
      }
      val vArr = when (vAlignStr) {
        "center" -> Arrangement.spacedBy(padDp, Alignment.CenterVertically)
        "bottom" -> Arrangement.spacedBy(padDp, Alignment.Bottom)
        else -> Arrangement.spacedBy(padDp, Alignment.Top)
      }
      Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = vArr,
        horizontalAlignment = hAlign,
      ) {
        ordered.forEach { child ->
          RenderGuiNode(
            node = child,
            parentWidthDp = parentWidthDp,
            parentHeightDp = parentHeightDp,
            selectedIds = selectedIds,
            isPlaytesting = isPlaytesting,
            useFlowLayout = true,
            onSelectGui = onSelectGui,
            onBeginGuiTransform = onBeginGuiTransform,
            onUpdateGuiInstance = onUpdateGuiInstance,
            onCommitGuiTransform = onCommitGuiTransform,
            onPlaytestButtonClick = onPlaytestButtonClick,
          )
        }
      }
    }
  } else if (gridLayout != null) {
    val cellSize = parseUdim2(gridLayout.attributes["CellSize"], UDim2Parsed(0f, 90f, 0f, 64f))
    val cellPad = parseUdim2(gridLayout.attributes["CellPadding"], UDim2Parsed(0f, 6f, 0f, 6f))
    val cellW = max(24f, cellSize.xScale * parentWidthDp.value + cellSize.xOffset)
    val cellH = max(24f, cellSize.yScale * parentHeightDp.value + cellSize.yOffset)
    val gapX = max(2f, cellPad.xOffset.toFloat())
    val gapY = max(2f, cellPad.yOffset.toFloat())
    val cols = max(1, ((parentWidthDp.value + gapX) / (cellW + gapX)).toInt())
    Column(
      modifier = Modifier.fillMaxSize(),
      verticalArrangement = Arrangement.spacedBy(gapY.dp),
    ) {
      ordered.chunked(cols).forEach { rowItems ->
        Row(horizontalArrangement = Arrangement.spacedBy(gapX.dp)) {
          rowItems.forEach { child ->
            Box(modifier = Modifier.size(cellW.dp, cellH.dp)) {
              RenderGuiNode(
                node = child,
                parentWidthDp = cellW.dp,
                parentHeightDp = cellH.dp,
                selectedIds = selectedIds,
                isPlaytesting = isPlaytesting,
                useFlowLayout = true,
                forcedWidthDp = cellW.dp,
                forcedHeightDp = cellH.dp,
                onSelectGui = onSelectGui,
                onBeginGuiTransform = onBeginGuiTransform,
                onUpdateGuiInstance = onUpdateGuiInstance,
                onCommitGuiTransform = onCommitGuiTransform,
                onPlaytestButtonClick = onPlaytestButtonClick,
              )
            }
          }
        }
      }
    }
  } else {
    Box(modifier = Modifier.fillMaxSize()) {
      ordered.forEach { child ->
        RenderGuiNode(
          node = child,
          parentWidthDp = parentWidthDp,
          parentHeightDp = parentHeightDp,
          selectedIds = selectedIds,
          isPlaytesting = isPlaytesting,
          useFlowLayout = isLayoutChild,
          onSelectGui = onSelectGui,
          onBeginGuiTransform = onBeginGuiTransform,
          onUpdateGuiInstance = onUpdateGuiInstance,
          onCommitGuiTransform = onCommitGuiTransform,
          onPlaytestButtonClick = onPlaytestButtonClick,
        )
      }
    }
  }
}

@Composable
private fun RenderGuiNode(
  node: RobloxInstance,
  parentWidthDp: Dp,
  parentHeightDp: Dp,
  selectedIds: Set<String>,
  isPlaytesting: Boolean,
  useFlowLayout: Boolean = false,
  forcedWidthDp: Dp? = null,
  forcedHeightDp: Dp? = null,
  onSelectGui: (String) -> Unit,
  onBeginGuiTransform: () -> Unit,
  onUpdateGuiInstance: (RobloxInstance) -> Unit,
  onCommitGuiTransform: (String) -> Unit,
  onPlaytestButtonClick: (RobloxInstance) -> Unit,
) {
  val visible = node.attributes["Visible"]?.toBooleanStrictOrNull() ?: true
  if (!visible) return

  val density = LocalDensity.current
  val rect =
    computeUdim2LayoutRect(
      sizeRaw = node.attributes["Size"],
      posRaw = node.attributes["Position"],
      anchorRaw = node.attributes["AnchorPoint"],
      parentWidthDp = parentWidthDp.value,
      parentHeightDp = parentHeightDp.value,
      forcedWidthDp = forcedWidthDp?.value,
      forcedHeightDp = forcedHeightDp?.value,
    )
  val widthDpVal = rect.widthDp
  val heightDpVal = rect.heightDp
  val leftDpVal = rect.leftDp
  val topDpVal = rect.topDp

  val isSelected = node.id in selectedIds
  val bgColor = parseRgbColor(node.attributes["BackgroundColor3"], Color.White)
  val bgTransp = (node.attributes["BackgroundTransparency"]?.toFloatOrNull() ?: 0f).coerceIn(0f, 1f)
  val clips = node.attributes["ClipsDescendants"]?.toBooleanStrictOrNull() ?: false

  // Modifier children
  val uiCorner = node.children.firstOrNull { it.className == "UICorner" }
  val uiStroke = node.children.firstOrNull { it.className == "UIStroke" && (it.attributes["Enabled"]?.toBooleanStrictOrNull() ?: true) }
  val uiGradient = node.children.firstOrNull { it.className == "UIGradient" && (it.attributes["Enabled"]?.toBooleanStrictOrNull() ?: true) }
  val uiPadding = node.children.firstOrNull { it.className == "UIPadding" }

  val cornerRadiusDp =
    uiCorner?.let { corner ->
      val (cScale, cOff) = parseUdim(corner.attributes["CornerRadius"], 0f, 8f)
      max(0f, cScale * min(widthDpVal, heightDpVal) + cOff)
    } ?: 0f
  val shape: Shape = if (cornerRadiusDp > 0.5f) RoundedCornerShape(cornerRadiusDp.dp) else RectangleShape

  val strokeThickness = uiStroke?.attributes?.get("Thickness")?.toFloatOrNull()?.coerceAtLeast(0f) ?: 0f
  val strokeTransp = uiStroke?.attributes?.get("Transparency")?.toFloatOrNull()?.coerceIn(0f, 1f) ?: 0f
  val strokeColor = uiStroke?.let { parseRgbColor(it.attributes["Color"], Color.Black).copy(alpha = 1f - strokeTransp) }

  val padTopDp = uiPadding?.let { val (s, o) = parseUdim(it.attributes["PaddingTop"], 0f, 0f); s * heightDpVal + o } ?: 0f
  val padBotDp = uiPadding?.let { val (s, o) = parseUdim(it.attributes["PaddingBottom"], 0f, 0f); s * heightDpVal + o } ?: 0f
  val padLeftDp = uiPadding?.let { val (s, o) = parseUdim(it.attributes["PaddingLeft"], 0f, 0f); s * widthDpVal + o } ?: 0f
  val padRightDp = uiPadding?.let { val (s, o) = parseUdim(it.attributes["PaddingRight"], 0f, 0f); s * widthDpVal + o } ?: 0f

  val groupAlpha =
    if (node.className == "CanvasGroup") {
      (1f - (node.attributes["GroupTransparency"]?.toFloatOrNull() ?: 0f)).coerceIn(0f, 1f)
    } else 1f

  val bgModifier =
    if (uiGradient != null) {
      val (c1, c2) = parseGradientColors(uiGradient.attributes["Color"], bgColor)
      val rotDeg = uiGradient.attributes["Rotation"]?.toFloatOrNull() ?: 0f
      val rad = rotDeg * (PI.toFloat() / 180f)
      val alpha = 1f - bgTransp
      val dx = cos(rad) * 200f
      val dy = sin(rad) * 200f
      Modifier.background(
        brush =
          Brush.linearGradient(
            colors = listOf(c1.copy(alpha = alpha), c2.copy(alpha = alpha)),
            start = Offset(100f - dx, 100f - dy),
            end = Offset(100f + dx, 100f + dy),
          ),
        shape = shape,
      )
    } else {
      Modifier.background(bgColor.copy(alpha = 1f - bgTransp), shape)
    }

  val currentNode by rememberUpdatedState(node)
  var dragStartNode by remember { mutableStateOf<RobloxInstance?>(null) }
  var accumDxDp by remember { mutableFloatStateOf(0f) }
  var accumDyDp by remember { mutableFloatStateOf(0f) }

  val baseInteractionMod =
    if (!isPlaytesting) {
      Modifier
        .clickable { onSelectGui(currentNode.id) }
        .pointerInput(currentNode.id) {
          detectDragGestures(
            onDragStart = {
              onSelectGui(currentNode.id)
              dragStartNode = currentNode
              accumDxDp = 0f
              accumDyDp = 0f
              onBeginGuiTransform()
            },
            onDrag = { change, dragAmount ->
              change.consume()
              val orig = dragStartNode ?: return@detectDragGestures
              accumDxDp += dragAmount.x / density.density
              accumDyDp += dragAmount.y / density.density
              val origPos = parseUdim2(orig.attributes["Position"], UDim2Parsed(0f, 0f, 0f, 0f))
              val updatedPos =
                formatUdim2(
                  origPos.xScale,
                  (origPos.xOffset + accumDxDp).roundToInt().toFloat(),
                  origPos.yScale,
                  (origPos.yOffset + accumDyDp).roundToInt().toFloat(),
                )
              onUpdateGuiInstance(orig.copy(attributes = orig.attributes + ("Position" to updatedPos)))
            },
            onDragEnd = {
              dragStartNode = null
              onCommitGuiTransform("Moved ${currentNode.name}")
            },
            onDragCancel = {
              dragStartNode = null
              onCommitGuiTransform("Moved ${currentNode.name}")
            },
          )
        }
    } else if (node.className == "TextButton" || node.className == "ImageButton") {
      Modifier.clickable { onPlaytestButtonClick(currentNode) }
    } else {
      Modifier
    }

  val positionMod =
    if (useFlowLayout) Modifier
    else Modifier.offset(x = leftDpVal.dp, y = topDpVal.dp)

  Box(
    modifier =
      positionMod
        .size(width = widthDpVal.dp, height = heightDpVal.dp)
        .graphicsLayer { alpha = groupAlpha }
        .then(if (clips || node.className == "CanvasGroup") Modifier.clip(shape) else Modifier.clipToBounds())
        .then(bgModifier)
        .then(
          if (strokeColor != null && strokeThickness > 0f) {
            Modifier.border(strokeThickness.dp, strokeColor, shape)
          } else {
            Modifier
          }
        )
        .then(
          if (isSelected && !isPlaytesting) {
            Modifier.border(2.dp, StudioBlueBright, shape)
          } else {
            Modifier
          }
        )
        .then(baseInteractionMod)
        .testTag("gui_node_${node.name.lowercase()}"),
  ) {
    // Inner content with UIPadding applied
    val innerWidthDp = max(8f, widthDpVal - padLeftDp - padRightDp).dp
    val innerHeightDp = max(8f, heightDpVal - padTopDp - padBotDp).dp

    val contentBoxMod =
      Modifier
        .fillMaxSize()
        .padding(
          start = max(0f, padLeftDp).dp,
          top = max(0f, padTopDp).dp,
          end = max(0f, padRightDp).dp,
          bottom = max(0f, padBotDp).dp,
        )

    when (node.className) {
      "TextLabel", "TextButton" -> {
        RenderGuiText(node = node, modifier = contentBoxMod)
      }

      "TextBox" -> {
        val textColor = parseRgbColor(node.attributes["TextColor3"], Color.Black)
        val textSizeSp = (node.attributes["TextSize"]?.toFloatOrNull() ?: 14f).coerceIn(8f, 64f).sp
        val fontFamily = robloxFontFamily(node.attributes["Font"])
        val fontWeight = robloxFontWeight(node.attributes["Font"])
        val txt = node.attributes["Text"] ?: ""
        val placeholder = node.attributes["PlaceholderText"] ?: "Enter text..."

        Box(modifier = contentBoxMod.padding(horizontal = 6.dp), contentAlignment = textBoxAlignment(node)) {
          if (isPlaytesting) {
            var liveInput by remember(node.id, txt) { mutableStateOf(txt) }
            BasicTextField(
              value = liveInput,
              onValueChange = { next ->
                liveInput = next
                onUpdateGuiInstance(currentNode.copy(attributes = currentNode.attributes + ("Text" to next)))
              },
              textStyle = TextStyle(color = textColor, fontSize = textSizeSp, fontFamily = fontFamily, fontWeight = fontWeight),
              cursorBrush = SolidColor(StudioBluePrimary),
              singleLine = true,
              decorationBox = { inner ->
                if (liveInput.isEmpty()) {
                  Text(placeholder, color = textColor.copy(alpha = 0.45f), fontSize = textSizeSp, fontFamily = fontFamily)
                }
                inner()
              },
            )
          } else {
            Text(
              text = txt.ifEmpty { placeholder },
              color = if (txt.isEmpty()) textColor.copy(alpha = 0.45f) else textColor,
              fontSize = textSizeSp,
              fontFamily = fontFamily,
              fontWeight = fontWeight,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      "ImageLabel", "ImageButton" -> {
        val imageUrl = node.attributes["Image"].orEmpty()
        val imgColor = parseRgbColor(node.attributes["ImageColor3"], Color.White)
        val imgAlpha = (1f - (node.attributes["ImageTransparency"]?.toFloatOrNull() ?: 0f)).coerceIn(0f, 1f)
        Box(modifier = contentBoxMod.graphicsLayer { alpha = imgAlpha }, contentAlignment = Alignment.Center) {
          if (imageUrl.startsWith("http://") || imageUrl.startsWith("https://")) {
            AsyncImage(
              model = imageUrl,
              contentDescription = node.name,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            Box(
              modifier = Modifier.fillMaxSize().background(imgColor.copy(alpha = 0.14f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Default.Image,
                contentDescription = node.name,
                tint = if (imgColor == Color.White) Color(0xFF64748B) else imgColor,
                modifier = Modifier.size(min(widthDpVal, heightDpVal).dp * 0.48f),
              )
            }
          }
        }
      }

      "ScrollingFrame" -> {
        val dir = node.attributes["ScrollingDirection"] ?: "Y"
        val canvasSize = parseUdim2(node.attributes["CanvasSize"], UDim2Parsed(0f, 0f, 2f, 0f))
        val canvasW = max(innerWidthDp.value, canvasSize.xScale * widthDpVal + canvasSize.xOffset).dp
        val canvasH = max(innerHeightDp.value, canvasSize.yScale * heightDpVal + canvasSize.yOffset).dp
        val vScroll = rememberScrollState()
        val hScroll = rememberScrollState()
        val scrollMod =
          when {
            dir.equals("X", true) -> contentBoxMod.horizontalScroll(hScroll)
            dir.equals("XY", true) -> contentBoxMod.verticalScroll(vScroll).horizontalScroll(hScroll)
            else -> contentBoxMod.verticalScroll(vScroll)
          }
        val childListLayout = node.children.firstOrNull { it.className == "UIListLayout" }
        val childGridLayout = node.children.firstOrNull { it.className == "UIGridLayout" }
        val scrollChildren =
          node.children
            .filter { it.className in RENDERABLE_GUI_CLASSES }
            .sortedBy { it.attributes["ZIndex"]?.toIntOrNull() ?: 1 }
        Box(modifier = scrollMod) {
          Box(modifier = Modifier.width(canvasW).then(if (childListLayout == null && childGridLayout == null) Modifier.height(canvasH) else Modifier)) {
            RenderGuiChildrenWithLayout(
              children = scrollChildren,
              listLayout = childListLayout,
              gridLayout = childGridLayout,
              parentWidthDp = canvasW,
              parentHeightDp = canvasH,
              selectedIds = selectedIds,
              isPlaytesting = isPlaytesting,
              isLayoutChild = childListLayout != null || childGridLayout != null,
              onSelectGui = onSelectGui,
              onBeginGuiTransform = onBeginGuiTransform,
              onUpdateGuiInstance = onUpdateGuiInstance,
              onCommitGuiTransform = onCommitGuiTransform,
              onPlaytestButtonClick = onPlaytestButtonClick,
            )
          }
        }
      }
    }

    // Render child GuiObjects for non-ScrollingFrame containers
    if (node.className != "ScrollingFrame") {
      val childListLayout = node.children.firstOrNull { it.className == "UIListLayout" }
      val childGridLayout = node.children.firstOrNull { it.className == "UIGridLayout" }
      val childGuis =
        node.children
          .filter { it.className in RENDERABLE_GUI_CLASSES }
          .sortedBy { it.attributes["ZIndex"]?.toIntOrNull() ?: 1 }
      Box(modifier = contentBoxMod) {
        RenderGuiChildrenWithLayout(
          children = childGuis,
          listLayout = childListLayout,
          gridLayout = childGridLayout,
          parentWidthDp = innerWidthDp,
          parentHeightDp = innerHeightDp,
          selectedIds = selectedIds,
          isPlaytesting = isPlaytesting,
          isLayoutChild = childListLayout != null || childGridLayout != null,
          onSelectGui = onSelectGui,
          onBeginGuiTransform = onBeginGuiTransform,
          onUpdateGuiInstance = onUpdateGuiInstance,
          onCommitGuiTransform = onCommitGuiTransform,
          onPlaytestButtonClick = onPlaytestButtonClick,
        )
      }
    }

    // Edit-mode 2D resize handle on bottom-right corner when selected
    if (isSelected && !isPlaytesting) {
      var resizeStart by remember { mutableStateOf<RobloxInstance?>(null) }
      var resDx by remember { mutableFloatStateOf(0f) }
      var resDy by remember { mutableFloatStateOf(0f) }
      Box(
        modifier =
          Modifier
            .align(Alignment.BottomEnd)
            .size(18.dp)
            .clip(CircleShape)
            .background(StudioBlueBright)
            .border(1.5.dp, Color.White, CircleShape)
            .pointerInput(currentNode.id) {
              detectDragGestures(
                onDragStart = {
                  resizeStart = currentNode
                  resDx = 0f
                  resDy = 0f
                  onBeginGuiTransform()
                },
                onDrag = { change, dragAmount ->
                  change.consume()
                  val orig = resizeStart ?: return@detectDragGestures
                  resDx += dragAmount.x / density.density
                  resDy += dragAmount.y / density.density
                  val origSz = parseUdim2(orig.attributes["Size"], UDim2Parsed(0f, 160f, 0f, 80f))
                  val nextOffX = max(24f - origSz.xScale * parentWidthDp.value, origSz.xOffset + resDx)
                  val nextOffY = max(24f - origSz.yScale * parentHeightDp.value, origSz.yOffset + resDy)
                  val formatted =
                    formatUdim2(
                      origSz.xScale,
                      nextOffX.roundToInt().toFloat(),
                      origSz.yScale,
                      nextOffY.roundToInt().toFloat(),
                    )
                  onUpdateGuiInstance(orig.copy(attributes = orig.attributes + ("Size" to formatted)))
                },
                onDragEnd = {
                  resizeStart = null
                  onCommitGuiTransform("Resized ${currentNode.name}")
                },
                onDragCancel = {
                  resizeStart = null
                  onCommitGuiTransform("Resized ${currentNode.name}")
                },
              )
            },
      )
    }
  }
}

@Composable
private fun RenderGuiText(
  node: RobloxInstance,
  modifier: Modifier = Modifier,
) {
  val textColor = parseRgbColor(node.attributes["TextColor3"], Color.Black)
  val textTransp = (node.attributes["TextTransparency"]?.toFloatOrNull() ?: 0f).coerceIn(0f, 1f)
  val textSizeSp = (node.attributes["TextSize"]?.toFloatOrNull() ?: 16f).coerceIn(8f, 72f).sp
  val fontFamily = robloxFontFamily(node.attributes["Font"])
  val fontWeight = robloxFontWeight(node.attributes["Font"])
  val txt = node.attributes["Text"] ?: node.name
  val xAlign = node.attributes["TextXAlignment"] ?: "Center"
  val yAlign = node.attributes["TextYAlignment"] ?: "Center"

  val boxAlign = textBoxAlignment(node)
  val textAlign =
    when (xAlign.lowercase()) {
      "left" -> TextAlign.Start
      "right" -> TextAlign.End
      else -> TextAlign.Center
    }

  Box(modifier = modifier.padding(horizontal = 4.dp, vertical = 2.dp), contentAlignment = boxAlign) {
    Text(
      text = txt,
      color = textColor.copy(alpha = 1f - textTransp),
      fontSize = textSizeSp,
      fontFamily = fontFamily,
      fontWeight = fontWeight,
      textAlign = textAlign,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

private fun textBoxAlignment(node: RobloxInstance): Alignment {
  val x = (node.attributes["TextXAlignment"] ?: "Center").lowercase()
  val y = (node.attributes["TextYAlignment"] ?: "Center").lowercase()
  return when {
    y == "top" && x == "left" -> Alignment.TopStart
    y == "top" && x == "right" -> Alignment.TopEnd
    y == "top" -> Alignment.TopCenter
    y == "bottom" && x == "left" -> Alignment.BottomStart
    y == "bottom" && x == "right" -> Alignment.BottomEnd
    y == "bottom" -> Alignment.BottomCenter
    x == "left" -> Alignment.CenterStart
    x == "right" -> Alignment.CenterEnd
    else -> Alignment.Center
  }
}

private fun robloxFontFamily(font: String?): FontFamily =
  when {
    font.isNullOrBlank() -> FontFamily.SansSerif
    font.contains("Mono", true) || font.equals("Code", true) -> FontFamily.Monospace
    font.contains("Serif", true) -> FontFamily.Serif
    else -> FontFamily.SansSerif
  }

private fun robloxFontWeight(font: String?): FontWeight =
  when {
    font == null -> FontWeight.Normal
    font.contains("Bold", true) || font.contains("Fredoka", true) -> FontWeight.Bold
    font.contains("Medium", true) || font.contains("Semi", true) -> FontWeight.Medium
    else -> FontWeight.Normal
  }

fun parseUdim2(raw: String?, fallback: UDim2Parsed): UDim2Parsed {
  if (raw.isNullOrBlank()) return fallback
  val nums =
    Regex("-?\\d+(?:\\.\\d+)?")
      .findAll(raw)
      .mapNotNull { it.value.toFloatOrNull() }
      .toList()
  return if (nums.size >= 4) {
    UDim2Parsed(nums[0], nums[1], nums[2], nums[3])
  } else {
    fallback
  }
}

fun formatUdim2(xs: Float, xo: Float, ys: Float, yo: Float): String {
  fun fmt(v: Float): String = if (v % 1f == 0f) v.toInt().toString() else String.format("%.2f", v)
  return "{${fmt(xs)}, ${fmt(xo)}}, {${fmt(ys)}, ${fmt(yo)}}"
}

private fun parseUdim(raw: String?, defScale: Float, defOffset: Float): Pair<Float, Float> {
  if (raw.isNullOrBlank()) return defScale to defOffset
  val nums = Regex("-?\\d+(?:\\.\\d+)?").findAll(raw).mapNotNull { it.value.toFloatOrNull() }.toList()
  return when {
    nums.size >= 2 -> nums[0] to nums[1]
    nums.size == 1 -> 0f to nums[0]
    else -> defScale to defOffset
  }
}

private fun parseVec2(raw: String?, defX: Float, defY: Float): Pair<Float, Float> {
  if (raw.isNullOrBlank()) return defX to defY
  val nums = Regex("-?\\d+(?:\\.\\d+)?").findAll(raw).mapNotNull { it.value.toFloatOrNull() }.toList()
  return if (nums.size >= 2) nums[0] to nums[1] else defX to defY
}

private fun parseRgbColor(raw: String?, fallback: Color): Color {
  if (raw.isNullOrBlank()) return fallback
  Color3.fromHex(raw)?.let { return it.toComposeColor() }
  val nums = Regex("\\d+(?:\\.\\d+)?").findAll(raw).mapNotNull { it.value.toFloatOrNull() }.toList()
  if (nums.size >= 3) {
    val usesUnit = nums[0] <= 1f && nums[1] <= 1f && nums[2] <= 1f && !raw.contains("255") && raw.contains(".")
    return if (usesUnit) {
      Color(nums[0].coerceIn(0f, 1f), nums[1].coerceIn(0f, 1f), nums[2].coerceIn(0f, 1f))
    } else {
      Color(
        red = (nums[0] / 255f).coerceIn(0f, 1f),
        green = (nums[1] / 255f).coerceIn(0f, 1f),
        blue = (nums[2] / 255f).coerceIn(0f, 1f),
      )
    }
  }
  return fallback
}

private fun parseGradientColors(raw: String?, fallbackBg: Color): Pair<Color, Color> {
  if (raw.isNullOrBlank()) return fallbackBg to fallbackBg.copy(alpha = 0.65f)
  val parts = raw.split("->", "|")
  if (parts.size >= 2) {
    val c1 = parseRgbColor(parts[0], Color(0xFF3B82F6))
    val c2 = parseRgbColor(parts[1], Color(0xFF8B5CF6))
    return c1 to c2
  }
  val single = parseRgbColor(raw, Color(0xFF3B82F6))
  return single to Color(0xFF8B5CF6)
}
