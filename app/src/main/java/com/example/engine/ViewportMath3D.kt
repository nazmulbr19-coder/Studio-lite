package com.example.engine

import android.opengl.Matrix
import androidx.compose.ui.geometry.Offset
import com.example.viewmodel.CameraState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

data class Ray3D(
  val origin: Vector3,
  val dir: Vector3,
)

data class Basis3D(
  val right: Vector3,
  val up: Vector3,
  val back: Vector3,
)

object ViewportMath3D {

  fun Vector3.dot(other: Vector3): Float = x * other.x + y * other.y + z * other.z

  fun Vector3.cross(other: Vector3): Vector3 =
    Vector3(
      y * other.z - z * other.y,
      z * other.x - x * other.z,
      x * other.y - y * other.x,
    )

  fun Vector3.normalized(): Vector3 {
    val len = magnitude()
    return if (len > 1e-6f) this * (1f / len) else Vector3(0f, 1f, 0f)
  }

  fun computeCameraEye(cam: CameraState): Vector3 {
    val yaw = Math.toRadians(cam.yawDeg.toDouble())
    val pitch = Math.toRadians(cam.pitchDeg.toDouble())
    val lookTarget = cam.target + cam.shoulderOffset
    val x = lookTarget.x + (cam.distance * cos(pitch) * sin(yaw)).toFloat()
    val y = lookTarget.y + (cam.distance * sin(pitch)).toFloat()
    val z = lookTarget.z + (cam.distance * cos(pitch) * cos(yaw)).toFloat()
    return Vector3(x, y, z)
  }

  fun computeViewMatrix(cam: CameraState): FloatArray =
    FloatArray(16).also { computeViewMatrixInto(cam, it) }

  fun computeViewMatrixInto(cam: CameraState, out: FloatArray) {
    val lookTarget = cam.target + cam.shoulderOffset
    val eye = computeCameraEye(cam)
    Matrix.setLookAtM(
      out,
      0,
      eye.x,
      eye.y,
      eye.z,
      lookTarget.x,
      lookTarget.y,
      lookTarget.z,
      0f,
      1f,
      0f,
    )
  }

  fun computeProjectionMatrix(width: Float, height: Float, fovDeg: Float = 70f): FloatArray =
    FloatArray(16).also { computeProjectionMatrixInto(width, height, fovDeg, it) }

  fun computeProjectionMatrixInto(width: Float, height: Float, fovDeg: Float = 70f, out: FloatArray) {
    val aspect = (width / max(1f, height)).coerceAtLeast(0.1f)
    Matrix.perspectiveM(out, 0, fovDeg, aspect, 0.25f, 4500f)
  }

  fun computeViewProjMatrix(cam: CameraState, width: Float, height: Float): FloatArray {
    val view = computeViewMatrix(cam)
    val proj = computeProjectionMatrix(width, height)
    val vp = FloatArray(16)
    Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
    return vp
  }

  fun projectWorldToScreen(
    world: Vector3,
    viewProj: FloatArray,
    width: Float,
    height: Float,
  ): Offset? {
    val vec = floatArrayOf(world.x, world.y, world.z, 1f)
    val res = FloatArray(4)
    Matrix.multiplyMV(res, 0, viewProj, 0, vec, 0)
    val w = res[3]
    if (w <= 0.05f) return null
    val ndcX = res[0] / w
    val ndcY = res[1] / w
    val sx = (ndcX * 0.5f + 0.5f) * width
    val sy = (1f - (ndcY * 0.5f + 0.5f)) * height
    return Offset(sx, sy)
  }

  fun screenRay(
    sx: Float,
    sy: Float,
    width: Float,
    height: Float,
    viewProj: FloatArray,
  ): Ray3D? {
    if (width <= 1f || height <= 1f) return null
    val inv = FloatArray(16)
    if (!Matrix.invertM(inv, 0, viewProj, 0)) return null
    val ndcX = (sx / width) * 2f - 1f
    val ndcY = 1f - (sy / height) * 2f

    fun unproject(ndcZ: Float): Vector3? {
      val clip = floatArrayOf(ndcX, ndcY, ndcZ, 1f)
      val out = FloatArray(4)
      Matrix.multiplyMV(out, 0, inv, 0, clip, 0)
      if (abs(out[3]) < 1e-6f) return null
      return Vector3(out[0] / out[3], out[1] / out[3], out[2] / out[3])
    }

    val nearPt = unproject(-1f) ?: return null
    val farPt = unproject(1f) ?: return null
    return Ray3D(nearPt, (farPt - nearPt).normalized())
  }

