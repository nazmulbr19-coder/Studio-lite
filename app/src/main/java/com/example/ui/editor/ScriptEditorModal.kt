package com.example.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.engine.RobloxInstance
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBlueBright
import com.example.ui.theme.StudioBluePrimary
import com.example.ui.theme.StudioDivider
import com.example.ui.theme.StudioPanelBorder
import com.example.ui.theme.StudioPanelHeader
import com.example.ui.theme.StudioPlayGreen
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

private val LUAU_KEYWORDS =
  setOf(
    "local", "function", "end", "if", "then", "else", "elseif", "for", "in", "do",
    "while", "repeat", "until", "return", "break", "continue", "and", "or", "not",
    "true", "false", "nil", "type", "export",
  )

private val LUAU_GLOBALS =
  setOf(
    "game", "workspace", "script", "plugin", "Instance", "Vector3", "Vector2", "CFrame",
    "Color3", "BrickColor", "UDim", "UDim2", "Enum", "task", "print", "warn", "error",
    "require", "typeof", "pairs", "ipairs", "math", "string", "table", "DockWidgetPluginGuiInfo",
  )

private class LuauSyntaxVisualTransformation : VisualTransformation {
  override fun filter(text: AnnotatedString): TransformedText {
    val src = text.text
    val builder = AnnotatedString.Builder(src)
    val n = src.length
    var i = 0
    while (i < n) {
      val ch = src[i]
      // Comment
      if (ch == '-' && i + 1 < n && src[i + 1] == '-') {
        val start = i
        while (i < n && src[i] != '\n') i++
        builder.addStyle(SpanStyle(color = Color(0xFF6A9955)), start, i)
        continue
      }
      // String
      if (ch == '"' || ch == '\'') {
        val quote = ch
        val start = i
        i++
        while (i < n) {
          if (src[i] == '\\' && i + 1 < n) i += 2
          else if (src[i] == quote) {
            i++
            break
          } else i++
        }
        builder.addStyle(SpanStyle(color = Color(0xFFCE9178)), start, i)
        continue
      }
      // Number
      if (ch.isDigit()) {
        val start = i
        while (i < n && (src[i].isLetterOrDigit() || src[i] == '.' || src[i] == '_')) i++
        builder.addStyle(SpanStyle(color = Color(0xFFB5CEA8)), start, i)
        continue
      }
      // Word
      if (ch.isLetter() || ch == '_') {
        val start = i
        while (i < n && (src[i].isLetterOrDigit() || src[i] == '_')) i++
        val word = src.substring(start, i)
        when {
          word in LUAU_KEYWORDS ->
            builder.addStyle(SpanStyle(color = Color(0xFFF472B6), fontWeight = FontWeight.SemiBold), start, i)
          word in LUAU_GLOBALS ->
            builder.addStyle(SpanStyle(color = Color(0xFF4EC9B0)), start, i)
        }
        continue
      }
      i++
    }
    return TransformedText(builder.toAnnotatedString(), OffsetMapping.Identity)
  }
}

