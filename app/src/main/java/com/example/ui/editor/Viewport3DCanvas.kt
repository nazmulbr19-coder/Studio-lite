package com.example.ui.editor

import android.opengl.GLSurfaceView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.StudioSettingsState
import com.example.engine.Basis3D
import com.example.engine.DataModelTreeOps
import com.example.engine.EditorTool
import com.example.engine.RobloxInstance
import com.example.engine.Vector3
import com.example.engine.ViewportMath3D
import com.example.engine.ViewportMath3D.dot
import com.example.engine.ViewportMath3D.normalized
import com.example.ui.theme.StudioBlueBright
import com.example.ui.theme.StudioBluePrimary
import com.example.ui.theme.StudioPlayGreen
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioTextPrimary
import com.example.viewmodel.CameraState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

private sealed interface ActiveGizmoHandle {
  data class AxisHandle(val axisIndex: Int, val sign: Float) : ActiveGizmoHandle
  data class RotateRing(val axisIndex: Int) : ActiveGizmoHandle
}

private val AXIS_COLOR_X = Color(0xFFEF4444)
private val AXIS_COLOR_Y = Color(0xFF22C55E)
private val AXIS_COLOR_Z = Color(0xFF3B82F6)
private val AXIS_COLOR_ACTIVE = Color(0xFFFACC15)