  fun partModelMatrix(
    position: Vector3,
    orientationDeg: Vector3,
    scale: Vector3,
  ): FloatArray = FloatArray(16).also { partModelMatrixInto(it, position, orientationDeg, scale) }

  fun partModelMatrixInto(
    out: FloatArray,
    position: Vector3,
    orientationDeg: Vector3,
    scale: Vector3,
  ) {
    Matrix.setIdentityM(out, 0)
    Matrix.translateM(out, 0, position.x, position.y, position.z)
    if (orientationDeg.y != 0f) Matrix.rotateM(out, 0, orientationDeg.y, 0f, 1f, 0f)
    if (orientationDeg.x != 0f) Matrix.rotateM(out, 0, orientationDeg.x, 1f, 0f, 0f)
    if (orientationDeg.z != 0f) Matrix.rotateM(out, 0, orientationDeg.z, 0f, 0f, 1f)
    Matrix.scaleM(out, 0, scale.x, scale.y, scale.z)
  }

  fun orientationToBasis(orientationDeg: Vector3): Basis3D {
    val rad = PI.toFloat() / 180f
    val rx = orientationDeg.x * rad
    val ry = orientationDeg.y * rad
    val rz = orientationDeg.z * rad
    val cx = cos(rx)
    val sx = sin(rx)
    val cy = cos(ry)
    val sy = sin(ry)
    val cz = cos(rz)
    val sz = sin(rz)
    val right = Vector3(cy * cz + sy * sx * sz, cx * sz, -sy * cz + cy * sx * sz).normalized()
    val up = Vector3(-cy * sz + sy * sx * cz, cx * cz, sy * sz + cy * sx * cz).normalized()
    val back = Vector3(sy * cx, -sx, cy * cx).normalized()
    return Basis3D(right, up, back)
  }

  fun rotateVectorAroundAxis(v: Vector3, axis: Vector3, angleDeg: Float): Vector3 {
    val k = axis.normalized()
    val rad = angleDeg * (PI.toFloat() / 180f)
    val c = cos(rad)
    val s = sin(rad)
    val kv = k.dot(v)
    return v * c + k.cross(v) * s + k * (kv * (1f - c))
  }

  fun basisToOrientation(right: Vector3, up: Vector3, back: Vector3): Vector3 {
    val rNew = right.normalized()
    val uNew = up.normalized()
    val bNew = back.normalized()
    val sinX = (-bNew.y).coerceIn(-1f, 1f)
    val rx = asin(sinX)
    val cosX = cos(rx)
    val ry: Float
    val rz: Float
    if (abs(cosX) > 1e-4f) {
      ry = atan2(bNew.x, bNew.z)
      rz = atan2(rNew.y, uNew.y)
    } else {
      ry = atan2(-uNew.x, rNew.x)
      rz = 0f
    }
    val toDeg = 180f / PI.toFloat()
    fun clean(v: Float): Float = if (abs(v) < 1e-4f) 0f else v
    return Vector3(clean(rx * toDeg), clean(ry * toDeg), clean(rz * toDeg))
  }

  fun rotateOrientationAroundWorldAxis(
    currentOrientDeg: Vector3,
    axis: Vector3,
    deltaDeg: Float,
  ): Vector3 {
    val basis = orientationToBasis(currentOrientDeg)
    val rNew = rotateVectorAroundAxis(basis.right, axis, deltaDeg).normalized()
    val uNew = rotateVectorAroundAxis(basis.up, axis, deltaDeg).normalized()
    val bNew = rNew.cross(uNew).normalized()
    return basisToOrientation(rNew, uNew, bNew)
  }

