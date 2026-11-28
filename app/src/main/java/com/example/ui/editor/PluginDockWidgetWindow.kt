package com.example.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.PluginDockWidgetUiState
import com.example.engine.RobloxInstance
import com.example.ui.theme.StudioBlueBright
import com.example.ui.theme.StudioPanelBorder
import com.example.ui.theme.StudioPanelHeader
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import kotlin.math.roundToInt

@Composable
fun PluginDockWidgetWindow(
  widget: PluginDockWidgetUiState,
  onMove: (Float, Float) -> Unit,
  onResize: (Float, Float) -> Unit,
  onClose: () -> Unit,
  onButtonClick: (RobloxInstance) -> Unit,
  onTextChange: (RobloxInstance, String) -> Unit,
) {
  if (!widget.enabled) return
  val density = LocalDensity.current

  Surface(
    color = StudioSurface,
    shape = RoundedCornerShape(10.dp),
    shadowElevation = 14.dp,
    modifier =
      Modifier
        .offset { IntOffset(widget.floatX.roundToInt(), widget.floatY.roundToInt()) }
        .width(widget.floatWidthDp.dp)
        .height(widget.floatHeightDp.dp)
        .border(1.5.dp, StudioBlueBright.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
        .testTag("plugin_widget_${widget.title.lowercase().replace(" ", "_")}"),
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      Column(modifier = Modifier.fillMaxSize()) {
        // Draggable Plugin Widget Header
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(StudioPanelHeader)
              .pointerInput(widget.widgetId) {
                detectDragGestures { change, dragAmount ->
                  change.consume()
                  onMove(dragAmount.x, dragAmount.y)
                }
              }
              .padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Default.Extension,
            contentDescription = widget.pluginName,
            tint = StudioBlueBright,
            modifier = Modifier.size(15.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = widget.title,
            style = MaterialTheme.typography.titleSmall,
            color = StudioTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = onClose,
            modifier = Modifier.size(22.dp).testTag("plugin_widget_close"),
          ) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "Close ${widget.title}",
              tint = StudioTextSecondary,
              modifier = Modifier.size(14.dp),
            )
          }
        }

        // Live Interactive GuiObject Hierarchy
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          RenderGuiTreeContainer(
            rootNode = widget.rootInstance,
            onButtonClick = onButtonClick,
            onTextChange = onTextChange,
            modifier = Modifier.fillMaxSize(),
          )
        }
      }

      Icon(
        imageVector = Icons.Default.OpenInFull,
        contentDescription = "Resize plugin widget",
        tint = StudioTextSecondary,
        modifier =
          Modifier
            .align(Alignment.BottomEnd)
            .size(20.dp)
            .padding(3.dp)
            .pointerInput(widget.widgetId) {
              detectDragGestures { change, dragAmount ->
                change.consume()
                with(density) {
                  onResize(dragAmount.x.toDp().value, dragAmount.y.toDp().value)
                }
              }
            },
      )
    }
  }
}
