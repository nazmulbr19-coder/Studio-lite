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
import kotlin.math.min
import kotlin.math.sin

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

  private lateinit var skyQuadVbo: GlMesh
  private lateinit var blockMesh: GlMesh
  private lateinit var sphereMesh: GlMesh
  private lateinit var cylinderMesh: GlMesh
  private lateinit var wedgeMesh: GlMesh
  private lateinit var cornerWedgeMesh: GlMesh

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

    skyQuadVbo = buildSkyQuad()
    blockMesh = buildBlockMesh()
    sphereMesh = buildSphereMesh(18, 26)
    cylinderMesh = buildCylinderMeshX(26)
    wedgeMesh = buildWedgeMesh()
    cornerWedgeMesh = buildCornerWedgeMesh()
  }

  override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
    widthPx = max(1, width)
    heightPx = max(1, height)
    GLES30.glViewport(0, 0, widthPx, heightPx)
  }

  override fun onDrawFrame(gl: GL10?) {
    val snap = sceneSnapshot
    GLES30.glClearColor(0.14f, 0.22f, 0.36f, 1f)
    GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

    val viewMat = ViewportMath3D.computeViewMatrix(snap.camera)
    val projMat = ViewportMath3D.computeProjectionMatrix(widthPx.toFloat(), heightPx.toFloat(), 70f)
    val vpMat = FloatArray(16)
    Matrix.multiplyMM(vpMat, 0, projMat, 0, viewMat, 0)
    val invVp = FloatArray(16)
    Matrix.invertM(invVp, 0, vpMat, 0)

    val eye = ViewportMath3D.computeCameraEye(snap.camera)
    val sunDir = computeSunDirection(snap.clockTime)

    // 1. Skybox Gradient + Sun Disc Pass
    drawSky(invVp, eye, sunDir, snap.clockTime)

    // 2. Prepare Part Shader
    GLES30.glUseProgram(partProgram)
    val uMvp = GLES30.glGetUniformLocation(partProgram, "uMvp")
    val uModel = GLES30.glGetUniformLocation(partProgram, "uModel")
    val uSize = GLES30.glGetUniformLocation(partProgram, "uSize")
    val uColor = GLES30.glGetUniformLocation(partProgram, "uColor")
    val uAlpha = GLES30.glGetUniformLocation(partProgram, "uAlpha")
    val uReflectance = GLES30.glGetUniformLocation(partProgram, "uReflectance")
    val uMaterialCode = GLES30.glGetUniformLocation(partProgram, "uMaterialCode")
    val uSurfacesYFB = GLES30.glGetUniformLocation(partProgram, "uSurfacesYFB")
    val uSurfacesBLR = GLES30.glGetUniformLocation(partProgram, "uSurfacesBLR")
    val uFlags = GLES30.glGetUniformLocation(partProgram, "uFlags")
    val uCamPos = GLES30.glGetUniformLocation(partProgram, "uCamPos")
    val uSunDir = GLES30.glGetUniformLocation(partProgram, "uSunDir")
    val uBrightness = GLES30.glGetUniformLocation(partProgram, "uBrightness")
    val uClockTime = GLES30.glGetUniformLocation(partProgram, "uClockTime")
    val uIsShadow = GLES30.glGetUniformLocation(partProgram, "uIsShadow")
    val uSpawnTex = GLES30.glGetUniformLocation(partProgram, "uSpawnTex")

    GLES30.glUniform3f(uCamPos, eye.x, eye.y, eye.z)
    GLES30.glUniform3f(uSunDir, sunDir.x, sunDir.y, sunDir.z)
    GLES30.glUniform1f(uBrightness, (snap.brightness / 3f).coerceIn(0.35f, 2.2f))
    GLES30.glUniform1f(uClockTime, snap.clockTime)

    GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, spawnTexId)
    GLES30.glUniform1i(uSpawnTex, 0)

    val visibleParts = snap.parts.filter { it.transparency < 0.99f }
    val opaqueParts = visibleParts.filter { it.transparency <= 0.01f }
    val transparentParts =
      visibleParts
        .filter { it.transparency > 0.01f }
        .sortedByDescending { (it.position - eye).magnitude() }

    // 2a. Opaque Pass
    GLES30.glDisable(GLES30.GL_BLEND)
    GLES30.glDepthMask(true)
    GLES30.glUniform1i(uIsShadow, 0)

    for (part in opaqueParts) {
      drawSinglePart(
        part = part,
        vpMat = vpMat,
        uMvp = uMvp,
        uModel = uModel,
        uSize = uSize,
        uColor = uColor,
        uAlpha = uAlpha,
        uReflectance = uReflectance,
        uMaterialCode = uMaterialCode,
        uSurfacesYFB = uSurfacesYFB,
        uSurfacesBLR = uSurfacesBLR,
        uFlags = uFlags,
        shadowMatrix = null,
      )
    }

    // 2b. Ground Shadows Pass (when View -> Shadows && Lighting.GlobalShadows)
    if (snap.showShadows && snap.globalShadows && sunDir.y > 0.08f) {
      val shadowMat = computeGroundShadowMatrix(sunDir, groundY = 0.03f)
      GLES30.glEnable(GLES30.GL_BLEND)
      GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
      GLES30.glDepthMask(false)
      GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
      GLES30.glPolygonOffset(-1f, -2f)
      GLES30.glUniform1i(uIsShadow, 1)

      for (part in visibleParts) {
        if (!part.castShadow) continue
        if (part.name == "Baseplate" || part.size.x > 400f) continue
        if (part.position.y + part.size.y * 0.5f <= 0.05f) continue
        drawSinglePart(
          part = part,
          vpMat = vpMat,
          uMvp = uMvp,
          uModel = uModel,
          uSize = uSize,
          uColor = uColor,
          uAlpha = uAlpha,
          uReflectance = uReflectance,
          uMaterialCode = uMaterialCode,
          uSurfacesYFB = uSurfacesYFB,
          uSurfacesBLR = uSurfacesBLR,
          uFlags = uFlags,
          shadowMatrix = shadowMat,
        )
      }
      GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
    }

    // 2c. Transparent Pass (Glass, ForceField, NegateOperation, etc.)
    if (transparentParts.isNotEmpty()) {
      GLES30.glEnable(GLES30.GL_BLEND)
      GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
      GLES30.glDepthMask(false)
      GLES30.glUniform1i(uIsShadow, 0)
      for (part in transparentParts) {
        drawSinglePart(
          part = part,
          vpMat = vpMat,
          uMvp = uMvp,
          uModel = uModel,
          uSize = uSize,
          uColor = uColor,
          uAlpha = uAlpha,
          uReflectance = uReflectance,
          uMaterialCode = uMaterialCode,
          uSurfacesYFB = uSurfacesYFB,
          uSurfacesBLR = uSurfacesBLR,
          uFlags = uFlags,
          shadowMatrix = null,
        )
      }
      GLES30.glDepthMask(true)
      GLES30.glDisable(GLES30.GL_BLEND)
    }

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

  private fun drawSky(invVp: FloatArray, eye: Vector3, sunDir: Vector3, clockTime: Float) {
    GLES30.glDisable(GLES30.GL_DEPTH_TEST)
    GLES30.glDepthMask(false)
    GLES30.glUseProgram(skyProgram)
    val uInvVp = GLES30.glGetUniformLocation(skyProgram, "uInvVp")
    val uCamPos = GLES30.glGetUniformLocation(skyProgram, "uCamPos")
    val uSunDir = GLES30.glGetUniformLocation(skyProgram, "uSunDir")
    val uClock = GLES30.glGetUniformLocation(skyProgram, "uClockTime")
    GLES30.glUniformMatrix4fv(uInvVp, 1, false, invVp, 0)
    GLES30.glUniform3f(uCamPos, eye.x, eye.y, eye.z)
    GLES30.glUniform3f(uSunDir, sunDir.x, sunDir.y, sunDir.z)
    GLES30.glUniform1f(uClock, clockTime)
    skyQuadVbo.draw()
    GLES30.glDepthMask(true)
    GLES30.glEnable(GLES30.GL_DEPTH_TEST)
  }

  private fun drawSinglePart(
    part: RobloxInstance,
    vpMat: FloatArray,
    uMvp: Int,
    uModel: Int,
    uSize: Int,
    uColor: Int,
    uAlpha: Int,
    uReflectance: Int,
    uMaterialCode: Int,
    uSurfacesYFB: Int,
    uSurfacesBLR: Int,
    uFlags: Int,
    shadowMatrix: FloatArray?,
  ) {
    val rawModel = ViewportMath3D.partModelMatrix(part.position, part.orientation, part.size)
    val modelMat =
      if (shadowMatrix != null) {
        FloatArray(16).also { Matrix.multiplyMM(it, 0, shadowMatrix, 0, rawModel, 0) }
      } else {
        rawModel
      }
    val mvpMat = FloatArray(16)
    Matrix.multiplyMM(mvpMat, 0, vpMat, 0, modelMat, 0)

    GLES30.glUniformMatrix4fv(uMvp, 1, false, mvpMat, 0)
    GLES30.glUniformMatrix4fv(uModel, 1, false, modelMat, 0)
    GLES30.glUniform3f(uSize, part.size.x, part.size.y, part.size.z)
    GLES30.glUniform3f(uColor, part.color.r, part.color.g, part.color.b)
    GLES30.glUniform1f(uAlpha, (1f - part.transparency).coerceIn(0.02f, 1f))
    GLES30.glUniform1f(uReflectance, part.reflectance.coerceIn(0f, 1f))
    GLES30.glUniform1i(uMaterialCode, materialCode(part.material))
    GLES30.glUniform3i(uSurfacesYFB, surfaceCode(part.topSurface), surfaceCode(part.bottomSurface), surfaceCode(part.frontSurface))
    GLES30.glUniform3i(uSurfacesBLR, surfaceCode(part.backSurface), surfaceCode(part.leftSurface), surfaceCode(part.rightSurface))

    val hasTextureGrid = part.children.any { it.className == "Texture" } || (part.name == "Baseplate" && part.size.x >= 500f && part.topSurface != SurfaceType.Studs)
    val hasSpawnDecal = part.className == "SpawnLocation" || part.children.any { it.className == "Decal" && (it.attributes["Texture"] ?: "").contains("SpawnLocation", true) }
    val isTruss = part.className == "TrussPart"
    GLES30.glUniform3i(
      uFlags,
      if (hasTextureGrid) 1 else 0,
      if (hasSpawnDecal) 1 else 0,
      if (isTruss) 1 else 0,
    )

    val mesh =
      when {
        part.className == "WedgePart" || (part.className == "Part" && part.shape == PartType.Wedge) -> wedgeMesh
        part.className == "CornerWedgePart" || (part.className == "Part" && part.shape == PartType.CornerWedge) -> cornerWedgeMesh
        part.className == "Part" && part.shape == PartType.Ball -> sphereMesh
        part.className == "Part" && part.shape == PartType.Cylinder -> cylinderMesh
        else -> blockMesh
      }
    mesh.draw()
  }

  private fun computeSunDirection(clockTime: Float): Vector3 {
    // 6:00 sunrise -> 12:00 zenith -> 18:00 sunset
    val angle = ((clockTime - 6f) / 24f) * (2f * PI.toFloat())
    val y = sin(angle).coerceAtLeast(0.18f)
    val xz = cos(angle)
    return Vector3(xz * 0.72f, y, 0.45f).normalized()
  }

  private fun computeGroundShadowMatrix(sunDir: Vector3, groundY: Float): FloatArray {
    // Planar projection onto y = groundY along light direction L = sunDir
    val d = sunDir.y.coerceAtLeast(0.15f)
    val lx = sunDir.x
    val ly = sunDir.y
    val lz = sunDir.z
    // Column-major planar shadow matrix for plane y - groundY = 0
    return floatArrayOf(
      ly, 0f, 0f, 0f,
      -lx, 0f, -lz, 0f,
      0f, 0f, ly, 0f,
      lx * groundY, ly * groundY, lz * groundY, ly,
    ).also { m ->
      // Normalize by ly (= d)
      for (i in m.indices) m[i] /= d
    }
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
      else -> 0 // Plastic / matte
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
    // 2 triangles covering NDC [-1, 1]
    val verts =
      floatArrayOf(
        -1f, -1f, 0f, 0f, 0f, 1f, 0f, 0f,
        1f, -1f, 0f, 0f, 0f, 1f, 1f, 0f,
        1f, 1f, 0f, 0f, 0f, 1f, 1f, 1f,
        -1f, 1f, 0f, 0f, 0f, 1f, 0f, 1f,
      )
    val indices = shortArrayOf(0, 1, 2, 0, 2, 3)
    return GlMesh.create(verts, indices)
  }

  private fun buildBlockMesh(): GlMesh {
    // Unit cube [-0.5, +0.5]^3, 8 floats/vert: pos(3), normal(3), uv(2)
    val v = ArrayList<Float>(24 * 8)
    val idx = ArrayList<Short>(36)
    fun addFace(
      p0: Vector3,
      p1: Vector3,
      p2: Vector3,
      p3: Vector3,
      n: Vector3,
    ) {
      val base = (v.size / 8).toShort()
      fun put(p: Vector3, u: Float, w: Float) {
        v.add(p.x); v.add(p.y); v.add(p.z)
        v.add(n.x); v.add(n.y); v.add(n.z)
        v.add(u); v.add(w)
      }
      put(p0, 0f, 0f)
      put(p1, 1f, 0f)
      put(p2, 1f, 1f)
      put(p3, 0f, 1f)
      idx.add(base); idx.add((base + 1).toShort()); idx.add((base + 2).toShort())
      idx.add(base); idx.add((base + 2).toShort()); idx.add((base + 3).toShort())
    }
    val h = 0.5f
    // +Y Top
    addFace(Vector3(-h, h, h), Vector3(h, h, h), Vector3(h, h, -h), Vector3(-h, h, -h), Vector3(0f, 1f, 0f))
    // -Y Bottom
    addFace(Vector3(-h, -h, -h), Vector3(h, -h, -h), Vector3(h, -h, h), Vector3(-h, -h, h), Vector3(0f, -1f, 0f))
    // +Z Front
    addFace(Vector3(-h, -h, h), Vector3(h, -h, h), Vector3(h, h, h), Vector3(-h, h, h), Vector3(0f, 0f, 1f))
    // -Z Back
    addFace(Vector3(h, -h, -h), Vector3(-h, -h, -h), Vector3(-h, h, -h), Vector3(h, h, -h), Vector3(0f, 0f, -1f))
    // +X Right
    addFace(Vector3(h, -h, h), Vector3(h, -h, -h), Vector3(h, h, -h), Vector3(h, h, h), Vector3(1f, 0f, 0f))
    // -X Left
    addFace(Vector3(-h, -h, -h), Vector3(-h, -h, h), Vector3(-h, h, h), Vector3(-h, h, -h), Vector3(-1f, 0f, 0f))
    return GlMesh.create(v.toFloatArray(), idx.toShortArray())
  }

  private fun buildWedgeMesh(): GlMesh {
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
    // Bottom -Y
    addQuad(Vector3(-h, -h, -h), Vector3(h, -h, -h), Vector3(h, -h, h), Vector3(-h, -h, h), Vector3(0f, -1f, 0f))
    // Back vertical +Z
    addQuad(Vector3(-h, -h, h), Vector3(h, -h, h), Vector3(h, h, h), Vector3(-h, h, h), Vector3(0f, 0f, 1f))
    // Slope from -Z bottom to +Z top
    val slopeN = Vector3(0f, 0.7071f, -0.7071f)
    addQuad(Vector3(h, -h, -h), Vector3(-h, -h, -h), Vector3(-h, h, h), Vector3(h, h, h), slopeN)
    // Left -X tri
    addTri(Vector3(-h, -h, -h), Vector3(-h, -h, h), Vector3(-h, h, h), Vector3(-1f, 0f, 0f))
    // Right +X tri
    addTri(Vector3(h, -h, h), Vector3(h, -h, -h), Vector3(h, h, h), Vector3(1f, 0f, 0f))
    return GlMesh.create(v.toFloatArray(), idx.toShortArray())
  }

  private fun buildCornerWedgeMesh(): GlMesh {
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
    // Bottom
    addTri(b0, b1, b2)
    addTri(b0, b2, b3)
    // Sides up to apex
    addTri(b0, b3, apex)
    addTri(b3, b2, apex)
    addTri(b2, b1, apex)
    addTri(b1, b0, apex)
    return GlMesh.create(v.toFloatArray(), idx.toShortArray())
  }

  private fun buildSphereMesh(stacks: Int, slices: Int): GlMesh {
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
    return GlMesh.create(v.toFloatArray(), idx.toShortArray())
  }

  private fun buildCylinderMeshX(segments: Int): GlMesh {
    // Roblox Cylinder axis runs along local X [-0.5, +0.5]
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
    // +X Cap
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
    // -X Cap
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
    return GlMesh.create(v.toFloatArray(), idx.toShortArray())
  }

  private fun compileProgram(vertSrc: String, fragSrc: String): Int {
    val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertSrc)
    val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragSrc)
    val prog = GLES30.glCreateProgram()
    GLES30.glAttachShader(prog, vs)
    GLES30.glAttachShader(prog, fs)
    GLES30.glLinkProgram(prog)
    return prog
  }

  private fun compileShader(type: Int, src: String): Int {
    val s = GLES30.glCreateShader(type)
    GLES30.glShaderSource(s, src)
    GLES30.glCompileShader(s)
    return s
  }

  private class GlMesh(
    private val vbo: Int,
    private val ibo: Int,
    private val indexCount: Int,
  ) {
    fun draw() {
      GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
      GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
      val stride = 8 * 4
      GLES30.glEnableVertexAttribArray(0)
      GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
      GLES30.glEnableVertexAttribArray(1)
      GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
      GLES30.glEnableVertexAttribArray(2)
      GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)
      GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
    }

    companion object {
      fun create(verts: FloatArray, indices: ShortArray): GlMesh {
        val vb: FloatBuffer =
          ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(verts); position(0)
          }
        val ib: ShortBuffer =
          ByteBuffer.allocateDirect(indices.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().apply {
            put(indices); position(0)
          }
        val bufs = IntArray(2)
        GLES30.glGenBuffers(2, bufs, 0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, bufs[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, verts.size * 4, vb, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, bufs[1])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices.size * 2, ib, GLES30.GL_STATIC_DRAW)
        return GlMesh(bufs[0], bufs[1], indices.size)
      }
    }
  }

  companion object {
    fun buildSnapshot(
      services: List<RobloxInstance>,
      camera: CameraState,
      showShadows: Boolean,
    ): GlSceneSnapshot {
      val lighting = DataModelTreeOps.findService(services, "Lighting")
      val clock = lighting?.attributes?.get("ClockTime")?.toFloatOrNull() ?: 14.5f
      val brightness = lighting?.attributes?.get("Brightness")?.toFloatOrNull() ?: 3f
      val globalShadows = lighting?.attributes?.get("GlobalShadows")?.toBooleanStrictOrNull() ?: true
      val expandedParts =
        DataModelTreeOps.collectAllParts(services).flatMap { part ->
          CsgGeometryOps.expandForRender(part)
        }
      return GlSceneSnapshot(
        parts = expandedParts,
        camera = camera,
        showShadows = showShadows,
        clockTime = clock,
        brightness = brightness,
        globalShadows = globalShadows,
      )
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

uniform mat4 uMvp;
uniform mat4 uModel;
uniform vec3 uSize;

out vec3 vWorldPos;
out vec3 vWorldNormal;
out vec3 vLocalPos;
out vec3 vLocalNormal;
out vec2 vUv;

void main() {
  vec4 wp = uModel * vec4(aPos, 1.0);
  vWorldPos = wp.xyz;
  mat3 normalMat = transpose(inverse(mat3(uModel)));
  vWorldNormal = normalize(normalMat * aNormal);
  vLocalPos = aPos * uSize;
  vLocalNormal = aNormal;
  vUv = aUv;
  gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

    private const val PART_FRAG = """#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vWorldNormal;
in vec3 vLocalPos;
in vec3 vLocalNormal;
in vec2 vUv;

uniform vec3 uSize;
uniform vec3 uColor;
uniform float uAlpha;
uniform float uReflectance;
uniform int uMaterialCode;
uniform ivec3 uSurfacesYFB; // Top, Bottom, Front
uniform ivec3 uSurfacesBLR; // Back, Left, Right
uniform ivec3 uFlags; // x: BaseplateGrid, y: SpawnDecal, z: Truss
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

void main() {
  if (uIsShadow == 1) {
    fragColor = vec4(0.03, 0.05, 0.10, 0.28);
    return;
  }

  vec3 N = normalize(vWorldNormal);
  vec3 V = normalize(uCamPos - vWorldPos);
  vec3 L = normalize(uSunDir);
  vec2 studUv = getStudCoords();

  vec3 albedo = uColor;
  float specPower = 36.0;
  float specStrength = 0.28;
  float emissive = 0.0;
  float outAlpha = uAlpha;

  // Material procedural shading
  if (uMaterialCode == 1) { // SmoothPlastic
    specPower = 64.0;
    specStrength = 0.42;
  } else if (uMaterialCode == 2) { // Neon
    emissive = 0.85;
    specStrength = 0.1;
  } else if (uMaterialCode == 3) { // Wood / WoodPlanks
    float grain = sin(studUv.x * 5.0 + noise2(studUv * 2.0) * 3.5) * 0.5 + 0.5;
    albedo *= mix(0.84, 1.08, grain);
    specStrength = 0.12;
  } else if (uMaterialCode == 4) { // Marble / Granite
    float vein = abs(sin(studUv.x * 1.7 + studUv.y * 1.1 + noise2(studUv * 1.4) * 4.5));
    albedo = mix(albedo * 1.14, albedo * 0.78, smoothstep(0.65, 0.98, vein));
    specPower = 72.0;
    specStrength = 0.48;
  } else if (uMaterialCode == 5) { // Concrete / Slate / Rock
    float n = noise2(studUv * 3.2) * 0.65 + noise2(studUv * 9.5) * 0.35;
    albedo *= mix(0.82, 1.08, n);
    specStrength = 0.08;
  } else if (uMaterialCode == 6) { // Metal / DiamondPlate / Foil
    float sheen = noise2(studUv * 4.0);
    albedo *= mix(0.92, 1.10, sheen);
    specPower = 90.0;
    specStrength = 0.72;
  } else if (uMaterialCode == 7) { // Brick / Masonry / Tiles
    float row = floor(studUv.y * 1.4);
    float bx = fract(studUv.x * 0.7 + mod(row, 2.0) * 0.5);
    float by = fract(studUv.y * 1.4);
    float mortar = step(0.07, bx) * step(0.11, by);
    albedo = mix(albedo * 0.65, albedo, mortar);
    specStrength = 0.10;
  } else if (uMaterialCode == 8) { // Grass / LeafyGrass
    float g = noise2(studUv * 6.0);
    albedo *= mix(0.80, 1.12, g);
    specStrength = 0.05;
  } else if (uMaterialCode == 9) { // Glass / Ice / Glacier
    specPower = 110.0;
    specStrength = 0.85;
  } else if (uMaterialCode == 10) { // Sand / Ground / Sandstone
    float grain = noise2(studUv * 14.0);
    albedo *= mix(0.88, 1.10, grain);
    specStrength = 0.04;
  } else if (uMaterialCode == 11) { // Fabric / Carpet / Cardboard
    float weave = sin(studUv.x * 16.0) * sin(studUv.y * 16.0) * 0.5 + 0.5;
    albedo *= mix(0.86, 1.06, weave);
    specStrength = 0.03;
  } else if (uMaterialCode == 12) { // CrackedLava
    float crack = abs(noise2(studUv * 2.5) - 0.5);
    float glowMask = 1.0 - smoothstep(0.03, 0.11, crack);
    albedo = mix(albedo * 0.25, vec3(1.0, 0.35, 0.05), glowMask);
    emissive = glowMask * 0.95;
  } else if (uMaterialCode == 13) { // Cobblestone / Pebble
    float cell = noise2(floor(studUv * 2.5) * 3.7);
    albedo *= mix(0.75, 1.12, cell);
    specStrength = 0.12;
  } else if (uMaterialCode == 14) { // CorrodedMetal / Rust
    float rust = noise2(studUv * 2.8);
    albedo = mix(albedo, vec3(0.55, 0.28, 0.14), smoothstep(0.45, 0.80, rust) * 0.65);
    specStrength = 0.25;
  } else if (uMaterialCode == 15) { // ForceField
    float fresnel = pow(1.0 - max(dot(N, V), 0.0), 2.0);
    emissive = 0.45 + fresnel * 0.75;
    outAlpha = clamp(outAlpha * (0.35 + fresnel * 0.65), 0.15, 0.95);
  } else if (uMaterialCode == 16) { // Snow
    float sparkle = step(0.92, hash2(floor(studUv * 10.0)));
    albedo = mix(albedo * 1.04, vec3(1.0), 0.25 + sparkle * 0.4);
    specStrength = 0.32;
  }

  // Roblox Baseplate 8-stud & 1-stud grid Texture
  if (uFlags.x == 1 && vLocalNormal.y > 0.7) {
    vec2 cell8 = abs(fract(studUv / 8.0) - 0.5);
    float line8 = min(cell8.x, cell8.y);
    float majorLine = 1.0 - smoothstep(0.008, 0.022, line8);
    vec2 cell1 = abs(fract(studUv) - 0.5);
    float line1 = min(cell1.x, cell1.y);
    float minorLine = 1.0 - smoothstep(0.02, 0.05, line1);
    albedo = mix(albedo, albedo * 0.86, minorLine * 0.55);
    albedo = mix(albedo, albedo * 0.64, majorLine * 0.82);
  }

  // All 6-face SurfaceType resolution (Top, Bottom, Front(+Z), Back(-Z), Left(-X), Right(+X))
  int surf = 0;
  vec3 an = abs(vLocalNormal);
  if (an.y >= an.x && an.y >= an.z) {
    surf = (vLocalNormal.y > 0.0) ? uSurfacesYFB.x : uSurfacesYFB.y;
  } else if (an.z >= an.x && an.z >= an.y) {
    surf = (vLocalNormal.z > 0.0) ? uSurfacesYFB.z : uSurfacesBLR.x;
  } else {
    surf = (vLocalNormal.x < 0.0) ? uSurfacesBLR.y : uSurfacesBLR.z;
  }

  if (surf == 1) { // Studs
    vec2 f = fract(studUv) - 0.5;
    float d = length(f);
    float studRim = smoothstep(0.28, 0.24, d) - smoothstep(0.24, 0.19, d);
    float studTop = smoothstep(0.24, 0.20, d);
    albedo *= 1.0 + studTop * 0.11 - studRim * 0.22;
  } else if (surf == 2) { // Inlet
    vec2 f = abs(fract(studUv) - 0.5);
    float boxD = max(f.x, f.y);
    float hole = smoothstep(0.29, 0.24, boxD);
    albedo *= 1.0 - hole * 0.24;
  } else if (surf == 3) { // Universal (alternating stud & inlet)
    float checker = mod(floor(studUv.x) + floor(studUv.y), 2.0);
    if (checker < 0.5) {
      vec2 f = fract(studUv) - 0.5;
      float d = length(f);
      float studTop = smoothstep(0.24, 0.20, d);
      albedo *= 1.0 + studTop * 0.12;
    } else {
      vec2 f = abs(fract(studUv) - 0.5);
      float hole = smoothstep(0.28, 0.24, max(f.x, f.y));
      albedo *= 1.0 - hole * 0.22;
    }
  } else if (surf == 4) { // Weld / Glue ("X" hatching)
    vec2 f = fract(studUv) - 0.5;
    float d1 = abs(f.x - f.y);
    float d2 = abs(f.x + f.y);
    float crossMask = 1.0 - step(0.08, min(d1, d2));
    albedo = mix(albedo, albedo * 0.62, crossMask * 0.65);
  } else if (surf == 5) { // Hinge (yellow cylindrical indicator at face center)
    float dCenter = length(vUv - 0.5);
    if (dCenter < 0.22) {
      albedo = mix(vec3(0.95, 0.80, 0.14), vec3(0.65, 0.50, 0.05), smoothstep(0.14, 0.22, dCenter));
    }
  } else if (surf == 6) { // Motor (grey ring & inner shaft indicator at face center)
    float dCenter = length(vUv - 0.5);
    if (dCenter < 0.26) {
      if (dCenter > 0.15) albedo = vec3(0.66, 0.69, 0.74);
      else albedo = vec3(0.32, 0.35, 0.40);
    }
  }

  // TrussPart visual lattice beams
  if (uFlags.z == 1) {
    vec2 f = fract(studUv * 0.5);
    float frame = step(0.14, f.x) * step(f.x, 0.86) * step(0.14, f.y) * step(f.y, 0.86);
    float diag = min(abs(f.x - f.y), abs(f.x + f.y - 1.0));
    float bar = 1.0 - step(0.10, diag);
    if (frame > 0.5 && bar < 0.5) {
      albedo *= 0.24;
    }
  }

  // SpawnLocation Top Decal
  if (uFlags.y == 1 && vLocalNormal.y > 0.75) {
    vec2 decalUv = vUv;
    vec4 decalSample = texture(uSpawnTex, decalUv);
    albedo = mix(albedo, decalSample.rgb, decalSample.a * 0.92);
  }

  // Lighting: Hemisphere + Sun Diffuse + Blinn-Phong Specular
  float dayFactor = clamp(1.0 - abs(uClockTime - 12.5) / 6.5, 0.15, 1.0);
  float hemi = N.y * 0.5 + 0.5;
  vec3 ambient = mix(vec3(0.26, 0.28, 0.34), vec3(0.42, 0.48, 0.58), hemi) * (0.65 + 0.35 * dayFactor);
  float ndl = max(dot(N, L), 0.0);
  vec3 diffuse = vec3(1.0, 0.97, 0.92) * ndl * 0.68 * uBrightness * dayFactor;
  vec3 H = normalize(L + V);
  float spec = pow(max(dot(N, H), 0.0), specPower) * specStrength * step(0.01, ndl);

  vec3 lit = albedo * (ambient + diffuse) + vec3(spec) + albedo * emissive;

  // Reflectance / Skybox mirror
  if (uReflectance > 0.01) {
    vec3 R = reflect(-V, N);
    float rH = clamp(R.y * 0.8 + 0.2, 0.0, 1.0);
    vec3 envSky = mix(vec3(0.72, 0.84, 0.96), vec3(0.24, 0.49, 0.85), rH);
    lit = mix(lit, envSky, clamp(uReflectance * 0.78, 0.0, 0.9));
  }

  // Distance fog blending gently into horizon
  float dist = length(vWorldPos - uCamPos);
  float fogFactor = clamp((dist - 420.0) / 1400.0, 0.0, 0.85);
  vec3 fogColor = mix(vec3(0.11, 0.16, 0.28), vec3(0.72, 0.84, 0.96), dayFactor);
  vec3 finalRgb = mix(lit, fogColor, fogFactor);

  fragColor = vec4(clamp(finalRgb, 0.0, 1.0), outAlpha);
}
"""
  }
}