  fun intersectRayPart(ray: Ray3D, part: RobloxInstance): Float? {
    if (!part.isBasePart || part.transparency >= 0.99f) return null
    if (part.className == "UnionOperation" || part.className == "IntersectOperation") {
      val frags = CsgGeometryOps.expandForRender(part)
      if (frags.size > 1 || (frags.size == 1 && frags.first().id != part.id)) {
        var bestT: Float? = null
        for (frag in frags) {
          val t = intersectRayPart(ray, frag) ?: continue
          if (bestT == null || t < bestT) bestT = t
        }
        return bestT
      }
    }
    val basis = orientationToBasis(part.orientation)
    val relOrigin = ray.origin - part.position
    val localOrigin =
      Vector3(
        relOrigin.dot(basis.right),
        relOrigin.dot(basis.up),
        relOrigin.dot(basis.back),
      )
    val localDir =
      Vector3(
        ray.dir.dot(basis.right),
        ray.dir.dot(basis.up),
        ray.dir.dot(basis.back),
      )
    val hx = part.size.x * 0.5f
    val hy = part.size.y * 0.5f
    val hz = part.size.z * 0.5f

    if (part.shape == PartType.Ball && part.className == "Part") {
      // Ellipsoid intersection in local space
      val ox = localOrigin.x / max(0.05f, hx)
      val oy = localOrigin.y / max(0.05f, hy)
      val oz = localOrigin.z / max(0.05f, hz)
      val dx = localDir.x / max(0.05f, hx)
      val dy = localDir.y / max(0.05f, hy)
      val dz = localDir.z / max(0.05f, hz)
      val a = dx * dx + dy * dy + dz * dz
      val b = 2f * (ox * dx + oy * dy + oz * dz)
      val c = ox * ox + oy * oy + oz * oz - 1f
      val disc = b * b - 4f * a * c
      if (disc < 0f || a < 1e-6f) return null
      val t = (-b - sqrt(disc)) / (2f * a)
      return if (t > 0.05f) t else null
    }

    var tMin = 0.05f
    var tMax = 5000f

    fun slab(o: Float, d: Float, half: Float): Boolean {
      if (abs(d) < 1e-6f) return o in -half..half
      var t1 = (-half - o) / d
      var t2 = (half - o) / d
      if (t1 > t2) {
        val tmp = t1
        t1 = t2
        t2 = tmp
      }
      tMin = max(tMin, t1)
      tMax = min(tMax, t2)
      return tMin <= tMax
    }

    if (!slab(localOrigin.x, localDir.x, hx)) return null
    if (!slab(localOrigin.y, localDir.y, hy)) return null
    if (!slab(localOrigin.z, localDir.z, hz)) return null

    if (part.className == "WedgePart" || part.shape == PartType.Wedge) {
      val hitLocal = localOrigin + localDir * tMin
      // Wedge slopes from (-hz, -hy) to (+hz, +hy)
      if (hitLocal.y / max(0.05f, hy) - hitLocal.z / max(0.05f, hz) > 0.08f) {
        // Test slope plane: y/hy - z/hz = 0
        val ny = 1f / max(0.05f, hy)
        val nz = -1f / max(0.05f, hz)
        val denom = localDir.y * ny + localDir.z * nz
        if (abs(denom) > 1e-6f) {
          val tSlope = -(localOrigin.y * ny + localOrigin.z * nz) / denom
          if (tSlope in tMin..tMax) return tSlope
        }
      }
    }
    return tMin
  }

  fun pickPartAtScreenPoint(
    sx: Float,
    sy: Float,
    width: Float,
    height: Float,
    viewProj: FloatArray,
    parts: List<RobloxInstance>,
  ): RobloxInstance? {
    val ray = screenRay(sx, sy, width, height, viewProj) ?: return null
    var bestDist = Float.MAX_VALUE
    var bestPart: RobloxInstance? = null
    for (part in parts) {
      if (part.locked) continue
      val t = intersectRayPart(ray, part) ?: continue
      if (t < bestDist) {
        bestDist = t
        bestPart = part
      }
    }
    return bestPart
  }