@Composable
fun ScriptEditorModal(
  scriptInstance: RobloxInstance,
  onSaveSource: (String) -> Unit,
  onRunScript: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val initialSource = scriptInstance.attributes["Source"] ?: "-- Luau Script\nprint(\"Hello from ${scriptInstance.name}\")\n"
  var tfv by remember(scriptInstance.id) { mutableStateOf(TextFieldValue(initialSource)) }
  val undoStack = remember(scriptInstance.id) { mutableStateListOf<String>() }
  val redoStack = remember(scriptInstance.id) { mutableStateListOf<String>() }
  val visual = remember { LuauSyntaxVisualTransformation() }

  fun pushEdit(next: TextFieldValue) {
    if (next.text != tfv.text) {
      undoStack.add(tfv.text)
      if (undoStack.size > 50) undoStack.removeAt(0)
      redoStack.clear()
    }
    tfv = next
  }

  fun insertSnippet(snippet: String) {
    val cur = tfv.text
    val sel = tfv.selection
    val start = sel.min.coerceIn(0, cur.length)
    val end = sel.max.coerceIn(0, cur.length)
    val nextText = cur.substring(0, start) + snippet + cur.substring(end)
    pushEdit(TextFieldValue(nextText, TextRange(start + snippet.length)))
  }

  val lineCount = remember(tfv.text) { tfv.text.count { it == '\n' } + 1 }
  val vScroll = rememberScrollState()
  val hScroll = rememberScrollState()

  Dialog(
    onDismissRequest = {
      onSaveSource(tfv.text)
      onDismiss()
    },
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      color = StudioBackground,
      shape = RoundedCornerShape(12.dp),
      modifier =
        Modifier
          .fillMaxSize()
          .padding(12.dp)
          .border(1.dp, StudioPanelBorder, RoundedCornerShape(12.dp))
          .testTag("script_editor_modal"),
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        // Editor Header
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(StudioPanelHeader)
              .padding(horizontal = 10.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Default.Code, contentDescription = null, tint = Color(0xFF4ADE80), modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = scriptInstance.name,
              style = MaterialTheme.typography.titleSmall,
              color = StudioTextPrimary,
            )
            Text(
              text = "${scriptInstance.className} • Luau Editor",
              style = MaterialTheme.typography.labelSmall,
              color = StudioTextSecondary,
            )
          }

          IconButton(
            onClick = {
              val prev = undoStack.removeLastOrNull() ?: return@IconButton
              redoStack.add(tfv.text)
              tfv = TextFieldValue(prev, TextRange(prev.length))
            },
            enabled = undoStack.isNotEmpty(),
            modifier = Modifier.size(32.dp),
          ) {
            Icon(
              Icons.AutoMirrored.Filled.Undo,
              contentDescription = "Undo script edit",
              tint = if (undoStack.isNotEmpty()) StudioTextPrimary else StudioTextMuted,
              modifier = Modifier.size(17.dp),
            )
          }
          IconButton(
            onClick = {
              val next = redoStack.removeLastOrNull() ?: return@IconButton
              undoStack.add(tfv.text)
              tfv = TextFieldValue(next, TextRange(next.length))
            },
            enabled = redoStack.isNotEmpty(),
            modifier = Modifier.size(32.dp),
          ) {
            Icon(
              Icons.AutoMirrored.Filled.Redo,
              contentDescription = "Redo script edit",
              tint = if (redoStack.isNotEmpty()) StudioTextPrimary else StudioTextMuted,
              modifier = Modifier.size(17.dp),
            )
          }
          Spacer(modifier = Modifier.width(4.dp))
          Button(
            onClick = {
              onSaveSource(tfv.text)
              onRunScript(tfv.text)
            },
            colors = ButtonDefaults.buttonColors(containerColor = StudioPlayGreen),
            shape = RoundedCornerShape(7.dp),
            modifier = Modifier.height(32.dp).testTag("script_editor_run"),
          ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(3.dp))
            Text("Run", fontSize = 12.sp)
          }
          Spacer(modifier = Modifier.width(6.dp))
          Button(
            onClick = {
              onSaveSource(tfv.text)
              onDismiss()
            },
            colors = ButtonDefaults.buttonColors(containerColor = StudioBluePrimary),
            shape = RoundedCornerShape(7.dp),
            modifier = Modifier.height(32.dp).testTag("script_editor_save"),
          ) {
            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(3.dp))
            Text("Save", fontSize = 12.sp)
          }
          Spacer(modifier = Modifier.width(4.dp))
          IconButton(
            onClick = {
              onSaveSource(tfv.text)
              onDismiss()
            },
            modifier = Modifier.size(32.dp),
          ) {
            Icon(Icons.Default.Close, contentDescription = "Close editor", tint = StudioTextSecondary)
          }
        }

        // Quick Luau Snippet Strip
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(StudioSurface)
              .border(0.5.dp, StudioDivider)
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = 8.dp, vertical = 5.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(
            "local " to "local ",
            "print()" to "print(\"\")",
            "Instance.new" to "Instance.new(\"Part\", workspace)",
            "GetService" to "game:GetService(\"Selection\")",
            "task.wait" to "task.wait(0.1)",
            "Vector3" to "Vector3.new(0, 4, 0)",
            "Color3" to "Color3.fromRGB(0, 162, 255)",
          ).forEach { (label, snip) ->
            Surface(
              onClick = { insertSnippet(snip) },
              color = StudioSurfaceVariant,
              shape = RoundedCornerShape(6.dp),
              modifier = Modifier.border(0.5.dp, StudioPanelBorder, RoundedCornerShape(6.dp)),
            ) {
              Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = StudioBlueBright,
                fontFamily = JetBrainsMono,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
          }
        }

        // Code Canvas with Line Numbers
        Row(
          modifier =
            Modifier
              .weight(1f)
              .fillMaxWidth()
              .verticalScroll(vScroll)
              .padding(vertical = 8.dp),
        ) {
          Column(
            modifier =
              Modifier
                .width(42.dp)
                .background(StudioSurface.copy(alpha = 0.6f))
                .padding(horizontal = 6.dp),
            horizontalAlignment = Alignment.End,
          ) {
            for (line in 1..lineCount) {
              Text(
                text = line.toString(),
                color = StudioTextMuted,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                fontFamily = JetBrainsMono,
              )
            }
          }
          Box(
            modifier =
              Modifier
                .weight(1f)
                .fillMaxHeight()
                .horizontalScroll(hScroll)
                .padding(horizontal = 10.dp),
          ) {
            BasicTextField(
              value = tfv,
              onValueChange = { pushEdit(it) },
              textStyle =
                TextStyle(
                  color = StudioTextPrimary,
                  fontSize = 13.sp,
                  lineHeight = 19.sp,
                  fontFamily = JetBrainsMono,
                ),
              visualTransformation = visual,
              cursorBrush = SolidColor(StudioBlueBright),
              modifier = Modifier.fillMaxSize().testTag("script_editor_input"),
            )
          }
        }
      }
    }
  }
}
