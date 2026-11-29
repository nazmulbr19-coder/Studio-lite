package com.example.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BubbleChatEntry
import com.example.data.InGameChatMessage
import com.example.data.PlaytestMenuTab
import com.example.data.PlaytestRuntimeStats
import com.example.data.RobloxAccountProfile
import com.example.data.StudioSettingsState
import com.example.engine.DataModelTreeOps
import com.example.engine.RobloxInstance
import com.example.engine.Vector3
import com.example.engine.ViewportMath3D
import com.example.ui.theme.StudioBlueBright
import com.example.ui.theme.StudioBluePrimary
import com.example.viewmodel.CameraState
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun PlaytestOverlayUi(
  services: List<RobloxInstance>,
  activeAccount: RobloxAccountProfile?,
  settings: StudioSettingsState,
  camera: CameraState,
  playtestCharacterModelId: String?,
  isShiftLockActive: Boolean,
  isEscapeMenuOpen: Boolean,
  activeEscapeMenuTab: PlaytestMenuTab,
  isPlayerListVisible: Boolean,
  isChatOpen: Boolean,
  chatMessages: List<InGameChatMessage>,
  activeBubbleChat: BubbleChatEntry?,
  playtestStats: PlaytestRuntimeStats,
  onMoveInput: (Float, Float) -> Unit,
  onJump: () -> Unit,
  onToggleShiftLock: () -> Unit,
  onSetEscapeMenuOpen: (Boolean) -> Unit,
  onSelectEscapeMenuTab: (PlaytestMenuTab) -> Unit,
  onTogglePlayerList: () -> Unit,
  onToggleChat: () -> Unit,
  onSendChatMessage: (String) -> Unit,
  onResetCharacter: () -> Unit,
  onLeavePlaytest: () -> Unit,
  onUpdateSettings: ((StudioSettingsState) -> StudioSettingsState) -> Unit,
  modifier: Modifier = Modifier,
) {
  var overlaySize by remember { mutableStateOf(IntSize.Zero) }
  val density = LocalDensity.current

  val displayName = activeAccount?.displayName ?: "Player1"
  val username = activeAccount?.username ?: "Player1"
  val isFirstPerson =
    settings.playtestCameraMode == "LockFirstPerson" || camera.distance <= 2.0f

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .onSizeChanged { overlaySize = it }
        .testTag("playtest_overlay_root")
  ) {
    // 1. 3D Screen-Projected BubbleChat above character Head
    if (!isEscapeMenuOpen && !isFirstPerson && activeBubbleChat != null && overlaySize.width > 0 && overlaySize.height > 0) {
      val charModel = remember(services, playtestCharacterModelId) {
        playtestCharacterModelId?.let { DataModelTreeOps.findById(services, it) }
      }
      val headPart = remember(charModel) {
        charModel?.children?.firstOrNull { it.name == "Head" }
          ?: charModel?.children?.firstOrNull { it.isBasePart }
      }
      if (headPart != null) {
        val w = overlaySize.width.toFloat()
        val h = overlaySize.height.toFloat()
        val vp = ViewportMath3D.computeViewProjMatrix(camera, w, h)
        val screenPt =
          ViewportMath3D.projectWorldToScreen(
            world = headPart.position + Vector3(0f, 1.35f, 0f),
            viewProj = vp,
            width = w,
            height = h,
          )
        if (screenPt != null) {
          val maxBubbleW = with(density) { 190.dp.toPx() }
          val approxLeft = (screenPt.x - maxBubbleW * 0.5f).coerceIn(8f, (w - maxBubbleW - 8f).coerceAtLeast(8f))
          val approxTop = (screenPt.y - with(density) { 52.dp.toPx() }).coerceIn(64f, (h - 90f).coerceAtLeast(64f))
          Column(
            modifier =
              Modifier
                .offset { IntOffset(approxLeft.roundToInt(), approxTop.roundToInt()) }
                .width(190.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Surface(
              color = Color(0xF5FFFFFF),
              shape = RoundedCornerShape(14.dp),
              shadowElevation = 6.dp,
            ) {
              Text(
                text = activeBubbleChat.text,
                color = Color(0xFF111827),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
              )
            }
            Canvas(modifier = Modifier.size(12.dp, 6.dp)) {
              val path = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width * 0.5f, size.height)
                close()
              }
              drawPath(path, color = Color(0xF5FFFFFF))
            }
          }
        }
      }
    }

    // 2. Shift Lock / First-Person Crosshair Reticle
    if (!isEscapeMenuOpen && (isShiftLockActive || isFirstPerson)) {
      Box(
        modifier =
          Modifier
            .align(Alignment.Center)
            .size(16.dp)
            .border(1.5.dp, Color(0xCC0F172A), CircleShape)
            .padding(2.dp)
            .border(1.5.dp, Color.White, CircleShape)
            .testTag("playtest_crosshair"),
        contentAlignment = Alignment.Center,
      ) {
        Box(
          modifier =
            Modifier
              .size(4.dp)
              .clip(CircleShape)
              .background(Color.White)
        )
      }
    }

    // 3. Modern Pill-Style Topbar (Experience Controls)
    Row(
      modifier =
        Modifier
          .align(Alignment.TopStart)
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Top,
    ) {
      // Left Pills: Roblox Logo + (Hamburger / Chat)
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Roblox Logo Pill
          Surface(
            onClick = { onSetEscapeMenuOpen(!isEscapeMenuOpen) },
            color = Color(0xC211151E),
            shape = CircleShape,
            modifier =
              Modifier
                .size(48.dp)
                .border(1.dp, Color(0x33FFFFFF), CircleShape)
                .testTag("playtest_roblox_menu_btn"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              // Classic Tilted Roblox Square Emblem
              Box(
                modifier =
                  Modifier
                    .size(20.dp)
                    .rotate(-16f)
                    .background(Color.White, RoundedCornerShape(3.dp)),
                contentAlignment = Alignment.Center,
              ) {
                Box(
                  modifier =
                    Modifier
                      .size(6.dp)
                      .background(Color(0xFF11151E), RoundedCornerShape(1.dp))
                )
              }
            }
          }

          // Menu + Chat Combined Pill
          Surface(
            color = Color(0xC211151E),
            shape = RoundedCornerShape(24.dp),
            modifier =
              Modifier
                .height(48.dp)
                .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(24.dp)),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = onTogglePlayerList,
                modifier = Modifier.size(48.dp).testTag("playtest_playerlist_toggle_btn"),
              ) {
                Icon(
                  imageVector = Icons.Default.Menu,
                  contentDescription = "Toggle Player List",
                  tint = if (isPlayerListVisible) Color.White else Color(0xFF94A3B8),
                  modifier = Modifier.size(20.dp),
                )
              }
              Box(
                modifier =
                  Modifier
                    .width(1.dp)
                    .height(22.dp)
                    .background(Color(0x33FFFFFF))
              )
              IconButton(
                onClick = onToggleChat,
                modifier = Modifier.size(48.dp).testTag("playtest_chat_toggle_btn"),
              ) {
                Icon(
                  imageVector = Icons.Default.ChatBubbleOutline,
                  contentDescription = "Toggle Chat",
                  tint = if (isChatOpen) StudioBlueBright else Color.White,
                  modifier = Modifier.size(19.dp),
                )
              }
            }
          }

          // Compact Health Bar Pill
          val hpRatio = (playtestStats.health / playtestStats.maxHealth.coerceAtLeast(1f)).coerceIn(0f, 1f)
          if (hpRatio < 0.999f || settings.showPerformanceStats) {
            Surface(
              color = Color(0xC211151E),
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(14.dp)),
            ) {
              Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Text(
                  text = "HP ${playtestStats.health.toInt()}/${playtestStats.maxHealth.toInt()}",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White,
                  fontWeight = FontWeight.SemiBold,
                )
                Box(
                  modifier =
                    Modifier
                      .width(84.dp)
                      .height(6.dp)
                      .clip(RoundedCornerShape(3.dp))
                      .background(Color(0xFF334155))
                ) {
                  Box(
                    modifier =
                      Modifier
                        .fillMaxWidth(hpRatio)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (hpRatio > 0.35f) Color(0xFF22C55E) else Color(0xFFEF4444))
                  )
                }
              }
            }
          }
        }

        // Performance Stats Bar when enabled in Escape Menu -> Settings
        if (settings.showPerformanceStats) {
          Surface(
            color = Color(0xC211151E),
            shape = RoundedCornerShape(10.dp),
            modifier =
              Modifier
                .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(10.dp))
                .testTag("playtest_perf_stats"),
          ) {
            Text(
              text =
                "${playtestStats.fps} FPS • ${String.format("%.1f", playtestStats.frameTimeMs)}ms • " +
                  "${playtestStats.partCount} parts • ${playtestStats.rigType.displayName} • " +
                  "Spd ${String.format("%.1f", playtestStats.speed)}",
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFF93C5FD),
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
          }
        }

        // Collapsible TextChat Window
        if (isChatOpen && !isEscapeMenuOpen) {
          PlaytestChatPanel(
            messages = chatMessages,
            onSendMessage = onSendChatMessage,
          )
        }
      }

      // Right Pill: PlayerList Leaderboard
      if (isPlayerListVisible && !isEscapeMenuOpen) {
        Surface(
          color = Color(0xC211151E),
          shape = RoundedCornerShape(14.dp),
          modifier =
            Modifier
              .widthIn(min = 150.dp, max = 210.dp)
              .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(14.dp))
              .testTag("playtest_player_list"),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Text(
              text = "Players (1)",
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFF94A3B8),
              fontWeight = FontWeight.SemiBold,
            )
            HorizontalDivider(color = Color(0x28FFFFFF))
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Box(
                modifier =
                  Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(StudioBluePrimary),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = displayName.take(1).uppercase(),
                  color = Color.White,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                )
              }
              Column {
                Text(
                  text = displayName,
                  style = MaterialTheme.typography.labelMedium,
                  color = Color.White,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "@$username • ${playtestStats.rigType.displayName}",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color(0xFF94A3B8),
                  fontSize = 10.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }

    // 4. Mobile Touch Controls (Thumbstick Left + Shift Lock & Jump Right)
    if (!isEscapeMenuOpen) {
      PlaytestThumbstick(
        movementMode = settings.playtestMovementMode,
        onMoveInput = onMoveInput,
        modifier =
          Modifier
            .align(Alignment.BottomStart)
            .padding(start = 16.dp, bottom = 16.dp),
      )

      Column(
        modifier =
          Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 18.dp, bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (settings.shiftLockEnabled && settings.playtestCameraMode != "LockFirstPerson") {
          Surface(
            onClick = onToggleShiftLock,
            color = if (isShiftLockActive) StudioBluePrimary.copy(alpha = 0.92f) else Color(0xB811151E),
            shape = CircleShape,
            modifier =
              Modifier
                .size(52.dp)
                .border(
                  width = 1.5.dp,
                  color = if (isShiftLockActive) Color.White else Color(0x55FFFFFF),
                  shape = CircleShape,
                )
                .testTag("playtest_shiftlock_btn"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Default.MyLocation,
                contentDescription = if (isShiftLockActive) "Disable Shift Lock" else "Enable Shift Lock",
                tint = Color.White,
                modifier = Modifier.size(22.dp),
              )
            }
          }
        }

        // Jump Button (Instant press trigger)
        Box(
          modifier =
            Modifier
              .size(72.dp)
              .clip(CircleShape)
              .background(Color(0xB811151E))
              .border(2.dp, Color(0x88FFFFFF), CircleShape)
              .pointerInput(Unit) {
                awaitEachGesture {
                  val down = awaitFirstDown(requireUnconsumed = false)
                  down.consume()
                  onJump()
                  do {
                    val event = awaitPointerEvent()
                    event.changes.forEach { it.consume() }
                  } while (event.changes.any { it.pressed })
                }
              }
              .testTag("playtest_jump_btn"),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Default.ArrowUpward,
            contentDescription = "Jump",
            tint = Color.White,
            modifier = Modifier.size(30.dp),
          )
        }
      }
    }

    // 5. Modern Roblox Escape Menu Overlay
    if (isEscapeMenuOpen) {
      PlaytestEscapeMenuOverlay(
        activeTab = activeEscapeMenuTab,
        displayName = displayName,
        username = username,
        activeAccount = activeAccount,
        settings = settings,
        stats = playtestStats,
        onSelectTab = onSelectEscapeMenuTab,
        onUpdateSettings = onUpdateSettings,
        onResetCharacter = onResetCharacter,
        onLeave = onLeavePlaytest,
        onResume = { onSetEscapeMenuOpen(false) },
      )
    }
  }
}