  fun obbsOverlap(a: RobloxInstance, b: RobloxInstance, skinTolerance: Float = 0.02f): Boolean {
    if (!a.isBasePart || !b.isBasePart) return false
    val ba = orientationToBasis(a.orientation)
    val bb = orientationToBasis(b.orientation)
    val axesA = arrayOf(ba.right, ba.up, ba.back)
    val axesB = arrayOf(bb.right, bb.up, bb.back)
    val extA = floatArrayOf(max(0.05f, a.size.x * 0.5f - skinTolerance), max(0.05f, a.size.y * 0.5f - skinTolerance), max(0.05f, a.size.z * 0.5f - skinTolerance))
    val extB = floatArrayOf(max(0.05f, b.size.x * 0.5f - skinTolerance), max(0.05f, b.size.y * 0.5f - skinTolerance), max(0.05f, b.size.z * 0.5f - skinTolerance))
    val delta = b.position - a.position

    val rot = Array(3) { FloatArray(3) }
    val absRot = Array(3) { FloatArray(3) }
    for (i in 0..2) {
      for (j in 0..2) {
        val v = axesA[i].dot(axesB[j])
        rot[i][j] = v
        absRot[i][j] = abs(v) + 1e-4f
      }
    }
    val t = floatArrayOf(delta.dot(axesA[0]), delta.dot(axesA[1]), delta.dot(axesA[2]))

    // 3 axes of A
    for (i in 0..2) {
      val ra = extA[i]
      val rb = extB[0] * absRot[i][0] + extB[1] * absRot[i][1] + extB[2] * absRot[i][2]
      if (abs(t[i]) > ra + rb) return false
    }
    // 3 axes of B
    for (j in 0..2) {
      val ra = extA[0] * absRot[0][j] + extA[1] * absRot[1][j] + extA[2] * absRot[2][j]
      val rb = extB[j]
      val dist = abs(t[0] * rot[0][j] + t[1] * rot[1][j] + t[2] * rot[2][j])
      if (dist > ra + rb) return false
    }
    // 9 cross-product axes
    for (i in 0..2) {
      val i1 = (i + 1) % 3
      val i2 = (i + 2) % 3
      for (j in 0..2) {
        val j1 = (j + 1) % 3
        val j2 = (j + 2) % 3
        val ra = extA[i1] * absRot[i2][j] + extA[i2] * absRot[i1][j]
        val rb = extB[j1] * absRot[i][j2] + extB[j2] * absRot[i][j1]
        val dist = abs(t[i2] * rot[i1][j] - t[i1] * rot[i2][j])
        if (dist > ra + rb) return false
      }
    }
    return true
  }

  fun closestAxisParam(ray: Ray3D, lineOrigin: Vector3, lineDir: Vector3): Float {
    val u = ray.dir.normalized()
    val v = lineDir.normalized()
    val w0 = ray.origin - lineOrigin
    val a = u.dot(u)
    val b = u.dot(v)
    val c = v.dot(v)
    val d = u.dot(w0)
    val e = v.dot(w0)
    val denom = a * c - b * b
    if (abs(denom) < 1e-5f) return 0f
    return (a * e - b * d) / denom
  }

  fun rayPlaneAngleDeg(
    ray: Ray3D,
    pivot: Vector3,
    axisDir: Vector3,
    refVec: Vector3,
  ): Float? {
    val n = axisDir.normalized()
    val denom = ray.dir.dot(n)
    if (abs(denom) < 1e-4f) return null
    val t = (pivot - ray.origin).dot(n) / denom
    if (t <= 0.05f) return null
    val hit = ray.origin + ray.dir * t
    val radial = (hit - pivot)
    val projected = (radial - n * radial.dot(n))
    if (projected.magnitude() < 0.05f) return null
    val dir = projected.normalized()
    val rNorm = refVec.normalized()
    val tangent = n.cross(rNorm).normalized()
    val x = dir.dot(rNorm)
    val y = dir.dot(tangent)
    return atan2(y, x) * (180f / PI.toFloat())
  }

  fun snapValue(value: Float, increment: Float): Float {
    if (increment <= 0.0001f) return value
    return round(value / increment) * increment
  }

  fun worldObbCorners(part: RobloxInstance): List<Vector3> {
    val basis = orientationToBasis(part.orientation)
    val hx = part.size.x * 0.5f
    val hy = part.size.y * 0.5f
    val hz = part.size.z * 0.5f
    val rx = basis.right * hx
    val uy = basis.up * hy
    val bz = basis.back * hz
    val c = part.position
    return listOf(
      c - rx - uy - bz,
      c + rx - uy - bz,
      c + rx - uy + bz,
      c - rx - uy + bz,
      c - rx + uy - bz,
      c + rx + uy - bz,
      c + rx + uy + bz,
      c - rx + uy + bz,
    )
  }

  fun worldAabbForParts(parts: List<RobloxInstance>): Pair<Vector3, Vector3>? {
    if (parts.isEmpty()) return null
    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var minZ = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    var maxZ = Float.NEGATIVE_INFINITY
    for (p in parts) {
      for (corner in worldObbCorners(p)) {
        minX = min(minX, corner.x)
        minY = min(minY, corner.y)
        minZ = min(minZ, corner.z)
        maxX = max(maxX, corner.x)
        maxY = max(maxY, corner.y)
        maxZ = max(maxZ, corner.z)
      }
    }
    return Vector3(minX, minY, minZ) to Vector3(maxX, maxY, maxZ)
  }
}
