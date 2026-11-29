package com.example.ui.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import com.example.engine.CsgGeometryOps
import com.example.engine.DataModelTreeOps
import com.example.engine.PartType
import com.example.engine.RobloxInstance
import com.example.engine.RobloxMaterial
import com.example.engine.SurfaceType
import com.example.engine.Vector3
import com.example.engine.ViewportMath3D
import com.example.engine.ViewportMath3D.dot
import com.example.engine.ViewportMath3D.normalized
import com.example.viewmodel.CameraState
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

data class GlLightingMeta(
  val clockTime: Float = 14.5f,
  val brightness: Float = 3f,
  val globalShadows: Boolean = true,
)

data class GlSceneSnapshot(
  val parts: List<RobloxInstance>,
  val camera: CameraState,
  val showShadows: Boolean,
  val clockTime: Float,
  val brightness: Float,
  val globalShadows: Boolean,
)

class StudioGlRenderer(
  private val onFpsMeasured: (Int) -> Unit,
) : GLSurfaceView.Renderer {

  @Volatile
  var sceneSnapshot: GlSceneSnapshot =
    GlSceneSnapshot(
      parts = emptyList(),
      camera = CameraState(),
      showShadows = true,
      clockTime = 14.5f,
      brightness = 3f,
      globalShadows = true,
    )

  private var widthPx = 1
  private var heightPx = 1

  private var skyProgram = 0
  private var partProgram = 0
  private var spawnTexId = 0
  private var instanceVbo = 0

  // Cached uniform locations (zero glGetUniformLocation calls per frame)
  private var skyUInvVp = -1
  private var skyUCamPos = -1
  private var skyUSunDir = -1
  private var skyUClock = -1

  private var partUVp = -1
  private var partUCamPos = -1
  private var partUSunDir = -1
  private var partUBrightness = -1
  private var partUClockTime = -1
  private var partUIsShadow = -1
  private var partUSpawnTex = -1

  private var skyQuadVbo: GlMesh? = null
  private var blockMesh: GlMesh? = null
  private var sphereMesh: GlMesh? = null
  private var cylinderMesh: GlMesh? = null
  private var wedgeMesh: GlMesh? = null
  private var cornerWedgeMesh: GlMesh? = null

  // Pre-allocated scratch buffers (zero per-frame heap allocations in steady state)
  private val viewMat = FloatArray(16)
  private val projMat = FloatArray(16)
  private val vpMat = FloatArray(16)
  private val invVp = FloatArray(16)
  private val rawModelMat = FloatArray(16)
  private val finalModelMat = FloatArray(16)
  private val shadowMat = FloatArray(16)

  private var instanceCapacity = 0
  private var instanceStaging = FloatArray(0)
  private var instanceBuffer: FloatBuffer? = null

  private val visibleScratch = ArrayList<RobloxInstance>(128)
  private val transparentScratch = ArrayList<RobloxInstance>(32)
  private val shadowScratch = ArrayList<RobloxInstance>(128)
  private val opaqueBuckets = Array(5) { ArrayList<RobloxInstance>(64) }
  private val shadowBuckets = Array(5) { ArrayList<RobloxInstance>(64) }
  private val transparentBuckets = Array(5) { ArrayList<RobloxInstance>(16) }

  private var fpsFrames = 0
  private var fpsLastTimeNs = System.nanoTime()

  override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
    GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    GLES30.glDepthFunc(GLES30.GL_LEQUAL)
    GLES30.glEnable(GLES30.GL_CULL_FACE)
    GLES30.glCullFace(GLES30.GL_BACK)

    skyProgram = compileProgram(SKY_VERT, SKY_FRAG)
    partProgram = compileProgram(PART_VERT, PART_FRAG)
    spawnTexId = createSpawnDecalTexture()

    skyUInvVp = GLES30.glGetUniformLocation(skyProgram, "uInvVp")
    skyUCamPos = GLES30.glGetUniformLocation(skyProgram, "uCamPos")
    skyUSunDir = GLES30.glGetUniformLocation(skyProgram, "uSunDir")
    skyUClock = GLES30.glGetUniformLocation(skyProgram, "uClockTime")

    partUVp = GLES30.glGetUniformLocation(partProgram, "uVp")
    partUCamPos = GLES30.glGetUniformLocation(partProgram, "uCamPos")
    partUSunDir = GLES30.glGetUniformLocation(partProgram, "uSunDir")
    partUBrightness = GLES30.glGetUniformLocation(partProgram, "uBrightness")
    partUClockTime = GLES30.glGetUniformLocation(partProgram, "uClockTime")
    partUIsShadow = GLES30.glGetUniformLocation(partProgram, "uIsShadow")
    partUSpawnTex = GLES30.glGetUniformLocation(partProgram, "uSpawnTex")

    val vboIds = IntArray(1)
    GLES30.glGenBuffers(1, vboIds, 0)
    instanceVbo = vboIds[0]
    ensureInstanceCapacity(128)

    skyQuadVbo = buildSkyQuad()
    blockMesh = buildBlockMesh(instanceVbo)
    sphereMesh = buildSphereMesh(18, 26, instanceVbo)
    cylinderMesh = buildCylinderMeshX(26, instanceVbo)
    wedgeMesh = buildWedgeMesh(instanceVbo)
    cornerWedgeMesh = buildCornerWedgeMesh(instanceVbo)
  }

  override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
    widthPx = max(1, width)
    heightPx = max(1, height)
    GLES30.glViewport(0, 0, widthPx, heightPx)
  }

  override fun onDrawFrame(gl: GL10?) {
    val prog = partProgram
    if (prog == 0 || skyProgram == 0) return

    val snap = sceneSnapshot
    GLES30.glClearColor(0.14f, 0.22f, 0.36f, 1f)
    GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

    ViewportMath3D.computeViewMatrixInto(snap.camera, viewMat)
    ViewportMath3D.computeProjectionMatrixInto(widthPx.toFloat(), heightPx.toFloat(), 70f, projMat)
    Matrix.multiplyMM(vpMat, 0, projMat, 0, viewMat, 0)
    Matrix.invertM(invVp, 0, vpMat, 0)

    val eye = ViewportMath3D.computeCameraEye(snap.camera)
    val lookTarget = snap.camera.target + snap.camera.shoulderOffset
    val camForward = (lookTarget - eye).normalized()
    val sunDir = computeSunDirection(snap.clockTime)

    // 1. Skybox Gradient + Sun Disc Pass
    drawSky(invVp, eye, sunDir, snap.clockTime)

    // 2. Prepare Instanced Part Shader
    GLES30.glUseProgram(prog)
    GLES30.glUniformMatrix4fv(partUVp, 1, false, vpMat, 0)
    GLES30.glUniform3f(partUCamPos, eye.x, eye.y, eye.z)
    GLES30.glUniform3f(partUSunDir, sunDir.x, sunDir.y, sunDir.z)
    GLES30.glUniform1f(partUBrightness, (snap.brightness / 3f).coerceIn(0.35f, 2.2f))
    GLES30.glUniform1f(partUClockTime, snap.clockTime)

    GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, spawnTexId)
    GLES30.glUniform1i(partUSpawnTex, 0)

    // Frustum/distance culling + bucket classification
    visibleScratch.clear()
    transparentScratch.clear()
    for (b in 0..4) {
      opaqueBuckets[b].clear()
      shadowBuckets[b].clear()
      transparentBuckets[b].clear()
    }

    val parts = snap.parts
    for (i in parts.indices) {
      val part = parts[i]
      if (part.transparency >= 0.99f) continue

      val toPart = part.position - eye
      val halfDiag = part.size.magnitude() * 0.55f
      val dist = toPart.magnitude()
      if (dist - halfDiag > 2400f) continue
      if (toPart.dot(camForward) + halfDiag < -2f) continue

      visibleScratch.add(part)
      val meshIdx = meshBucketIndex(part)
      if (part.transparency <= 0.01f) {
        opaqueBuckets[meshIdx].add(part)
      } else {
        transparentScratch.add(part)
      }
    }

    // 2a. Opaque Instanced Pass (1 glDrawElementsInstanced per mesh type)
    GLES30.glDisable(GLES30.GL_BLEND)
    GLES30.glDepthMask(true)
    GLES30.glUniform1i(partUIsShadow, 0)
    for (b in 0..4) {
      val batch = opaqueBuckets[b]
      if (batch.isNotEmpty()) {
        drawInstancedBatch(meshForBucket(b), batch, shadowMatrix = null)
      }
    }

    // 2b. Ground Shadows Instanced Pass (when View -> Shadows && Lighting.GlobalShadows)
    if (snap.showShadows && snap.globalShadows && sunDir.y > 0.08f) {
      computeGroundShadowMatrixInto(sunDir, groundY = 0.03f, out = shadowMat)
      shadowScratch.clear()
      for (i in visibleScratch.indices) {
        val part = visibleScratch[i]
        if (!part.castShadow) continue
        if (part.name == "Baseplate" || part.size.x > 400f) continue
        if (part.position.y + part.size.y * 0.5f <= 0.05f) continue
        shadowBuckets[meshBucketIndex(part)].add(part)
      }

      GLES30.glEnable(GLES30.GL_BLEND)
      GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
      GLES30.glDepthMask(false)
      GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
      GLES30.glPolygonOffset(-1f, -2f)
      GLES30.glUniform1i(partUIsShadow, 1)
      for (b in 0..4) {
        val batch = shadowBuckets[b]
        if (batch.isNotEmpty()) {
          drawInstancedBatch(meshForBucket(b), batch, shadowMatrix = shadowMat)
        }
      }
      GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
    }

    // 2c. Transparent Pass (back-to-front sorted by mesh/run)
    if (transparentScratch.isNotEmpty()) {
      transparentScratch.sortByDescending { (it.position - eye).magnitude() }
      GLES30.glEnable(GLES30.GL_BLEND)
      GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
      GLES30.glDepthMask(false)
      GLES30.glUniform1i(partUIsShadow, 0)
      // Preserve back-to-front ordering by grouping contiguous runs of the same mesh type
      var idx = 0
      while (idx < transparentScratch.size) {
        val runBucket = meshBucketIndex(transparentScratch[idx])
        val runList = transparentBuckets[runBucket]
        runList.clear()
        while (idx < transparentScratch.size && meshBucketIndex(transparentScratch[idx]) == runBucket) {
          runList.add(transparentScratch[idx])
          idx++
        }
        drawInstancedBatch(meshForBucket(runBucket), runList, shadowMatrix = null)
      }
    }

    GLES30.glDepthMask(true)
    GLES30.glDisable(GLES30.GL_BLEND)

    // Measure FPS
    fpsFrames++
    val nowNs = System.nanoTime()
    val elapsedNs = nowNs - fpsLastTimeNs
    if (elapsedNs >= 500_000_000L) {
      val fps = ((fpsFrames * 1_000_000_000.0) / elapsedNs).toInt().coerceIn(1, 120)
      fpsFrames = 0
      fpsLastTimeNs = nowNs
      onFpsMeasured(fps)
    }
  }

  fun release() {
    val progs = intArrayOf(skyProgram, partProgram)
    for (p in progs) {
      if (p != 0) GLES30.glDeleteProgram(p)
    }
    skyProgram = 0
    partProgram = 0

    if (spawnTexId != 0) {
      GLES30.glDeleteTextures(1, intArrayOf(spawnTexId), 0)
      spawnTexId = 0
    }
    if (instanceVbo != 0) {
      GLES30.glDeleteBuffers(1, intArrayOf(instanceVbo), 0)
      instanceVbo = 0
    }

    skyQuadVbo?.release(); skyQuadVbo = null
    blockMesh?.release(); blockMesh = null
    sphereMesh?.release(); sphereMesh = null
    cylinderMesh?.release(); cylinderMesh = null
    wedgeMesh?.release(); wedgeMesh = null
    cornerWedgeMesh?.release(); cornerWedgeMesh = null
  }

  private fun drawSky(invVp: FloatArray, eye: Vector3, sunDir: Vector3, clockTime: Float) {
    val mesh = skyQuadVbo ?: return
    GLES30.glDisable(GLES30.GL_DEPTH_TEST)
    GLES30.glDepthMask(false)
    GLES30.glUseProgram(skyProgram)
    GLES30.glUniformMatrix4fv(skyUInvVp, 1, false, invVp, 0)
    GLES30.glUniform3f(skyUCamPos, eye.x, eye.y, eye.z)
    GLES30.glUniform3f(skyUSunDir, sunDir.x, sunDir.y, sunDir.z)
    GLES30.glUniform1f(skyUClock, clockTime)
    mesh.drawSingle()
    GLES30.glDepthMask(true)
    GLES30.glEnable(GLES30.GL_DEPTH_TEST)
  }

  private fun drawInstancedBatch(
    mesh: GlMesh?,
    parts: List<RobloxInstance>,
    shadowMatrix: FloatArray?,
  ) {
    if (mesh == null || parts.isEmpty() || instanceVbo == 0) return
    val count = parts.size
    ensureInstanceCapacity(count)

    val staging = instanceStaging
    var off = 0
    for (i in 0 until count) {
      val part = parts[i]
      ViewportMath3D.partModelMatrixInto(rawModelMat, part.position, part.orientation, part.size)
      val modelArr =
        if (shadowMatrix != null) {
          Matrix.multiplyMM(finalModelMat, 0, shadowMatrix, 0, rawModelMat, 0)
          finalModelMat
        } else {
          rawModelMat
        }

      // mat4 iModel (16 floats)
      System.arraycopy(modelArr, 0, staging, off, 16)
      off += 16

      // vec4 iSizeAlpha
      staging[off++] = part.size.x
      staging[off++] = part.size.y
      staging[off++] = part.size.z
      staging[off++] = (1f - part.transparency).coerceIn(0.02f, 1f)

      // vec4 iColorRefl
      staging[off++] = part.color.r
      staging[off++] = part.color.g
      staging[off++] = part.color.b
      staging[off++] = part.reflectance.coerceIn(0f, 1f)

      // vec4 iMatSurf1
      staging[off++] = materialCode(part.material).toFloat()
      staging[off++] = surfaceCode(part.topSurface).toFloat()
      staging[off++] = surfaceCode(part.bottomSurface).toFloat()
      staging[off++] = surfaceCode(part.frontSurface).toFloat()

      // vec4 iSurf2Flags
      val gridTex = part.children.firstOrNull { it.className == "Texture" && it.transparency < 0.99f }
      val hasSpawnDecal =
        part.className == "SpawnLocation" ||
          part.children.any { it.className == "Decal" && (it.attributes["Texture"] ?: "").contains("SpawnLocation", true) }
      val isTruss = part.className == "TrussPart"
      val gridFace = normalIdFromFaceName(gridTex?.attributes?.get("Face"))
      val packedFlags =
        (if (hasSpawnDecal) 1 else 0) +
          (if (isTruss) 2 else 0) +
          (gridFace shl 2)

      staging[off++] = surfaceCode(part.backSurface).toFloat()
      staging[off++] = surfaceCode(part.leftSurface).toFloat()
      staging[off++] = surfaceCode(part.rightSurface).toFloat()
      staging[off++] = packedFlags.toFloat()

      // vec4 iTexParams: (gridIntensity, tileU, tileV, reserved)
      val gridIntensity =
        if (gridTex != null) ((1f - gridTex.transparency) * 2.5f).coerceIn(0.05f, 1.5f) else 0f
      val tileU = gridTex?.attributes?.get("StudsPerTileU")?.toFloatOrNull()?.coerceIn(0.25f, 64f) ?: 8f
      val tileV = gridTex?.attributes?.get("StudsPerTileV")?.toFloatOrNull()?.coerceIn(0.25f, 64f) ?: 8f
      staging[off++] = gridIntensity
      staging[off++] = tileU
      staging[off++] = tileV
      staging[off++] = 0f
    }

    val buf = instanceBuffer ?: return
    val floatCount = count * INSTANCE_STRIDE_FLOATS
    buf.clear()
    buf.put(staging, 0, floatCount)
    buf.position(0)

    GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instanceVbo)
    GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, floatCount * 4, buf, GLES30.GL_STREAM_DRAW)
    mesh.drawInstanced(count)
  }

  private fun ensureInstanceCapacity(requiredInstances: Int) {
    if (requiredInstances <= instanceCapacity && instanceBuffer != null) return
    val nextCap = max(requiredInstances, max(128, instanceCapacity * 2))
    val totalFloats = nextCap * INSTANCE_STRIDE_FLOATS
    instanceCapacity = nextCap
    instanceStaging = FloatArray(totalFloats)
    instanceBuffer =
      ByteBuffer.allocateDirect(totalFloats * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
  }

  private fun meshBucketIndex(part: RobloxInstance): Int =
    when {
      part.className == "WedgePart" || (part.className == "Part" && part.shape == PartType.Wedge) -> 1
      part.className == "CornerWedgePart" || (part.className == "Part" && part.shape == PartType.CornerWedge) -> 2
      part.className == "Part" && part.shape == PartType.Ball -> 3
      part.className == "Part" && part.shape == PartType.Cylinder -> 4
      else -> 0
    }

  private fun meshForBucket(bucket: Int): GlMesh? =
    when (bucket) {
      1 -> wedgeMesh
      2 -> cornerWedgeMesh
      3 -> sphereMesh
      4 -> cylinderMesh
      else -> blockMesh
    }

  private fun normalIdFromFaceName(face: String?): Int =
    when (face?.lowercase()) {
      "right" -> 0
      "top", null, "" -> 1
      "back" -> 2
      "left" -> 3
      "bottom" -> 4
      "front" -> 5
      else -> 1
    }

  private fun computeSunDirection(clockTime: Float): Vector3 {
    val angle = ((clockTime - 6f) / 24f) * (2f * PI.toFloat())
    val y = sin(angle).coerceAtLeast(0.18f)
    val xz = cos(angle)
    return Vector3(xz * 0.72f, y, 0.45f).normalized()
  }

  private fun computeGroundShadowMatrixInto(sunDir: Vector3, groundY: Float, out: FloatArray) {
    val d = sunDir.y.coerceAtLeast(0.15f)
    val lx = sunDir.x
    val ly = sunDir.y
    val lz = sunDir.z
    out[0] = ly / d; out[1] = 0f; out[2] = 0f; out[3] = 0f
    out[4] = -lx / d; out[5] = 0f; out[6] = -lz / d; out[7] = 0f
    out[8] = 0f; out[9] = 0f; out[10] = ly / d; out[11] = 0f
    out[12] = (lx * groundY) / d; out[13] = (ly * groundY) / d; out[14] = (lz * groundY) / d; out[15] = ly / d
  }

  private fun materialCode(mat: RobloxMaterial): Int =
    when (mat) {
      RobloxMaterial.SmoothPlastic -> 1
      RobloxMaterial.Neon -> 2
      RobloxMaterial.Wood, RobloxMaterial.WoodPlanks, RobloxMaterial.Planks -> 3
      RobloxMaterial.Marble, RobloxMaterial.Granite, RobloxMaterial.Limestone -> 4
      RobloxMaterial.Concrete, RobloxMaterial.Slate, RobloxMaterial.SmoothSlate, RobloxMaterial.Asphalt, RobloxMaterial.Rock, RobloxMaterial.Basalt, RobloxMaterial.Pavement, RobloxMaterial.Clay -> 5
      RobloxMaterial.Metal, RobloxMaterial.DiamondPlate, RobloxMaterial.Foil -> 6
      RobloxMaterial.Brick, RobloxMaterial.Masonry, RobloxMaterial.RoofingShingles, RobloxMaterial.CeramicTiles -> 7
      RobloxMaterial.Grass, RobloxMaterial.LeafyGrass -> 8
      RobloxMaterial.Glass, RobloxMaterial.Ice, RobloxMaterial.Glacier -> 9
      RobloxMaterial.Sand, RobloxMaterial.Ground, RobloxMaterial.Salt, RobloxMaterial.Sandstone, RobloxMaterial.Mud -> 10
      RobloxMaterial.Fabric, RobloxMaterial.Carpet, RobloxMaterial.Cardboard -> 11
      RobloxMaterial.CrackedLava -> 12
      RobloxMaterial.Cobblestone, RobloxMaterial.Pebble -> 13
      RobloxMaterial.CorrodedMetal, RobloxMaterial.Rust -> 14
      RobloxMaterial.ForceField -> 15
      RobloxMaterial.Snow -> 16
      else -> 0
    }

  private fun surfaceCode(surface: SurfaceType): Int =
    when (surface) {
      SurfaceType.Studs -> 1
      SurfaceType.Inlet -> 2
      SurfaceType.Universal -> 3
      SurfaceType.Weld, SurfaceType.Glue -> 4
      SurfaceType.Hinge -> 5
      SurfaceType.Motor -> 6
      else -> 0
    }

  private fun createSpawnDecalTexture(): Int {
    val size = 256
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    canvas.drawColor(android.graphics.Color.TRANSPARENT)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = android.graphics.Color.WHITE
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 14f
    canvas.drawCircle(size * 0.5f, size * 0.5f, size * 0.37f, paint)

    paint.style = Paint.Style.FILL
    val cx = size * 0.5f
    val cy = size * 0.5f
    val rOuter = size * 0.25f
    val rInner = size * 0.08f
    val star = Path().apply {
      moveTo(cx, cy - rOuter)
      lineTo(cx + rInner, cy - rInner)
      lineTo(cx + rOuter, cy)
      lineTo(cx + rInner, cy + rInner)
      lineTo(cx, cy + rOuter)
      lineTo(cx - rInner, cy + rInner)
      lineTo(cx - rOuter, cy)
      lineTo(cx - rInner, cy - rInner)
      close()
    }
    canvas.drawPath(star, paint)

    val ids = IntArray(1)
    GLES30.glGenTextures(1, ids, 0)
    val texId = ids[0]
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
    GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
    bmp.recycle()
    return texId
  }

  private fun buildSkyQuad(): GlMesh {
    val verts =
      floatArrayOf(
        -1f, -1f, 0f, 0f, 0f, 1f, 0f, 0f,
        1f, -1f, 0f, 0f, 0f, 1f, 1f, 0f,
        1f, 1f, 0f, 0f, 0f, 1f, 1f, 1f,
        -1f, 1f, 0f, 0f, 0f, 1f, 0f, 1f,
      )
    val indices = shortArrayOf(0, 1, 2, 0, 2, 3)
    return GlMesh.create(verts, indices, instanceVbo = 0)
  }

  private fun buildBlockMesh(instVbo: Int): GlMesh {
    val v = ArrayList<Float>(24 * 8)
    val idx = ArrayList<Short>(36)
    fun addFace(p0: Vector3, p1: Vector3, p2: Vector3, p3: Vector3, n: Vector3) {
      val base = (v.size / 8).toShort()
      fun put(p: Vector3, u: Float, w: Float) {
        v.add(p.x); v.add(p.y); v.add(p.z)
        v.add(n.x); v.add(n.y); v.add(n.z)
        v.add(u); v.add(w)
      }
      put(p0, 0f, 0f); put(p1, 1f, 0f); put(p2, 1f, 1f); put(p3, 0f, 1f)
      idx.add(base); idx.add((base + 1).toShort()); idx.add((base + 2).toShort())
      idx.add(base); idx.add((base + 2).toShort()); idx.add((base + 3).toShort())
    }
    val h = 0.5f
    addFace(Vector3(-h, h, h), Vector3(h, h, h), Vector3(h, h, -h), Vector3(-h, h, -h), Vector3(0f, 1f, 0f))
    addFace(Vector3(-h, -h, -h), Vector3(h, -h, -h), Vector3(h, -h, h), Vector3(-h, -h, h), Vector3(0f, -1f, 0f))
    addFace(Vector3(-h, -h, h), Vector3(h, -h, h), Vector3(h, h, h), Vector3(-h, h, h), Vector3(0f, 0f, 1f))
    addFace(Vector3(h, -h, -h), Vector3(-h, -h, -h), Vector3(-h, h, -h), Vector3(h, h, -h), Vector3(0f, 0f, -1f))
    addFace(Vector3(h, -h, h), Vector3(h, -h, -h), Vector3(h, h, -h), Vector3(h, h, h), Vector3(1f, 0f, 0f))
    addFace(Vector3(-h, -h, -h), Vector3(-h, -h, h), Vector3(-h, h, h), Vector3(-h, h, -h), Vector3(-1f, 0f, 0f))
    return GlMesh.create(v.toFloatArray(), idx.toShortArray(), instVbo)
  }

  private fun buildWedgeMesh(instVbo: Int): GlMesh {
    val v = ArrayList<Float>()
    val idx = ArrayList<Short>()
    fun addTri(a: Vector3, b: Vector3, c: Vector3, n: Vector3) {
      val base = (v.size / 8).toShort()
      fun put(p: Vector3, u: Float, w: Float) {
        v.add(p.x); v.add(p.y); v.add(p.z); v.add(n.x); v.add(n.y); v.add(n.z); v.add(u); v.add(w)
      }
      put(a, 0f, 0f); put(b, 1f, 0f); put(c, 0.5f, 1f)
      idx.add(base); idx.add((base + 1).toShort()); idx.add((base + 2).toShort())
    }
    fun addQuad(a: Vector3, b: Vector3, c: Vector3, d: Vector3, n: Vector3) {
      val base = (v.size / 8).toShort()
      fun put(p: Vector3, u: Float, w: Float) {
        v.add(p.x); v.add(p.y); v.add(p.z); v.add(n.x); v.add(n.y); v.add(n.z); v.add(u); v.add(w)
      }
      put(a, 0f, 0f); put(b, 1f, 0f); put(c, 1f, 1f); put(d, 0f, 1f)
      idx.add(base); idx.add((base + 1).toShort()); idx.add((base + 2).toShort())
      idx.add(base); idx.add((base + 2).toShort()); idx.add((base + 3).toShort())
    }
    val h = 0.5f
    addQuad(Vector3(-h, -h, -h), Vector3(h, -h, -h), Vector3(h, -h, h), Vector3(-h, -h, h), Vector3(0f, -1f, 0f))
    addQuad(Vector3(-h, -h, h), Vector3(h, -h, h), Vector3(h, h, h), Vector3(-h, h, h), Vector3(0f, 0f, 1f))
    val slopeN = Vector3(0f, 0.7071f, -0.7071f)
    addQuad(Vector3(h, -h, -h), Vector3(-h, -h, -h), Vector3(-h, h, h), Vector3(h, h, h), slopeN)
    addTri(Vector3(-h, -h, -h), Vector3(-h, -h, h), Vector3(-h, h, h), Vector3(-1f, 0f, 0f))
    addTri(Vector3(h, -h, h), Vector3(h, -h, -h), Vector3(h, h, h), Vector3(1f, 0f, 0f))
    return GlMesh.create(v.toFloatArray(), idx.toShortArray(), instVbo)
  }

  private fun buildCornerWedgeMesh(instVbo: Int): GlMesh {
    val v = ArrayList<Float>()
    val idx = ArrayList<Short>()
    fun addTri(a: Vector3, b: Vector3, c: Vector3) {
      val e1 = b - a
      val e2 = c - a
      val n =
        Vector3(
          e1.y * e2.z - e1.z * e2.y,
          e1.z * e2.x - e1.x * e2.z,
          e1.x * e2.y - e1.y * e2.x,
        ).normalized()
      val base = (v.size / 8).toShort()
      fun put(p: Vector3, u: Float, w: Float) {
        v.add(p.x); v.add(p.y); v.add(p.z); v.add(n.x); v.add(n.y); v.add(n.z); v.add(u); v.add(w)
      }
      put(a, 0f, 0f); put(b, 1f, 0f); put(c, 0.5f, 1f)
      idx.add(base); idx.add((base + 1).toShort()); idx.add((base + 2).toShort())
    }
    val h = 0.5f
    val apex = Vector3(h, h, h)
    val b0 = Vector3(-h, -h, -h)
    val b1 = Vector3(h, -h, -h)
    val b2 = Vector3(h, -h, h)
    val b3 = Vector3(-h, -h, h)
    addTri(b0, b1, b2)
    addTri(b0, b2, b3)
    addTri(b0, b3, apex)
    addTri(b3, b2, apex)
    addTri(b2, b1, apex)
    addTri(b1, b0, apex)
    return GlMesh.create(v.toFloatArray(), idx.toShortArray(), instVbo)
  }

  private fun buildSphereMesh(stacks: Int, slices: Int, instVbo: Int): GlMesh {
    val v = ArrayList<Float>()
    val idx = ArrayList<Short>()
    for (i in 0..stacks) {
      val phi = PI * i / stacks
      val sinPhi = sin(phi).toFloat()
      val cosPhi = cos(phi).toFloat()
      for (j in 0..slices) {
        val theta = 2.0 * PI * j / slices
        val x = sinPhi * cos(theta).toFloat()
        val y = cosPhi
        val z = sinPhi * sin(theta).toFloat()
        v.add(x * 0.5f); v.add(y * 0.5f); v.add(z * 0.5f)
        v.add(x); v.add(y); v.add(z)
        v.add(j.toFloat() / slices); v.add(i.toFloat() / stacks)
      }
    }
    val stride = slices + 1
    for (i in 0 until stacks) {
      for (j in 0 until slices) {
        val a = (i * stride + j).toShort()
        val b = ((i + 1) * stride + j).toShort()
        val c = ((i + 1) * stride + j + 1).toShort()
        val d = (i * stride + j + 1).toShort()
        idx.add(a); idx.add(d); idx.add(b)
        idx.add(b); idx.add(d); idx.add(c)
      }
    }
    return GlMesh.create(v.toFloatArray(), idx.toShortArray(), instVbo)
  }

  private fun buildCylinderMeshX(segments: Int, instVbo: Int): GlMesh {
    val v = ArrayList<Float>()
    val idx = ArrayList<Short>()
    fun put(px: Float, py: Float, pz: Float, nx: Float, ny: Float, nz: Float, u: Float, w: Float) {
      v.add(px); v.add(py); v.add(pz); v.add(nx); v.add(ny); v.add(nz); v.add(u); v.add(w)
    }
    val sideStart = 0
    for (i in 0..segments) {
      val t = 2.0 * PI * i / segments
      val ny = cos(t).toFloat()
      val nz = sin(t).toFloat()
      val py = ny * 0.5f
      val pz = nz * 0.5f
      val u = i.toFloat() / segments
      put(-0.5f, py, pz, 0f, ny, nz, u, 0f)
      put(0.5f, py, pz, 0f, ny, nz, u, 1f)
    }
    for (i in 0 until segments) {
      val b0 = (sideStart + i * 2).toShort()
      val b1 = (sideStart + i * 2 + 1).toShort()
      val b2 = (sideStart + (i + 1) * 2).toShort()
      val b3 = (sideStart + (i + 1) * 2 + 1).toShort()
      idx.add(b0); idx.add(b2); idx.add(b1)
      idx.add(b2); idx.add(b3); idx.add(b1)
    }
    val rightCenter = (v.size / 8).toShort()
    put(0.5f, 0f, 0f, 1f, 0f, 0f, 0.5f, 0.5f)
    for (i in 0..segments) {
      val t = 2.0 * PI * i / segments
      val ny = cos(t).toFloat()
      val nz = sin(t).toFloat()
      put(0.5f, ny * 0.5f, nz * 0.5f, 1f, 0f, 0f, 0.5f + ny * 0.5f, 0.5f + nz * 0.5f)
    }
    for (i in 0 until segments) {
      idx.add(rightCenter)
      idx.add((rightCenter + 1 + i).toShort())
      idx.add((rightCenter + 1 + i + 1).toShort())
    }
    val leftCenter = (v.size / 8).toShort()
    put(-0.5f, 0f, 0f, -1f, 0f, 0f, 0.5f, 0.5f)
    for (i in 0..segments) {
      val t = 2.0 * PI * i / segments
      val ny = cos(t).toFloat()
      val nz = sin(t).toFloat()
      put(-0.5f, ny * 0.5f, nz * 0.5f, -1f, 0f, 0f, 0.5f + ny * 0.5f, 0.5f + nz * 0.5f)
    }
    for (i in 0 until segments) {
      idx.add(leftCenter)
      idx.add((leftCenter + 1 + i + 1).toShort())
      idx.add((leftCenter + 1 + i).toShort())
    }
    return GlMesh.create(v.toFloatArray(), idx.toShortArray(), instVbo)
  }

  private fun compileProgram(vertSrc: String, fragSrc: String): Int {
    val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertSrc)
    val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragSrc)
    val prog = GLES30.glCreateProgram()
    GLES30.glAttachShader(prog, vs)
    GLES30.glAttachShader(prog, fs)
    GLES30.glLinkProgram(prog)
    GLES30.glDeleteShader(vs)
    GLES30.glDeleteShader(fs)
    return prog
  }

  private fun compileShader(type: Int, src: String): Int {
    val s = GLES30.glCreateShader(type)
    GLES30.glShaderSource(s, src)
    GLES30.glCompileShader(s)
    return s
  }

  private class GlMesh(
    private val vao: Int,
    private val vbo: Int,
    private val ibo: Int,
    private val indexCount: Int,
  ) {
    fun drawSingle() {
      GLES30.glBindVertexArray(vao)
      GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
      GLES30.glBindVertexArray(0)
    }

    fun drawInstanced(instanceCount: Int) {
      GLES30.glBindVertexArray(vao)
      GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_SHORT, 0, instanceCount)
      GLES30.glBindVertexArray(0)
    }

    fun release() {
      GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
      GLES30.glDeleteBuffers(2, intArrayOf(vbo, ibo), 0)
    }

    companion object {
      fun create(verts: FloatArray, indices: ShortArray, instanceVbo: Int): GlMesh {
        val vb: FloatBuffer =
          ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(verts); position(0)
          }
        val ib: ShortBuffer =
          ByteBuffer.allocateDirect(indices.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().apply {
            put(indices); position(0)
          }
        val vaos = IntArray(1)
        val bufs = IntArray(2)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(2, bufs, 0)

        val vao = vaos[0]
        val vbo = bufs[0]
        val ibo = bufs[1]

        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, verts.size * 4, vb, GLES30.GL_STATIC_DRAW)

        val stride = 8 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices.size * 2, ib, GLES30.GL_STATIC_DRAW)

        if (instanceVbo != 0) {
          GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instanceVbo)
          val instStride = INSTANCE_STRIDE_BYTES
          for (loc in 3..11) {
            val byteOffset = (loc - 3) * 16
            GLES30.glEnableVertexAttribArray(loc)
            GLES30.glVertexAttribPointer(loc, 4, GLES30.GL_FLOAT, false, instStride, byteOffset)
            GLES30.glVertexAttribDivisor(loc, 1)
          }
        }

        GLES30.glBindVertexArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        return GlMesh(vao, vbo, ibo, indices.size)
      }
    }
  }

  companion object {
    private const val INSTANCE_STRIDE_FLOATS = 36
    private const val INSTANCE_STRIDE_BYTES = INSTANCE_STRIDE_FLOATS * 4

    fun prepareScenePartsAndLighting(
      services: List<RobloxInstance>,
      hiddenPartIds: Set<String> = emptySet(),
    ): Pair<List<RobloxInstance>, GlLightingMeta> {
      val lighting = DataModelTreeOps.findService(services, "Lighting")
      val meta =
        GlLightingMeta(
          clockTime = lighting?.attributes?.get("ClockTime")?.toFloatOrNull() ?: 14.5f,
          brightness = lighting?.attributes?.get("Brightness")?.toFloatOrNull() ?: 3f,
          globalShadows = lighting?.attributes?.get("GlobalShadows")?.toBooleanStrictOrNull() ?: true,
        )
      val expandedParts =
        DataModelTreeOps.collectAllParts(services)
          .filterNot { it.id in hiddenPartIds }
          .flatMap { part -> CsgGeometryOps.expandForRender(part) }
      return expandedParts to meta
    }

    fun buildSnapshot(
      expandedParts: List<RobloxInstance>,
      lightingMeta: GlLightingMeta,
      camera: CameraState,
      showShadows: Boolean,
    ): GlSceneSnapshot =
      GlSceneSnapshot(
        parts = expandedParts,
        camera = camera,
        showShadows = showShadows,
        clockTime = lightingMeta.clockTime,
        brightness = lightingMeta.brightness,
        globalShadows = lightingMeta.globalShadows,
      )

    fun buildSnapshot(
      services: List<RobloxInstance>,
      camera: CameraState,
      showShadows: Boolean,
      hiddenPartIds: Set<String> = emptySet(),
    ): GlSceneSnapshot {
      val (parts, meta) = prepareScenePartsAndLighting(services, hiddenPartIds)
      return buildSnapshot(parts, meta, camera, showShadows)
    }

    private const val SKY_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
out vec2 vNdc;
void main() {
  vNdc = aPos.xy;
  gl_Position = vec4(aPos.xy, 0.999, 1.0);
}
"""

    private const val SKY_FRAG = """#version 300 es
precision highp float;
in vec2 vNdc;
uniform mat4 uInvVp;
uniform vec3 uCamPos;
uniform vec3 uSunDir;
uniform float uClockTime;
out vec4 fragColor;

float hash21(vec2 p) {
  p = fract(p * vec2(123.34, 456.21));
  p += dot(p, p + 45.32);
  return fract(p.x * p.y);
}

void main() {
  vec4 farPt = uInvVp * vec4(vNdc, 1.0, 1.0);
  vec3 worldFar = farPt.xyz / max(0.0001, farPt.w);
  vec3 dir = normalize(worldFar - uCamPos);

  float dayFactor = clamp(1.0 - abs(uClockTime - 12.5) / 6.5, 0.0, 1.0);
  vec3 dayZenith = vec3(0.24, 0.49, 0.85);
  vec3 dayHorizon = vec3(0.72, 0.84, 0.96);
  vec3 nightZenith = vec3(0.04, 0.07, 0.16);
  vec3 nightHorizon = vec3(0.11, 0.16, 0.28);

  vec3 zenith = mix(nightZenith, dayZenith, dayFactor);
  vec3 horizon = mix(nightHorizon, dayHorizon, dayFactor);
  float h = clamp(dir.y * 0.85 + 0.15, 0.0, 1.0);
  vec3 sky = mix(horizon, zenith, pow(h, 0.65));

  float sunDot = max(dot(dir, normalize(uSunDir)), 0.0);
  sky += vec3(1.0, 0.95, 0.82) * pow(sunDot, 160.0) * 1.1;
  sky += vec3(1.0, 0.88, 0.68) * pow(sunDot, 14.0) * 0.22 * dayFactor;

  if (dayFactor < 0.35 && dir.y > 0.05) {
    float s = hash21(floor(dir.xz * 260.0));
    if (s > 0.9965) {
      sky += vec3(0.85) * (1.0 - dayFactor * 2.5);
    }
  }
  fragColor = vec4(sky, 1.0);
}
"""

    private const val PART_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;

layout(location = 3) in vec4 iModel0;
layout(location = 4) in vec4 iModel1;
layout(location = 5) in vec4 iModel2;
layout(location = 6) in vec4 iModel3;
layout(location = 7) in vec4 iSizeAlpha;
layout(location = 8) in vec4 iColorRefl;
layout(location = 9) in vec4 iMatSurf1;
layout(location = 10) in vec4 iSurf2Flags;
layout(location = 11) in vec4 iTexParams;

uniform mat4 uVp;

out vec3 vWorldPos;
out vec3 vWorldNormal;
out vec3 vLocalPos;
out vec3 vLocalNormal;
out vec2 vUv;
flat out vec4 vSizeAlpha;
flat out vec4 vColorRefl;
flat out ivec4 vMatSurf1;
flat out ivec4 vSurf2Flags;
flat out vec4 vTexParams;

void main() {
  mat4 modelMat = mat4(iModel0, iModel1, iModel2, iModel3);
  vec4 wp = modelMat * vec4(aPos, 1.0);
  vWorldPos = wp.xyz;
  mat3 normalMat = transpose(inverse(mat3(modelMat)));
  vWorldNormal = normalize(normalMat * aNormal);
  vLocalPos = aPos * iSizeAlpha.xyz;
  vLocalNormal = aNormal;
  vUv = aUv;
  vSizeAlpha = iSizeAlpha;
  vColorRefl = iColorRefl;
  vMatSurf1 = ivec4(iMatSurf1 + 0.5);
  vSurf2Flags = ivec4(iSurf2Flags + 0.5);
  vTexParams = iTexParams;
  gl_Position = uVp * wp;
}
"""

    private const val PART_FRAG = """#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vWorldNormal;
in vec3 vLocalPos;
in vec3 vLocalNormal;
in vec2 vUv;
flat in vec4 vSizeAlpha;
flat in vec4 vColorRefl;
flat in ivec4 vMatSurf1;
flat in ivec4 vSurf2Flags;
flat in vec4 vTexParams;

uniform vec3 uCamPos;
uniform vec3 uSunDir;
uniform float uBrightness;
uniform float uClockTime;
uniform int uIsShadow;
uniform sampler2D uSpawnTex;

out vec4 fragColor;

float hash2(vec2 p) {
  return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
}

float noise2(vec2 p) {
  vec2 i = floor(p);
  vec2 f = fract(p);
  vec2 u = f * f * (3.0 - 2.0 * f);
  return mix(
    mix(hash2(i), hash2(i + vec2(1.0, 0.0)), u.x),
    mix(hash2(i + vec2(0.0, 1.0)), hash2(i + vec2(1.0, 1.0)), u.x),
    u.y
  );
}

vec2 getStudCoords() {
  vec3 an = abs(vLocalNormal);
  if (an.y >= an.x && an.y >= an.z) return vLocalPos.xz;
  if (an.x >= an.y && an.x >= an.z) return vLocalPos.zy;
  return vLocalPos.xy;
}

int currentFaceNormalId() {
  vec3 an = abs(vLocalNormal);
  if (an.y >= an.x && an.y >= an.z) return (vLocalNormal.y > 0.0) ? 1 : 4; // Top : Bottom
  if (an.z >= an.x && an.z >= an.y) return (vLocalNormal.z > 0.0) ? 5 : 2; // Front : Back
  return (vLocalNormal.x > 0.0) ? 0 : 3; // Right : Left
}

void main() {
  if (uIsShadow == 1) {
    fragColor = vec4(0.03, 0.05, 0.10, 0.28);
    return;
  }

  vec3 N = normalize(vWorldNormal);
  vec3 V = normalize(uCamPos - vWorldPos);
  vec3 L = normalize(uSunDir);
  vec2 studUv = getStudCoords();

  vec3 albedo = vColorRefl.rgb;
  float outAlpha = vSizeAlpha.w;
  float reflectance = vColorRefl.w;
  int matCode = vMatSurf1.x;
  float specPower = 36.0;
  float specStrength = 0.28;
  float emissive = 0.0;

  if (matCode == 1) {
    specPower = 64.0; specStrength = 0.42;
  } else if (matCode == 2) {
    emissive = 0.85; specStrength = 0.1;
  } else if (matCode == 3) {
    float grain = sin(studUv.x * 5.0 + noise2(studUv * 2.0) * 3.5) * 0.5 + 0.5;
    albedo *= mix(0.84, 1.08, grain);
    specStrength = 0.12;
  } else if (matCode == 4) {
    float vein = abs(sin(studUv.x * 1.7 + studUv.y * 1.1 + noise2(studUv * 1.4) * 4.5));
    albedo = mix(albedo * 1.14, albedo * 0.78, smoothstep(0.65, 0.98, vein));
    specPower = 72.0; specStrength = 0.48;
  } else if (matCode == 5) {
    float n = noise2(studUv * 3.2) * 0.65 + noise2(studUv * 9.5) * 0.35;
    albedo *= mix(0.82, 1.08, n);
    specStrength = 0.08;
  } else if (matCode == 6) {
    float sheen = noise2(studUv * 4.0);
    albedo *= mix(0.92, 1.10, sheen);
    specPower = 90.0; specStrength = 0.72;
  } else if (matCode == 7) {
    float row = floor(studUv.y * 1.4);
    float bx = fract(studUv.x * 0.7 + mod(row, 2.0) * 0.5);
    float by = fract(studUv.y * 1.4);
    float mortar = step(0.07, bx) * step(0.11, by);
    albedo = mix(albedo * 0.65, albedo, mortar);
    specStrength = 0.10;
  } else if (matCode == 8) {
    float g = noise2(studUv * 6.0);
    albedo *= mix(0.80, 1.12, g);
    specStrength = 0.05;
  } else if (matCode == 9) {
    specPower = 110.0; specStrength = 0.85;
  } else if (matCode == 10) {
    float grain = noise2(studUv * 14.0);
    albedo *= mix(0.88, 1.10, grain);
    specStrength = 0.04;
  } else if (matCode == 11) {
    float weave = sin(studUv.x * 16.0) * sin(studUv.y * 16.0) * 0.5 + 0.5;
    albedo *= mix(0.86, 1.06, weave);
    specStrength = 0.03;
  } else if (matCode == 12) {
    float crack = abs(noise2(studUv * 2.5) - 0.5);
    float glowMask = 1.0 - smoothstep(0.03, 0.11, crack);
    albedo = mix(albedo * 0.25, vec3(1.0, 0.35, 0.05), glowMask);
    emissive = glowMask * 0.95;
  } else if (matCode == 13) {
    float cell = noise2(floor(studUv * 2.5) * 3.7);
    albedo *= mix(0.75, 1.12, cell);
    specStrength = 0.12;
  } else if (matCode == 14) {
    float rust = noise2(studUv * 2.8);
    albedo = mix(albedo, vec3(0.55, 0.28, 0.14), smoothstep(0.45, 0.80, rust) * 0.65);
    specStrength = 0.25;
  } else if (matCode == 15) {
    float fresnel = pow(1.0 - max(dot(N, V), 0.0), 2.0);
    emissive = 0.45 + fresnel * 0.75;
    outAlpha = clamp(outAlpha * (0.35 + fresnel * 0.65), 0.15, 0.95);
  } else if (matCode == 16) {
    float sparkle = step(0.92, hash2(floor(studUv * 10.0)));
    albedo = mix(albedo * 1.04, vec3(1.0), 0.25 + sparkle * 0.4);
    specStrength = 0.32;
  }

  int packedFlags = vSurf2Flags.w;
  bool hasSpawnDecal = (packedFlags & 1) != 0;
  bool isTruss = (packedFlags & 2) != 0;
  int texFaceId = (packedFlags >> 2) & 7;
  int faceId = currentFaceNormalId();

  // Child Texture grid overlay (honors presence/removal, Transparency, StudsPerTileU/V, Face)
  float gridIntensity = vTexParams.x;
  if (gridIntensity > 0.01 && faceId == texFaceId) {
    float tileU = max(0.25, vTexParams.y);
    float tileV = max(0.25, vTexParams.z);
    vec2 cellMajor = abs(fract(vec2(studUv.x / tileU, studUv.y / tileV)) - 0.5);
    float majorLine = 1.0 - smoothstep(0.008, 0.022, min(cellMajor.x, cellMajor.y));
    vec2 cell1 = abs(fract(studUv) - 0.5);
    float minorLine = 1.0 - smoothstep(0.02, 0.05, min(cell1.x, cell1.y));
    albedo = mix(albedo, albedo * 0.86, minorLine * 0.55 * clamp(gridIntensity, 0.0, 1.2));
    albedo = mix(albedo, albedo * 0.64, majorLine * 0.82 * clamp(gridIntensity, 0.0, 1.2));
  }

  int surf = 0;
  if (faceId == 1) surf = vMatSurf1.y; // Top
  else if (faceId == 4) surf = vMatSurf1.z; // Bottom
  else if (faceId == 5) surf = vMatSurf1.w; // Front
  else if (faceId == 2) surf = vSurf2Flags.x; // Back
  else if (faceId == 3) surf = vSurf2Flags.y; // Left
  else surf = vSurf2Flags.z; // Right

  if (surf == 1) {
    vec2 f = fract(studUv) - 0.5;
    float d = length(f);
    float studRim = smoothstep(0.28, 0.24, d) - smoothstep(0.24, 0.19, d);
    float studTop = smoothstep(0.24, 0.20, d);
    albedo *= 1.0 + studTop * 0.11 - studRim * 0.22;
  } else if (surf == 2) {
    vec2 f = abs(fract(studUv) - 0.5);
    float hole = smoothstep(0.29, 0.24, max(f.x, f.y));
    albedo *= 1.0 - hole * 0.24;
  } else if (surf == 3) {
    float checker = mod(floor(studUv.x) + floor(studUv.y), 2.0);
    if (checker < 0.5) {
      float studTop = smoothstep(0.24, 0.20, length(fract(studUv) - 0.5));
      albedo *= 1.0 + studTop * 0.12;
    } else {
      vec2 f = abs(fract(studUv) - 0.5);
      float hole = smoothstep(0.28, 0.24, max(f.x, f.y));
      albedo *= 1.0 - hole * 0.22;
    }
  } else if (surf == 4) {
    vec2 f = fract(studUv) - 0.5;
    float crossMask = 1.0 - step(0.08, min(abs(f.x - f.y), abs(f.x + f.y)));
    albedo = mix(albedo, albedo * 0.62, crossMask * 0.65);
  } else if (surf == 5) {
    float dCenter = length(vUv - 0.5);
    if (dCenter < 0.22) {
      albedo = mix(vec3(0.95, 0.80, 0.14), vec3(0.65, 0.50, 0.05), smoothstep(0.14, 0.22, dCenter));
    }
  } else if (surf == 6) {
    float dCenter = length(vUv - 0.5);
    if (dCenter < 0.26) {
      if (dCenter > 0.15) albedo = vec3(0.66, 0.69, 0.74);
      else albedo = vec3(0.32, 0.35, 0.40);
    }
  }

  if (isTruss) {
    vec2 f = fract(studUv * 0.5);
    float frame = step(0.14, f.x) * step(f.x, 0.86) * step(0.14, f.y) * step(f.y, 0.86);
    float diag = min(abs(f.x - f.y), abs(f.x + f.y - 1.0));
    float bar = 1.0 - step(0.10, diag);
    if (frame > 0.5 && bar < 0.5) {
      albedo *= 0.24;
    }
  }

  if (hasSpawnDecal && vLocalNormal.y > 0.75) {
    vec4 decalSample = texture(uSpawnTex, vUv);
    albedo = mix(albedo, decalSample.rgb, decalSample.a * 0.92);
  }

  float dayFactor = clamp(1.0 - abs(uClockTime - 12.5) / 6.5, 0.15, 1.0);
  float hemi = N.y * 0.5 + 0.5;
  vec3 ambient = mix(vec3(0.26, 0.28, 0.34), vec3(0.42, 0.48, 0.58), hemi) * (0.65 + 0.35 * dayFactor);
  float ndl = max(dot(N, L), 0.0);
  vec3 diffuse = vec3(1.0, 0.97, 0.92) * ndl * 0.68 * uBrightness * dayFactor;
  vec3 H = normalize(L + V);
  float spec = pow(max(dot(N, H), 0.0), specPower) * specStrength * step(0.01, ndl);

  vec3 lit = albedo * (ambient + diffuse) + vec3(spec) + albedo * emissive;

  if (reflectance > 0.01) {
    vec3 R = reflect(-V, N);
    float rH = clamp(R.y * 0.8 + 0.2, 0.0, 1.0);
    vec3 envSky = mix(vec3(0.72, 0.84, 0.96), vec3(0.24, 0.49, 0.85), rH);
    lit = mix(lit, envSky, clamp(reflectance * 0.78, 0.0, 0.9));
  }

  float dist = length(vWorldPos - uCamPos);
  float fogFactor = clamp((dist - 420.0) / 1400.0, 0.0, 0.85);
  vec3 fogColor = mix(vec3(0.11, 0.16, 0.28), vec3(0.72, 0.84, 0.96), dayFactor);
  vec3 finalRgb = mix(lit, fogColor, fogFactor);

  fragColor = vec4(clamp(finalRgb, 0.0, 1.0), outAlpha);
}
"""
  }
}