@Composable
private fun PlaytestChatPanel(
  messages: List<InGameChatMessage>,
  onSendMessage: (String) -> Unit,
) {
  var draftText by remember { mutableStateOf("") }
  val listState = rememberLazyListState()

  LaunchedEffect(messages.size) {
    if (messages.isNotEmpty()) {
      listState.animateScrollToItem(messages.lastIndex)
    }
  }

  Surface(
    color = Color(0xC911151E),
    shape = RoundedCornerShape(14.dp),
    modifier =
      Modifier
        .width(290.dp)
        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(14.dp))
        .testTag("playtest_chat_window"),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp, max = 148.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        items(messages, key = { it.id }) { msg ->
          if (msg.isSystem) {
            Text(
              text = msg.text,
              color = Color(0xFF93C5FD),
              fontSize = 12.sp,
              fontStyle = FontStyle.Italic,
            )
          } else {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              Text(
                text = "[${msg.senderDisplayName}]:",
                color = Color(0xFFFACC15),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = msg.text,
                color = Color.White,
                fontSize = 12.sp,
              )
            }
          }
        }
      }

      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0x991E293B))
            .padding(start = 10.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
          if (draftText.isEmpty()) {
            Text(
              text = "Tap to chat or /e dance",
              color = Color(0xFF94A3B8),
              fontSize = 12.sp,
            )
          }
          BasicTextField(
            value = draftText,
            onValueChange = { draftText = it },
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 12.sp),
            cursorBrush = SolidColor(StudioBlueBright),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(
              onSend = {
                if (draftText.isNotBlank()) {
                  onSendMessage(draftText)
                  draftText = ""
                }
              }
            ),
            modifier = Modifier.fillMaxWidth().testTag("playtest_chat_input"),
          )
        }
        IconButton(
          onClick = {
            if (draftText.isNotBlank()) {
              onSendMessage(draftText)
              draftText = ""
            }
          },
          modifier = Modifier.size(48.dp).testTag("playtest_chat_send_btn"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Send,
            contentDescription = "Send Chat Message",
            tint = if (draftText.isNotBlank()) StudioBlueBright else Color(0xFF64748B),
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun PlaytestThumbstick(
  movementMode: String,
  onMoveInput: (Float, Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val density = LocalDensity.current
  val maxRadiusPx = with(density) { 42.dp.toPx() }
  var isDynamicTouchActive by remember { mutableStateOf(false) }
  var centerOffset by remember { mutableStateOf(Offset.Zero) }
  var knobX by remember { mutableFloatStateOf(0f) }
  var knobY by remember { mutableFloatStateOf(0f) }

  if (movementMode == "DynamicThumbstick") {
    Box(
      modifier =
        modifier
          .size(152.dp)
          .pointerInput(maxRadiusPx) {
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = false)
              down.consume()
              isDynamicTouchActive = true
              centerOffset = down.position
              knobX = 0f
              knobY = 0f
              onMoveInput(0f, 0f)
              while (true) {
                val event = awaitPointerEvent()
                val ptr = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                if (ptr == null || !ptr.pressed) {
                  event.changes.forEach { it.consume() }
                  break
                }
                ptr.consume()
                val dx = ptr.position.x - centerOffset.x
                val dy = ptr.position.y - centerOffset.y
                val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                val scale = if (dist > maxRadiusPx && dist > 1e-4f) maxRadiusPx / dist else 1f
                knobX = dx * scale
                knobY = dy * scale
                onMoveInput((knobX / maxRadiusPx).coerceIn(-1f, 1f), (-knobY / maxRadiusPx).coerceIn(-1f, 1f))
              }
              isDynamicTouchActive = false
              knobX = 0f
              knobY = 0f
              onMoveInput(0f, 0f)
            }
          }
          .testTag("playtest_thumbstick"),
      contentAlignment = Alignment.Center,
    ) {
      if (isDynamicTouchActive) {
        val ringHalfPx = with(density) { 52.dp.toPx() }
        Box(
          modifier =
            Modifier
              .align(Alignment.TopStart)
              .offset {
                IntOffset((centerOffset.x - ringHalfPx).roundToInt(), (centerOffset.y - ringHalfPx).roundToInt())
              }
              .size(104.dp)
              .clip(CircleShape)
              .background(Color(0x5511151E))
              .border(1.5.dp, Color(0x77FFFFFF), CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Box(
            modifier =
              Modifier
                .offset { IntOffset(knobX.roundToInt(), knobY.roundToInt()) }
                .size(44.dp)
                .clip(CircleShape)
                .background(Color(0xCCFFFFFF))
          )
        }
      } else {
        // Subtle idle indicator
        Box(
          modifier =
            Modifier
              .size(96.dp)
              .clip(CircleShape)
              .background(Color(0x3D11151E))
              .border(1.dp, Color(0x44FFFFFF), CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Box(
            modifier =
              Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Color(0x66FFFFFF))
          )
        }
      }
    }
  } else {
    // Classic fixed Thumbstick
    Box(
      modifier =
        modifier
          .size(118.dp)
          .clip(CircleShape)
          .background(Color(0x6611151E))
          .border(1.5.dp, Color(0x66FFFFFF), CircleShape)
          .pointerInput(maxRadiusPx) {
            detectDragGestures(
              onDragEnd = {
                knobX = 0f
                knobY = 0f
                onMoveInput(0f, 0f)
              },
              onDragCancel = {
                knobX = 0f
                knobY = 0f
                onMoveInput(0f, 0f)
              },
              onDrag = { change, dragAmount ->
                change.consume()
                val rawX = knobX + dragAmount.x
                val rawY = knobY + dragAmount.y
                val dist = hypot(rawX.toDouble(), rawY.toDouble()).toFloat()
                val scale = if (dist > maxRadiusPx && dist > 1e-4f) maxRadiusPx / dist else 1f
                knobX = rawX * scale
                knobY = rawY * scale
                onMoveInput((knobX / maxRadiusPx).coerceIn(-1f, 1f), (-knobY / maxRadiusPx).coerceIn(-1f, 1f))
              },
            )
          }
          .testTag("playtest_thumbstick"),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier =
          Modifier
            .offset { IntOffset(knobX.roundToInt(), knobY.roundToInt()) }
            .size(44.dp)
            .clip(CircleShape)
            .background(Color(0xCCFFFFFF))
      )
    }
  }
}

@Composable
private fun PlaytestEscapeMenuOverlay(
  activeTab: PlaytestMenuTab,
  displayName: String,
  username: String,
  activeAccount: RobloxAccountProfile?,
  settings: StudioSettingsState,
  stats: PlaytestRuntimeStats,
  onSelectTab: (PlaytestMenuTab) -> Unit,
  onUpdateSettings: ((StudioSettingsState) -> StudioSettingsState) -> Unit,
  onResetCharacter: () -> Unit,
  onLeave: () -> Unit,
  onResume: () -> Unit,
) {
  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .testTag("playtest_escape_menu")
        .background(Color(0xE00F141D))
        .pointerInput(Unit) {
          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
          }
        }
        .padding(16.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .widthIn(max = 680.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Top Tabs: People | Settings | Help
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF181F2C))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        PlaytestMenuTab.entries.forEach { tab ->
          val selected = tab == activeTab
          val icon =
            when (tab) {
              PlaytestMenuTab.People -> Icons.Default.People
              PlaytestMenuTab.Settings -> Icons.Default.Settings
              PlaytestMenuTab.Help -> Icons.AutoMirrored.Filled.HelpOutline
            }
          Surface(
            onClick = { onSelectTab(tab) },
            color = if (selected) Color(0xFF2B364A) else Color.Transparent,
            shape = RoundedCornerShape(8.dp),
            modifier =
              Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 48.dp)
                .testTag("escape_tab_${tab.name.lowercase()}"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center,
            ) {
              Icon(
                imageVector = icon,
                contentDescription = tab.label,
                tint = if (selected) Color.White else Color(0xFF94A3B8),
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = tab.label,
                color = if (selected) Color.White else Color(0xFF94A3B8),
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 13.sp,
              )
            }
          }
        }
      }

      // Main Tab Content
      Box(
        modifier =
          Modifier
            .weight(1f)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF161C27))
            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(12.dp))
            .padding(14.dp),
      ) {
        when (activeTab) {
          PlaytestMenuTab.People -> {
            Column(
              modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Surface(
                color = Color(0xFF1E293B),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Box(
                    modifier =
                      Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(StudioBluePrimary),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = displayName.take(1).uppercase(),
                      color = Color.White,
                      fontWeight = FontWeight.Bold,
                      fontSize = 16.sp,
                    )
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = displayName,
                      color = Color.White,
                      fontWeight = FontWeight.Bold,
                      fontSize = 15.sp,
                    )
                    Text(
                      text = "@$username • ${stats.rigType.displayName} • ${if (activeAccount?.isVerifiedOnline == true) "Roblox Avatar" else "Guest"}",
                      color = Color(0xFF94A3B8),
                      fontSize = 12.sp,
                    )
                  }
                }
              }

              Surface(
                color = Color(0xFF1A2332),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = "Playtest in Mobile Studio only you are in this server.",
                  color = Color(0xFFCBD5E1),
                  fontSize = 14.sp,
                  modifier = Modifier.padding(14.dp),
                )
              }
            }
          }

          PlaytestMenuTab.Settings -> {
            Column(
              modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              EscapeToggleSettingRow(
                label = "Shift Lock Switch",
                valueLabel = if (settings.shiftLockEnabled) "On" else "Off",
                onPrev = { onUpdateSettings { it.copy(shiftLockEnabled = !it.shiftLockEnabled) } },
                onNext = { onUpdateSettings { it.copy(shiftLockEnabled = !it.shiftLockEnabled) } },
              )
              EscapeToggleSettingRow(
                label = "Camera Mode",
                valueLabel = settings.playtestCameraMode,
                onPrev = {
                  val next = if (settings.playtestCameraMode == "Classic") "LockFirstPerson" else "Classic"
                  onUpdateSettings { it.copy(playtestCameraMode = next) }
                },
                onNext = {
                  val next = if (settings.playtestCameraMode == "Classic") "LockFirstPerson" else "Classic"
                  onUpdateSettings { it.copy(playtestCameraMode = next) }
                },
              )
              EscapeToggleSettingRow(
                label = "Movement Mode",
                valueLabel = settings.playtestMovementMode,
                onPrev = {
                  val next = if (settings.playtestMovementMode == "DynamicThumbstick") "Thumbstick" else "DynamicThumbstick"
                  onUpdateSettings { it.copy(playtestMovementMode = next) }
                },
                onNext = {
                  val next = if (settings.playtestMovementMode == "DynamicThumbstick") "Thumbstick" else "DynamicThumbstick"
                  onUpdateSettings { it.copy(playtestMovementMode = next) }
                },
              )
              EscapeSliderSettingRow(
                label = "Camera Sensitivity (${String.format("%.1fx", settings.cameraSensitivity)})",
                value = settings.cameraSensitivity,
                valueRange = 0.2f..2.5f,
                onValueChange = { v -> onUpdateSettings { it.copy(cameraSensitivity = v) } },
              )
              EscapeSliderSettingRow(
                label = "Volume (${(settings.playtestVolume * 100).toInt()}%)",
                value = settings.playtestVolume,
                valueRange = 0f..1f,
                onValueChange = { v -> onUpdateSettings { it.copy(playtestVolume = v) } },
              )
              EscapeToggleSettingRow(
                label = "Graphics Quality",
                valueLabel = "${settings.graphicsQuality} / 10",
                onPrev = {
                  onUpdateSettings { it.copy(graphicsQuality = (it.graphicsQuality - 1).coerceIn(1, 10)) }
                },
                onNext = {
                  onUpdateSettings { it.copy(graphicsQuality = (it.graphicsQuality + 1).coerceIn(1, 10)) }
                },
              )
              EscapeToggleSettingRow(
                label = "Performance Stats",
                valueLabel = if (settings.showPerformanceStats) "On" else "Off",
                onPrev = { onUpdateSettings { it.copy(showPerformanceStats = !it.showPerformanceStats) } },
                onNext = { onUpdateSettings { it.copy(showPerformanceStats = !it.showPerformanceStats) } },
              )
            }
          }

          PlaytestMenuTab.Help -> {
            Column(
              modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text("Mobile Controls & Shortcuts", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
              HelpLine("Move", "Drag the bottom-left thumbstick to walk in the camera direction.")
              HelpLine("Jump", "Tap the bottom-right Up button to jump.")
              HelpLine("Camera", "Drag anywhere on the viewport to orbit; pinch with 2 fingers to zoom into First Person.")
              HelpLine("Shift Lock", "Tap the target button above Jump (when enabled in Settings) to lock shoulder camera & face away.")
              HelpLine("Chat Commands", "Open Chat and type /help, /e dance, or /e wave.")
            }
          }
        }
      }

      // Bottom Action Bar: Reset Character | Leave | Resume
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onResetCharacter,
          modifier = Modifier.weight(1f).height(48.dp).testTag("escape_reset_btn"),
          shape = RoundedCornerShape(10.dp),
        ) {
          Icon(Icons.Default.Refresh, contentDescription = "Reset Character", modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Reset Character", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Button(
          onClick = onLeave,
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
          modifier = Modifier.weight(1f).height(48.dp).testTag("escape_leave_btn"),
          shape = RoundedCornerShape(10.dp),
        ) {
          Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Leave Playtest", modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Leave", maxLines = 1)
        }
        Button(
          onClick = onResume,
          colors = ButtonDefaults.buttonColors(containerColor = StudioBluePrimary),
          modifier = Modifier.weight(1f).height(48.dp).testTag("escape_resume_btn"),
          shape = RoundedCornerShape(10.dp),
        ) {
          Icon(Icons.Default.PlayArrow, contentDescription = "Resume Playtest", modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Resume", maxLines = 1)
        }
      }
    }
  }
}