@Composable
fun Viewport3DCanvas(
  services: List<RobloxInstance>,
  selectedInstanceId: String?,
  selectedInstanceIds: Set<String> = emptySet(),
  activeTool: EditorTool,
  camera: CameraState,
  settings: StudioSettingsState,
  isPlaytesting: Boolean = false,
  onOrbitCamera: (Float, Float) -> Unit,
  onZoomCamera: (Float) -> Unit,
  onMoveCameraLocal: (Float, Float, Float) -> Unit,
  onResetCamera: () -> Unit,
  onPickInstance: (String?) -> Unit,
  onToggleModelSelectionMode: () -> Unit,
  onOpenFlySpeedModal: () -> Unit,
  onBeginGizmoTransform: () -> Unit,
  onUpdateGizmoTransform: (Map<String, RobloxInstance>) -> Unit,
  onCommitGizmoTransform: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val density = LocalDensity.current
  val effectiveSelectedIds =
    remember(selectedInstanceId, selectedInstanceIds) {
      if (selectedInstanceIds.isNotEmpty()) selectedInstanceIds
      else listOfNotNull(selectedInstanceId).toSet()
    }
  val allParts = remember(services) { DataModelTreeOps.collectAllParts(services) }

  val selectedNodes =
    remember(services, effectiveSelectedIds) {
      effectiveSelectedIds
        .mapNotNull { DataModelTreeOps.findById(services, it) }
        .filterNot { it.isService }
    }

  val editableParts =
    remember(selectedNodes) {
      val collected = linkedMapOf<String, RobloxInstance>()
      for (node in selectedNodes) {
        if (node.isBasePart) {
          if (!node.locked) collected[node.id] = node
        } else {
          for (p in DataModelTreeOps.collectAllParts(listOf(node))) {
            if (!p.locked) collected[p.id] = p
          }
        }
      }
      collected.values.toList()
    }

  val pivotAndBasis =
    remember(editableParts) {
      when {
        editableParts.isEmpty() -> null
        editableParts.size == 1 -> {
          val p = editableParts.first()
          p.position to ViewportMath3D.orientationToBasis(p.orientation)
        }
        else -> {
          val bounds = ViewportMath3D.worldAabbForParts(editableParts)
          val center =
            if (bounds != null) (bounds.first + bounds.second) * 0.5f
            else editableParts.first().position
          center to Basis3D(Vector3(1f, 0f, 0f), Vector3(0f, 1f, 0f), Vector3(0f, 0f, 1f))
        }
      }
    }

  var viewportSize by remember { mutableStateOf(IntSize.Zero) }
  var fps by remember { mutableIntStateOf(60) }
  var activeHandle by remember { mutableStateOf<ActiveGizmoHandle?>(null) }
  var activeDeltaText by remember { mutableStateOf<String?>(null) }

  // OpenGL ES 3.0 renderer
  val glRenderer = remember {
    StudioGlRenderer { measuredFps ->
      fps = measuredFps
    }
  }
  SideEffect {
    glRenderer.sceneSnapshot = StudioGlRenderer.buildSnapshot(services, camera, settings.showShadows)
  }

  // Virtual thumbstick camera flight
  var thumbDx by remember { mutableFloatStateOf(0f) }
  var thumbDy by remember { mutableFloatStateOf(0f) }
  LaunchedEffect(thumbDx, thumbDy) {
    while (thumbDx != 0f || thumbDy != 0f) {
      onMoveCameraLocal(thumbDx, -thumbDy, 0f)
      delay(33L)
    }
  }

  // Latest state references for non-restarting pointerInput
  val currentParts by rememberUpdatedState(allParts)
  val currentCamera by rememberUpdatedState(camera)
  val currentTool by rememberUpdatedState(activeTool)
  val currentSettings by rememberUpdatedState(settings)
  val currentEditableParts by rememberUpdatedState(editableParts)
  val currentPivotAndBasis by rememberUpdatedState(pivotAndBasis)
  val currentViewportSize by rememberUpdatedState(viewportSize)
  val cbOrbit by rememberUpdatedState(onOrbitCamera)
  val cbZoom by rememberUpdatedState(onZoomCamera)
  val cbPick by rememberUpdatedState(onPickInstance)
  val cbBeginGizmo by rememberUpdatedState(onBeginGizmoTransform)
  val cbUpdateGizmo by rememberUpdatedState(onUpdateGizmoTransform)
  val cbCommitGizmo by rememberUpdatedState(onCommitGizmoTransform)

  val hitRadiusPx = with(density) { 36.dp.toPx() }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .onSizeChanged { viewportSize = it }
        .then(
          if (isPlaytesting) Modifier.border(2.dp, StudioPlayGreen)
          else Modifier
        )
        .testTag("viewport_3d_canvas")
  ) {
    // 1. Hardware-accelerated OpenGL ES 3.0 3D Viewport
    AndroidView(
      factory = { context ->
        GLSurfaceView(context).apply {
          setEGLContextClientVersion(3)
          preserveEGLContextOnPause = true
          setRenderer(glRenderer)
          renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
      },
      modifier = Modifier.fillMaxSize(),
    )

    // 2. Crisp Blue SelectionBox Outlines, 3D RGB Gizmos, and Unified Picking / Drag Input
    Canvas(
      modifier =
        Modifier
          .fillMaxSize()
          .pointerInput(hitRadiusPx) {
            val touchSlop = viewConfiguration.touchSlop
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = false)
              val w = currentViewportSize.width.toFloat()
              val h = currentViewportSize.height.toFloat()
              if (w <= 1f || h <= 1f) return@awaitEachGesture

              val vpAtDown = ViewportMath3D.computeViewProjMatrix(currentCamera, w, h)
              val downPos = down.position
              val downRay = ViewportMath3D.screenRay(downPos.x, downPos.y, w, h, vpAtDown)

              // Check if user grabbed an active 3D gizmo handle
              val pb = currentPivotAndBasis
              val editList = currentEditableParts
              val toolAtDown = currentTool
              val gizmoHit =
                if (pb != null && editList.isNotEmpty() && toolAtDown != EditorTool.Select) {
                  hitTestGizmo(
                    tap = downPos,
                    tool = toolAtDown,
                    pivot = pb.first,
                    basis = pb.second,
                    editableParts = editList,
                    camera = currentCamera,
                    viewProj = vpAtDown,
                    width = w,
                    height = h,
                    hitRadiusPx = hitRadiusPx,
                  )
                } else {
                  null
                }

              if (gizmoHit != null && pb != null && downRay != null && editList.isNotEmpty()) {
                down.consume()
                activeHandle = gizmoHit
                val startPivot = pb.first
                val startBasis = pb.second
                val startParts = editList.map { it.copy() }
                val startIds = startParts.map { it.id }.toSet()
                val startBounds = ViewportMath3D.worldAabbForParts(startParts)
                val otherSolidParts =
                  currentParts.filter { it.id !in startIds && it.canCollide && !it.isService }
                // Track overlaps that already existed prior to dragging so colliding parts can still move apart
                val preExistingOverlaps: Set<Pair<String, String>> =
                  buildSet {
                    for (sp in startParts) {
                      for (op in otherSolidParts) {
                        if (ViewportMath3D.obbsOverlap(sp, op)) add(sp.id to op.id)
                      }
                    }
                  }

                val axisIndex =
                  when (gizmoHit) {
                    is ActiveGizmoHandle.AxisHandle -> gizmoHit.axisIndex
                    is ActiveGizmoHandle.RotateRing -> gizmoHit.axisIndex
                  }
                val axisDir = axisVector(startBasis, axisIndex)
                val sign = (gizmoHit as? ActiveGizmoHandle.AxisHandle)?.sign ?: 1f

                val startAxisParam =
                  if (gizmoHit is ActiveGizmoHandle.AxisHandle) {
                    ViewportMath3D.closestAxisParam(downRay, startPivot, axisDir * sign)
                  } else {
                    0f
                  }

                val rotRefVec = orthogonalRefVector(axisDir)
                var prevRawAngle =
                  if (gizmoHit is ActiveGizmoHandle.RotateRing) {
                    ViewportMath3D.rayPlaneAngleDeg(downRay, startPivot, axisDir, rotRefVec) ?: 0f
                  } else {
                    0f
                  }
                var accumulatedRawAngle = 0f

                var commitLabel = "${toolAtDown.name} selection"
                var lastValidMap: Map<String, RobloxInstance>? = null

                cbBeginGizmo()

                while (true) {
                  val event = awaitPointerEvent()
                  val activePtr = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                  if (activePtr == null || !activePtr.pressed) {
                    event.changes.forEach { it.consume() }
                    break
                  }
                  if (activePtr.positionChanged()) {
                    activePtr.consume()
                    val vpNow = ViewportMath3D.computeViewProjMatrix(currentCamera, w, h)
                    val rayNow = ViewportMath3D.screenRay(activePtr.position.x, activePtr.position.y, w, h, vpNow)
                    if (rayNow != null) {
                      val curSettings = currentSettings
                      val candidateList: List<RobloxInstance> =
                        when (gizmoHit) {
                          is ActiveGizmoHandle.AxisHandle -> {
                            val paramNow = ViewportMath3D.closestAxisParam(rayNow, startPivot, axisDir * sign)
                            val rawDelta = paramNow - startAxisParam
                            val snappedDelta =
                              if (curSettings.gridSnapMoveEnabled) {
                                ViewportMath3D.snapValue(rawDelta, curSettings.gridSnapMoveStuds)
                              } else {
                                rawDelta
                              }
                            if (toolAtDown == EditorTool.Move) {
                              val offset = axisDir * (sign * snappedDelta)
                              activeDeltaText = "Move: ${formatSigned(sign * snappedDelta)} studs"
                              commitLabel = "Move ${formatPartsLabel(startParts)} (${formatSigned(sign * snappedDelta)} studs)"
                              startParts.map { p -> p.copy(position = p.position + offset) }
                            } else {
                              // EditorTool.Scale — face-anchored resize!
                              if (startParts.size == 1) {
                                val orig = startParts.first()
                                val origSizeComp = sizeComponent(orig.size, axisIndex)
                                val nextSizeComp = max(0.2f, origSizeComp + snappedDelta)
                                val actualDelta = nextSizeComp - origSizeComp
                                val centerShift = axisDir * (sign * actualDelta * 0.5f)
                                activeDeltaText = "Scale: ${formatSigned(actualDelta)} studs"
                                commitLabel = "Scale ${orig.name} (${formatSigned(actualDelta)} studs)"
                                listOf(
                                  orig.copy(
                                    size = withSizeComponent(orig.size, axisIndex, nextSizeComp),
                                    position = orig.position + centerShift,
                                  )
                                )
                              } else {
                                // Multi-part / Model: scale proportionally anchored at opposite face
                                val boundsMin = startBounds?.first ?: startPivot
                                val boundsMax = startBounds?.second ?: startPivot
                                val span =
                                  when (axisIndex) {
                                    0 -> (boundsMax.x - boundsMin.x).coerceAtLeast(0.5f)
                                    1 -> (boundsMax.y - boundsMin.y).coerceAtLeast(0.5f)
                                    else -> (boundsMax.z - boundsMin.z).coerceAtLeast(0.5f)
                                  }
                                val scaleFactor = ((span + snappedDelta) / span).coerceIn(0.15f, 8f)
                                val anchor = startPivot - axisDir * (sign * span * 0.5f)
                                activeDeltaText = "Scale: ${String.format("%.2fx", scaleFactor)}"
                                commitLabel = "Scale ${formatPartsLabel(startParts)} (${String.format("%.2fx", scaleFactor)})"
                                startParts.map { orig ->
                                  orig.copy(
                                    size = orig.size * scaleFactor,
                                    position = anchor + (orig.position - anchor) * scaleFactor,
                                  )
                                }
                              }
                            }
                          }
                          is ActiveGizmoHandle.RotateRing -> {
                            val angleNow = ViewportMath3D.rayPlaneAngleDeg(rayNow, startPivot, axisDir, rotRefVec)
                            if (angleNow != null) {
                              var step = angleNow - prevRawAngle
                              if (step > 180f) step -= 360f
                              if (step < -180f) step += 360f
                              accumulatedRawAngle += step
                              prevRawAngle = angleNow
                            }
                            val snappedDeg =
                              if (curSettings.gridSnapRotateEnabled) {
                                ViewportMath3D.snapValue(accumulatedRawAngle, curSettings.gridSnapRotateDegrees)
                              } else {
                                accumulatedRawAngle
                              }
                            activeDeltaText = "Rotate: ${formatSigned(snappedDeg)}°"
                            commitLabel = "Rotate ${formatPartsLabel(startParts)} (${formatSigned(snappedDeg)}°)"
                            startParts.map { orig ->
                              val rel = orig.position - startPivot
                              val rotatedPos = startPivot + ViewportMath3D.rotateVectorAroundAxis(rel, axisDir, snappedDeg)
                              val rotatedOrient = ViewportMath3D.rotateOrientationAroundWorldAxis(orig.orientation, axisDir, snappedDeg)
                              orig.copy(position = rotatedPos, orientation = rotatedOrient)
                            }
                          }
                        }

                      // Check SAT OBB Collisions when Collisions mode is enabled
                      val collides =
                        if (curSettings.collisionsEnabled) {
                          candidateList.any { cand ->
                            cand.canCollide &&
                              otherSolidParts.any { other ->
                                (cand.id to other.id) !in preExistingOverlaps &&
                                  ViewportMath3D.obbsOverlap(cand, other)
                              }
                          }
                        } else {
                          false
                        }

                      if (!collides) {
                        val map = candidateList.associateBy { it.id }
                        lastValidMap = map
                        cbUpdateGizmo(map)
                      } else if (lastValidMap != null) {
                        activeDeltaText = "${activeDeltaText ?: "Transform"} (Blocked)"
                      }
                    }
                  }
                }

                activeHandle = null
                activeDeltaText = null
                cbCommitGizmo(commitLabel)
              } else {
                // Orbit / Pinch-Zoom / Tap-Select flow
                var didDrag = false
                var wasMultiTouch = false
                var prevCentroid = downPos
                var prevPinchSpan: Float? = null

                while (true) {
                  val event = awaitPointerEvent()
                  val pressed = event.changes.filter { it.pressed }
                  if (pressed.isEmpty()) {
                    event.changes.forEach { it.consume() }
                    break
                  }
                  if (pressed.size >= 2) {
                    wasMultiTouch = true
                    didDrag = true
                    val p0 = pressed[0].position
                    val p1 = pressed[1].position
                    val span = hypot((p1.x - p0.x).toDouble(), (p1.y - p0.y).toDouble()).toFloat()
                    val centroid = Offset((p0.x + p1.x) * 0.5f, (p0.y + p1.y) * 0.5f)
                    val lastSpan = prevPinchSpan
                    if (lastSpan != null && lastSpan > 12f && span > 12f) {
                      val zoomFactor = (span / lastSpan).coerceIn(0.85f, 1.18f)
                      if (abs(zoomFactor - 1f) > 0.002f) {
                        cbZoom(zoomFactor)
                      }
                    }
                    val pan = centroid - prevCentroid
                    if (pan.getDistance() > 0.5f) {
                      cbOrbit(-pan.x * 0.20f, pan.y * 0.18f)
                    }
                    prevPinchSpan = span
                    prevCentroid = centroid
                    pressed.forEach { it.consume() }
                  } else {
                    prevPinchSpan = null
                    val ptr = pressed.first()
                    val delta = ptr.position - prevCentroid
                    if (!didDrag && (ptr.position - downPos).getDistance() > touchSlop) {
                      didDrag = true
                    }
                    if (didDrag && delta.getDistance() > 0.2f) {
                      cbOrbit(-delta.x * 0.30f, delta.y * 0.25f)
                      ptr.consume()
                    }
                    prevCentroid = ptr.position
                  }
                }

                if (!didDrag && !wasMultiTouch) {
                  val vpTap = ViewportMath3D.computeViewProjMatrix(currentCamera, w, h)
                  val picked =
                    ViewportMath3D.pickPartAtScreenPoint(
                      sx = downPos.x,
                      sy = downPos.y,
                      width = w,
                      height = h,
                      viewProj = vpTap,
                      parts = currentParts,
                    )
                  cbPick(picked?.id)
                }
              }
            }
          }
    ) {
      val w = size.width
      val h = size.height
      if (w <= 1f || h <= 1f) return@Canvas
      val vp = ViewportMath3D.computeViewProjMatrix(camera, w, h)

      // Draw Roblox Studio Blue SelectionBox Outlines
      for (node in selectedNodes) {
        if (node.isBasePart) {
          val corners = ViewportMath3D.worldObbCorners(node)
          drawWireBox(corners, vp, w, h, StudioBlueBright, strokeWidth = 3.2f)
        } else {
          val modelParts = DataModelTreeOps.collectAllParts(listOf(node))
          val aabb = ViewportMath3D.worldAabbForParts(modelParts)
          if (aabb != null) {
            val (mn, mx) = aabb
            val corners =
              listOf(
                Vector3(mn.x, mn.y, mn.z),
                Vector3(mx.x, mn.y, mn.z),
                Vector3(mx.x, mn.y, mx.z),
                Vector3(mn.x, mn.y, mx.z),
                Vector3(mn.x, mx.y, mn.z),
                Vector3(mx.x, mx.y, mn.z),
                Vector3(mx.x, mx.y, mx.z),
                Vector3(mn.x, mx.y, mx.z),
              )
            drawWireBox(corners, vp, w, h, StudioBlueBright, strokeWidth = 3.5f)
          }
        }
      }

      // Draw Active 3D RGB Gizmo (Move / Scale / Rotate)
      val pb = pivotAndBasis
      if (pb != null && editableParts.isNotEmpty() && activeTool != EditorTool.Select) {
        drawGizmoHandles(
          tool = activeTool,
          pivot = pb.first,
          basis = pb.second,
          editableParts = editableParts,
          camera = camera,
          viewProj = vp,
          width = w,
          height = h,
          activeHandle = activeHandle,
        )
      }
    }

    // 3. Top-Left HUD Pills (Live FPS, Active Tool / Gizmo Delta, Selection & Playtest badge)
    Column(
      modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          color = StudioSurface.copy(alpha = 0.80f),
          shape = RoundedCornerShape(8.dp),
        ) {
          Text(
            text = "$fps FPS • ${allParts.size} parts",
            style = MaterialTheme.typography.labelSmall,
            color = StudioTextPrimary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
        Surface(
          color = StudioSurface.copy(alpha = 0.80f),
          shape = RoundedCornerShape(8.dp),
        ) {
          val modeLabel = if (settings.selectModelsWhole) "Model" else "Part"
          val colLabel = if (settings.collisionsEnabled) "Collisions ON" else "Collisions OFF"
          Text(
            text = "${activeTool.name} • $modeLabel • $colLabel",
            style = MaterialTheme.typography.labelSmall,
            color = StudioTextPrimary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
        if (isPlaytesting) {
          Surface(
            color = StudioPlayGreen.copy(alpha = 0.92f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.testTag("viewport_playtest_badge"),
          ) {
            Text(
              text = "PLAYTEST",
              style = MaterialTheme.typography.labelSmall,
              color = Color.White,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
      }

      if (activeDeltaText != null) {
        Surface(
          color = StudioBluePrimary.copy(alpha = 0.90f),
          shape = RoundedCornerShape(8.dp),
        ) {
          Text(
            text = activeDeltaText!!,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      } else if (selectedNodes.isNotEmpty() && editableParts.isEmpty() && activeTool != EditorTool.Select) {
        Surface(
          color = Color(0xCC991B1B),
          shape = RoundedCornerShape(8.dp),
        ) {
          Text(
            text = "Selection is Locked",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }
    }

    // 4. Bottom-Left Virtual Camera Flight Thumbstick
    ThumbstickControl(
      onDelta = { dx, dy ->
        thumbDx = dx
        thumbDy = dy
      },
      modifier = Modifier.align(Alignment.BottomStart).padding(14.dp),
    )

    // 5. Bottom-Right Studio Viewport Controls (Model/Part Toggle, Up/Down, Fly Speed, Reset Cam)
    Column(
      modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      horizontalAlignment = Alignment.End,
    ) {
      Surface(
        onClick = onToggleModelSelectionMode,
        color = if (settings.selectModelsWhole) StudioBluePrimary.copy(alpha = 0.88f) else StudioSurface.copy(alpha = 0.84f),
        shape = RoundedCornerShape(12.dp),
        modifier =
          Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .border(1.dp, Color(0x45FFFFFF), RoundedCornerShape(12.dp))
            .testTag("viewport_model_mode_toggle"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Icon(
            imageVector = if (settings.selectModelsWhole) Icons.Default.AccountTree else Icons.Default.ViewInAr,
            contentDescription = if (settings.selectModelsWhole) "Model Selection Mode" else "Part Selection Mode",
            tint = Color.White,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = if (settings.selectModelsWhole) "Model" else "Part",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
          )
        }
      }

      ViewportQuickButton(
        icon = Icons.Default.ArrowUpward,
        contentDescription = "Camera Up",
        testTag = "viewport_cam_up",
        onClick = { onMoveCameraLocal(0f, 0f, 2.5f) },
      )
      ViewportQuickButton(
        icon = Icons.Default.ArrowDownward,
        contentDescription = "Camera Down",
        testTag = "viewport_cam_down",
        onClick = { onMoveCameraLocal(0f, 0f, -2.5f) },
      )

      Surface(
        onClick = onOpenFlySpeedModal,
        color = StudioSurface.copy(alpha = 0.84f),
        shape = RoundedCornerShape(12.dp),
        modifier =
          Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .border(1.dp, Color(0x45FFFFFF), RoundedCornerShape(12.dp))
            .testTag("viewport_fly_speed_btn"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Icon(
            imageVector = Icons.Default.Speed,
            contentDescription = "Fly Speed",
            tint = StudioTextPrimary,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "x${formatFlyMult(settings.flySpeedMultiplier)}",
            style = MaterialTheme.typography.labelSmall,
            color = StudioTextPrimary,
          )
        }
      }

      ViewportQuickButton(
        icon = Icons.Default.CenterFocusStrong,
        contentDescription = "Reset Camera",
        testTag = "viewport_reset_cam",
        onClick = onResetCamera,
      )
    }
  }
}

@Composable
private fun ViewportQuickButton(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  contentDescription: String,
  testTag: String,
  onClick: () -> Unit,
) {
  Surface(
    color = StudioSurface.copy(alpha = 0.84f),
    shape = CircleShape,
    modifier = Modifier.size(48.dp).border(1.dp, Color(0x45FFFFFF), CircleShape).testTag(testTag),
  ) {
    IconButton(onClick = onClick) {
      Icon(icon, contentDescription = contentDescription, tint = StudioTextPrimary, modifier = Modifier.size(20.dp))
    }
  }
}

@Composable
private fun ThumbstickControl(
  onDelta: (Float, Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  var knobX by remember { mutableFloatStateOf(0f) }
  var knobY by remember { mutableFloatStateOf(0f) }
  val maxRadius = 38f

  Box(
    modifier =
      modifier
        .size(96.dp)
        .clip(CircleShape)
        .background(Color(0x55181C26))
        .border(1.5.dp, Color(0x55FFFFFF), CircleShape)
        .pointerInput(Unit) {
          detectDragGestures(
            onDragEnd = {
              knobX = 0f
              knobY = 0f
              onDelta(0f, 0f)
            },
            onDragCancel = {
              knobX = 0f
              knobY = 0f
              onDelta(0f, 0f)
            },
            onDrag = { change, dragAmount ->
              change.consume()
              val nx = (knobX + dragAmount.x).coerceIn(-maxRadius, maxRadius)
              val ny = (knobY + dragAmount.y).coerceIn(-maxRadius, maxRadius)
              knobX = nx
              knobY = ny
              onDelta(nx / maxRadius, ny / maxRadius)
            },
          )
        },
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier
          .offset { IntOffset(knobX.roundToInt(), knobY.roundToInt()) }
          .size(38.dp)
          .clip(CircleShape)
          .background(StudioBluePrimary.copy(alpha = 0.82f))
          .border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape)
    )
  }
}

private fun DrawScope.drawWireBox(
  corners: List<Vector3>,
  vp: FloatArray,
  width: Float,
  height: Float,
  color: Color,
  strokeWidth: Float,
) {
  if (corners.size != 8) return
  val proj = corners.map { ViewportMath3D.projectWorldToScreen(it, vp, width, height) }
  val edges =
    arrayOf(
      0 to 1, 1 to 2, 2 to 3, 3 to 0,
      4 to 5, 5 to 6, 6 to 7, 7 to 4,
      0 to 4, 1 to 5, 2 to 6, 3 to 7,
    )
  for ((a, b) in edges) {
    val pa = proj[a]
    val pb = proj[b]
    if (pa != null && pb != null) {
      drawLine(color = color, start = pa, end = pb, strokeWidth = strokeWidth, cap = StrokeCap.Round)
    }
  }
}

private fun DrawScope.drawGizmoHandles(
  tool: EditorTool,
  pivot: Vector3,
  basis: Basis3D,
  editableParts: List<RobloxInstance>,
  camera: CameraState,
  viewProj: FloatArray,
  width: Float,
  height: Float,
  activeHandle: ActiveGizmoHandle?,
) {
  val eye = ViewportMath3D.computeCameraEye(camera)
  val camDist = (pivot - eye).magnitude().coerceAtLeast(3f)
  val spanBase = computeGizmoSpan(editableParts, camDist)
  val center2D = ViewportMath3D.projectWorldToScreen(pivot, viewProj, width, height) ?: return

  when (tool) {
    EditorTool.Move, EditorTool.Scale -> {
      val halfExtents = computeAxisHalfExtents(editableParts)
      for (axisIdx in 0..2) {
        val dir = axisVector(basis, axisIdx)
        val baseColor = axisColor(axisIdx)
        val armLen = max(halfExtents[axisIdx] + spanBase * 0.35f, spanBase)
        for (sign in listOf(1f, -1f)) {
          val isSelected =
            activeHandle is ActiveGizmoHandle.AxisHandle &&
              activeHandle.axisIndex == axisIdx &&
              activeHandle.sign == sign
          val color =
            when {
              isSelected -> AXIS_COLOR_ACTIVE
              sign > 0f -> baseColor
              else -> baseColor.copy(alpha = 0.72f)
            }
          val tipWorld = pivot + dir * (armLen * sign)
          val tip2D = ViewportMath3D.projectWorldToScreen(tipWorld, viewProj, width, height) ?: continue
          drawLine(
            color = color,
            start = center2D,
            end = tip2D,
            strokeWidth = if (isSelected) 7f else 5f,
            cap = StrokeCap.Round,
          )
          if (tool == EditorTool.Move) {
            drawArrowHead(center2D, tip2D, color, if (isSelected) 16f else 13f)
          } else {
            drawCircle(
              color = color,
              radius = if (isSelected) 13f else 10f,
              center = tip2D,
            )
            drawCircle(
              color = Color.White.copy(alpha = 0.85f),
              radius = if (isSelected) 5.5f else 4f,
              center = tip2D,
            )
          }
        }
      }
    }

    EditorTool.Rotate -> {
      val radius = spanBase * 1.15f
      val segments = 40
      for (axisIdx in 0..2) {
        val axisDir = axisVector(basis, axisIdx)
        val refA = orthogonalRefVector(axisDir)
        val refB = axisCross(axisDir, refA).normalized()
        val isSelected = activeHandle is ActiveGizmoHandle.RotateRing && activeHandle.axisIndex == axisIdx
        val color = if (isSelected) AXIS_COLOR_ACTIVE else axisColor(axisIdx)
        val stroke = if (isSelected) 6.5f else 4.2f
        var prevPt: Offset? = null
        for (i in 0..segments) {
          val a = (i.toFloat() / segments) * (2f * PI.toFloat())
          val ptWorld = pivot + (refA * cos(a) + refB * sin(a)) * radius
          val pt2D = ViewportMath3D.projectWorldToScreen(ptWorld, viewProj, width, height)
          if (pt2D != null && prevPt != null) {
            drawLine(color = color, start = prevPt, end = pt2D, strokeWidth = stroke, cap = StrokeCap.Round)
          }
          prevPt = pt2D
        }
      }
    }

    EditorTool.Select -> Unit
  }
}

private fun DrawScope.drawArrowHead(
  from: Offset,
  tip: Offset,
  color: Color,
  sizePx: Float,
) {
  val dx = tip.x - from.x
  val dy = tip.y - from.y
  val len = hypot(dx.toDouble(), dy.toDouble()).toFloat()
  if (len < 2f) {
    drawCircle(color, radius = sizePx * 0.6f, center = tip)
    return
  }
  val ux = dx / len
  val uy = dy / len
  val px = -uy
  val py = ux
  val baseCenter = Offset(tip.x - ux * sizePx * 1.35f, tip.y - uy * sizePx * 1.35f)
  val p1 = Offset(baseCenter.x + px * sizePx * 0.65f, baseCenter.y + py * sizePx * 0.65f)
  val p2 = Offset(baseCenter.x - px * sizePx * 0.65f, baseCenter.y - py * sizePx * 0.65f)
  val head =
    Path().apply {
      moveTo(tip.x, tip.y)
      lineTo(p1.x, p1.y)
      lineTo(p2.x, p2.y)
      close()
    }
  drawPath(head, color = color)
}

private fun hitTestGizmo(
  tap: Offset,
  tool: EditorTool,
  pivot: Vector3,
  basis: Basis3D,
  editableParts: List<RobloxInstance>,
  camera: CameraState,
  viewProj: FloatArray,
  width: Float,
  height: Float,
  hitRadiusPx: Float,
): ActiveGizmoHandle? {
  val eye = ViewportMath3D.computeCameraEye(camera)
  val camDist = (pivot - eye).magnitude().coerceAtLeast(3f)
  val spanBase = computeGizmoSpan(editableParts, camDist)

  if (tool == EditorTool.Move || tool == EditorTool.Scale) {
    val halfExtents = computeAxisHalfExtents(editableParts)
    val center2D = ViewportMath3D.projectWorldToScreen(pivot, viewProj, width, height) ?: return null
    var bestHandle: ActiveGizmoHandle.AxisHandle? = null
    var bestDist = hitRadiusPx
    for (axisIdx in 0..2) {
      val dir = axisVector(basis, axisIdx)
      val armLen = max(halfExtents[axisIdx] + spanBase * 0.35f, spanBase)
      for (sign in listOf(1f, -1f)) {
        val tip2D = ViewportMath3D.projectWorldToScreen(pivot + dir * (armLen * sign), viewProj, width, height) ?: continue
        val tipDist = (tap - tip2D).getDistance()
        val segDist = pointToSegmentDistance(tap, center2D, tip2D)
        val d = min(tipDist * 0.82f, segDist)
        if (d < bestDist) {
          bestDist = d
          bestHandle = ActiveGizmoHandle.AxisHandle(axisIdx, sign)
        }
      }
    }
    return bestHandle
  }

  if (tool == EditorTool.Rotate) {
    val radius = spanBase * 1.15f
    val segments = 36
    var bestRing: ActiveGizmoHandle.RotateRing? = null
    var bestDist = hitRadiusPx * 0.85f
    for (axisIdx in 0..2) {
      val axisDir = axisVector(basis, axisIdx)
      val refA = orthogonalRefVector(axisDir)
      val refB = axisCross(axisDir, refA).normalized()
      var prevPt: Offset? = null
      for (i in 0..segments) {
        val a = (i.toFloat() / segments) * (2f * PI.toFloat())
        val ptWorld = pivot + (refA * cos(a) + refB * sin(a)) * radius
        val pt2D = ViewportMath3D.projectWorldToScreen(ptWorld, viewProj, width, height)
        if (pt2D != null && prevPt != null) {
          val d = pointToSegmentDistance(tap, prevPt, pt2D)
          if (d < bestDist) {
            bestDist = d
            bestRing = ActiveGizmoHandle.RotateRing(axisIdx)
          }
        }
        prevPt = pt2D
      }
    }
    return bestRing
  }
  return null
}

private fun pointToSegmentDistance(p: Offset, a: Offset, b: Offset): Float {
  val abx = b.x - a.x
  val aby = b.y - a.y
  val lenSq = abx * abx + aby * aby
  if (lenSq < 1e-4f) return (p - a).getDistance()
  val t = (((p.x - a.x) * abx + (p.y - a.y) * aby) / lenSq).coerceIn(0f, 1f)
  val projX = a.x + abx * t
  val projY = a.y + aby * t
  return hypot((p.x - projX).toDouble(), (p.y - projY).toDouble()).toFloat()
}

private fun computeGizmoSpan(parts: List<RobloxInstance>, camDist: Float): Float {
  val partExtent =
    if (parts.size == 1) {
      val s = parts.first().size
      max(s.x, max(s.y, s.z)) * 0.65f
    } else {
      val aabb = ViewportMath3D.worldAabbForParts(parts)
      if (aabb != null) {
        val d = aabb.second - aabb.first
        max(d.x, max(d.y, d.z)) * 0.55f
      } else {
        2f
      }
    }
  return max(min(partExtent + 1.8f, camDist * 0.36f), camDist * 0.22f).coerceIn(3.2f, 28f)
}

private fun computeAxisHalfExtents(parts: List<RobloxInstance>): FloatArray {
  if (parts.size == 1) {
    val s = parts.first().size
    return floatArrayOf(s.x * 0.5f, s.y * 0.5f, s.z * 0.5f)
  }
  val aabb = ViewportMath3D.worldAabbForParts(parts) ?: return floatArrayOf(1f, 1f, 1f)
  val d = aabb.second - aabb.first
  return floatArrayOf(d.x * 0.5f, d.y * 0.5f, d.z * 0.5f)
}

private fun axisVector(basis: Basis3D, index: Int): Vector3 =
  when (index) {
    0 -> basis.right
    1 -> basis.up
    else -> basis.back
  }

private fun axisColor(index: Int): Color =
  when (index) {
    0 -> AXIS_COLOR_X
    1 -> AXIS_COLOR_Y
    else -> AXIS_COLOR_Z
  }

private fun orthogonalRefVector(axisDir: Vector3): Vector3 {
  val n = axisDir.normalized()
  val candidate = if (abs(n.y) < 0.9f) Vector3(0f, 1f, 0f) else Vector3(1f, 0f, 0f)
  return axisCross(n, candidate).normalized()
}

private fun axisCross(a: Vector3, b: Vector3): Vector3 =
  Vector3(a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x)

private fun sizeComponent(sz: Vector3, idx: Int): Float =
  when (idx) {
    0 -> sz.x
    1 -> sz.y
    else -> sz.z
  }

private fun withSizeComponent(sz: Vector3, idx: Int, v: Float): Vector3 =
  when (idx) {
    0 -> sz.copy(x = v)
    1 -> sz.copy(y = v)
    else -> sz.copy(z = v)
  }

private fun formatPartsLabel(parts: List<RobloxInstance>): String =
  if (parts.size == 1) parts.first().name else "${parts.size} parts"

private fun formatSigned(value: Float): String {
  val rounded = (value * 10f).roundToInt() / 10f
  return if (rounded >= 0f) "+$rounded" else "$rounded"
}

private fun formatFlyMult(mult: Float): String {
  val i = mult.toInt()
  return if (abs(mult - i) < 0.01f) "$i" else "$mult"
}