@Composable
private fun EscapeToggleSettingRow(
  label: String,
  valueLabel: String,
  onPrev: () -> Unit,
  onNext: () -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(8.dp))
        .background(Color(0xFF1E293B))
        .padding(horizontal = 12.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(text = label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    Row(verticalAlignment = Alignment.CenterVertically) {
      IconButton(onClick = onPrev, modifier = Modifier.size(48.dp)) {
        Icon(Icons.Default.ChevronLeft, contentDescription = "Previous $label", tint = Color.White)
      }
      Text(
        text = valueLabel,
        color = Color(0xFF93C5FD),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.widthIn(min = 70.dp),
      )
      IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) {
        Icon(Icons.Default.ChevronRight, contentDescription = "Next $label", tint = Color.White)
      }
    }
  }
}

@Composable
private fun EscapeSliderSettingRow(
  label: String,
  value: Float,
  valueRange: ClosedFloatingPointRange<Float>,
  onValueChange: (Float) -> Unit,
) {
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(8.dp))
        .background(Color(0xFF1E293B))
        .padding(horizontal = 12.dp, vertical = 8.dp),
  ) {
    Text(text = label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    Slider(
      value = value.coerceIn(valueRange.start, valueRange.endInclusive),
      onValueChange = onValueChange,
      valueRange = valueRange,
      colors = SliderDefaults.colors(thumbColor = StudioBlueBright, activeTrackColor = StudioBluePrimary),
    )
  }
}

@Composable
private fun HelpLine(title: String, desc: String) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(8.dp))
        .background(Color(0xFF1E293B))
        .padding(horizontal = 12.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(text = "$title:", color = Color(0xFF93C5FD), fontWeight = FontWeight.Bold, fontSize = 13.sp)
    Text(text = desc, color = Color(0xFFE2E8F0), fontSize = 13.sp)
  }
}
