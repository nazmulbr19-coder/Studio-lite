package com.example.engine.luau

import com.example.engine.BrickColor
import com.example.engine.Color3
import com.example.engine.NormalId
import com.example.engine.PartType
import com.example.engine.RobloxMaterial
import com.example.engine.SurfaceType
import com.example.engine.UDim2
import com.example.engine.Vector3
import com.example.engine.ViewportMath3D
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import org.luaj.vm2.Globals
import org.luaj.vm2.LuaBoolean
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaFunction
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue
import org.luaj.vm2.Varargs
import org.luaj.vm2.lib.OneArgFunction
import org.luaj.vm2.lib.ThreeArgFunction
import org.luaj.vm2.lib.TwoArgFunction
import org.luaj.vm2.lib.VarArgFunction
import org.luaj.vm2.lib.ZeroArgFunction

/**
 * Pure-Kotlin implementations of Roblox Luau built-in datatypes, Enum system,
 * and RBXScriptSignal/RBXScriptConnection bound into LuaJ Globals.
 */
object RobloxLuaDatatypes {

  const val KEY_TYPE = "__rbxType"
  const val KEY_RAW = "__rbxRaw"

  data class CFrameData(
    val pos: Vector3 = Vector3.Zero,
    // Orthonormal 3x3 basis columns (right = +X, up = +Y, back = +Z = -LookVector)
    val right: Vector3 = Vector3(1f, 0f, 0f),
    val up: Vector3 = Vector3(0f, 1f, 0f),
    val back: Vector3 = Vector3(0f, 0f, 1f),
  ) {
    val lookVector: Vector3 get() = Vector3(-back.x, -back.y, -back.z)

    fun toOrientationDeg(): Vector3 = ViewportMath3D.basisToOrientation(right, up, back)

    operator fun times(other: CFrameData): CFrameData {
      fun mulVec(v: Vector3): Vector3 =
        Vector3(
          right.x * v.x + up.x * v.y + back.x * v.z,
          right.y * v.x + up.y * v.y + back.y * v.z,
          right.z * v.x + up.z * v.y + back.z * v.z,
        )
      return CFrameData(
        pos = pos + mulVec(other.pos),
        right = mulVec(other.right),
        up = mulVec(other.up),
        back = mulVec(other.back),
      )
    }

    operator fun times(v: Vector3): Vector3 =
      pos + Vector3(
        right.x * v.x + up.x * v.y + back.x * v.z,
        right.y * v.x + up.y * v.y + back.y * v.z,
        right.z * v.x + up.z * v.y + back.z * v.z,
      )

    fun inverse(): CFrameData {
      // Transpose rotation matrix R^T, newPos = -R^T * pos
      val rT = Vector3(right.x, up.x, back.x)
      val uT = Vector3(right.y, up.y, back.y)
      val bT = Vector3(right.z, up.z, back.z)
      val invPos = Vector3(
        -(right.x * pos.x + right.y * pos.y + right.z * pos.z),
        -(up.x * pos.x + up.y * pos.y + up.z * pos.z),
        -(back.x * pos.x + back.y * pos.y + back.z * pos.z),
      )
      return CFrameData(invPos, rT, uT, bT)
    }

    companion object {
      val Identity = CFrameData()

      fun fromPositionAndOrientationDeg(pos: Vector3, orientDeg: Vector3): CFrameData {
        val basis = ViewportMath3D.orientationToBasis(orientDeg)
        return CFrameData(pos, basis.right, basis.up, basis.back)
      }

      fun fromAnglesRad(rx: Float, ry: Float, rz: Float): CFrameData {
        val toDeg = 180f / PI.toFloat()
        val basis = ViewportMath3D.orientationToBasis(Vector3(rx * toDeg, ry * toDeg, rz * toDeg))
        return CFrameData(Vector3.Zero, basis.right, basis.up, basis.back)
      }

      fun lookAt(eye: Vector3, target: Vector3, upHint: Vector3 = Vector3(0f, 1f, 0f)): CFrameData {
        val diff = target - eye
        if (diff.magnitude() < 1e-5f) return CFrameData(pos = eye)
        val fwd = normalize(diff)
        val back = Vector3(-fwd.x, -fwd.y, -fwd.z)
        var right = cross(fwd, normalize(upHint))
        if (right.magnitude() < 1e-5f) {
          right = cross(fwd, Vector3(0f, 0f, -1f))
        }
        right = normalize(right)
        val up = normalize(cross(back, right))
        return CFrameData(eye, right, up, back)
      }

      private fun normalize(v: Vector3): Vector3 {
        val m = v.magnitude()
        return if (m > 1e-6f) v * (1f / m) else Vector3(0f, 1f, 0f)
      }

      private fun cross(a: Vector3, b: Vector3): Vector3 =
        Vector3(a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x)
    }
  }

  data class DockWidgetInfoData(
    val initialDockState: String = "Float",
    val initialEnabled: Boolean = false,
    val overrideEnabledRestore: Boolean = false,
    val floatWidth: Float = 260f,
    val floatHeight: Float = 240f,
    val minWidth: Float = 180f,
    val minHeight: Float = 160f,
  )

  class LuaSignal {
    private data class Listener(val fn: LuaFunction, val once: Boolean, var active: Boolean = true)
    private val listeners = mutableListOf<Listener>()
    private val waiters = mutableListOf<Unit>()

    fun toLuaTable(): LuaTable {
      val tbl = LuaTable()
      tbl.rawset(KEY_TYPE, LuaValue.valueOf("RBXScriptSignal"))
      tbl.rawset("Connect", object : TwoArgFunction() {
        override fun call(self: LuaValue, fn: LuaValue): LuaValue {
          val func = fn.checkfunction()
          val entry = Listener(func, once = false)
          listeners.add(entry)
          return connectionTable(entry)
        }
      })
      tbl.rawset("Once", object : TwoArgFunction() {
        override fun call(self: LuaValue, fn: LuaValue): LuaValue {
          val func = fn.checkfunction()
          val entry = Listener(func, once = true)
          listeners.add(entry)
          return connectionTable(entry)
        }
      })
      tbl.rawset("Wait", object : OneArgFunction() {
        override fun call(self: LuaValue): LuaValue = LuaValue.NIL
      })
      return tbl
    }

    private fun connectionTable(entry: Listener): LuaTable {
      val conn = LuaTable()
      conn.rawset(KEY_TYPE, LuaValue.valueOf("RBXScriptConnection"))
      conn.rawset("Connected", LuaValue.TRUE)
      conn.rawset("Disconnect", object : OneArgFunction() {
        override fun call(self: LuaValue): LuaValue {
          entry.active = false
          conn.rawset("Connected", LuaValue.FALSE)
          return LuaValue.NIL
        }
      })
      return conn
    }

    fun fire(vararg args: LuaValue, onError: ((String) -> Unit)? = null) {
      val snapshot = listeners.filter { it.active }.toList()
      for (entry in snapshot) {
        if (!entry.active) continue
        if (entry.once) entry.active = false
        try {
          entry.fn.invoke(LuaValue.varargsOf(args))
        } catch (t: Throwable) {
          onError?.invoke(t.message ?: t.toString())
        }
      }
      listeners.removeAll { !it.active }
    }

    fun hasListeners(): Boolean = listeners.any { it.active }

    fun clear() = listeners.clear()
  }

  fun installGlobals(globals: Globals) {
    installVector3(globals)
    installVector2(globals)
    installCFrame(globals)
    installColor3(globals)
    installBrickColor(globals)
    installUDim(globals)
    installUDim2(globals)
    installMiscDatatypes(globals)
    installEnums(globals)
    installTypeof(globals)
  }

  private fun installTypeof(globals: Globals) {
    globals.set("typeof", object : OneArgFunction() {
      override fun call(arg: LuaValue): LuaValue {
        if (arg.istable()) {
          val tag = arg.get(KEY_TYPE)
          if (tag.isstring()) return tag
        }
        return LuaValue.valueOf(arg.typename())
      }
    })
  }

  // ---- Vector3 ----
  private val vec3Mt: LuaTable by lazy {
    val mt = LuaTable()
    mt.rawset("__add", object : TwoArgFunction() {
      override fun call(a: LuaValue, b: LuaValue): LuaValue {
        val va = extractVector3(a) ?: throw LuaError("Vector3 expected")
        val vb = extractVector3(b) ?: throw LuaError("Vector3 expected")
        return wrapVector3(va + vb)
      }
    })
    mt.rawset("__sub", object : TwoArgFunction() {
      override fun call(a: LuaValue, b: LuaValue): LuaValue {
        val va = extractVector3(a) ?: throw LuaError("Vector3 expected")
        val vb = extractVector3(b) ?: throw LuaError("Vector3 expected")
        return wrapVector3(va - vb)
      }
    })
    mt.rawset("__mul", object : TwoArgFunction() {
      override fun call(a: LuaValue, b: LuaValue): LuaValue {
        val va = extractVector3(a)
        val vb = extractVector3(b)
        return when {
          va != null && vb != null -> wrapVector3(Vector3(va.x * vb.x, va.y * vb.y, va.z * vb.z))
          va != null && b.isnumber() -> wrapVector3(va * b.tofloat())
          a.isnumber() && vb != null -> wrapVector3(vb * a.tofloat())
          else -> throw LuaError("Invalid Vector3 multiplication")
        }
      }
    })
    mt.rawset("__div", object : TwoArgFunction() {
      override fun call(a: LuaValue, b: LuaValue): LuaValue {
        val va = extractVector3(a) ?: throw LuaError("Vector3 expected")
        val vb = extractVector3(b)
        return if (vb != null) {
          wrapVector3(Vector3(va.x / vb.x, va.y / vb.y, va.z / vb.z))
        } else {
          val s = b.tofloat()
          wrapVector3(Vector3(va.x / s, va.y / s, va.z / s))
        }
      }
    })
    mt.rawset("__unm", object : OneArgFunction() {
      override fun call(a: LuaValue): LuaValue {
        val v = extractVector3(a) ?: throw LuaError("Vector3 expected")
        return wrapVector3(Vector3(-v.x, -v.y, -v.z))
      }
    })
    mt.rawset("__eq", object : TwoArgFunction() {
      override fun call(a: LuaValue, b: LuaValue): LuaValue =
        LuaBoolean.valueOf(extractVector3(a) == extractVector3(b))
    })
    mt.rawset("__tostring", object : OneArgFunction() {
      override fun call(a: LuaValue): LuaValue {
        val v = extractVector3(a) ?: Vector3.Zero
        return LuaValue.valueOf("${v.x}, ${v.y}, ${v.z}")
      }
    })
    mt
  }

  fun wrapVector3(v: Vector3): LuaTable {
    val tbl = LuaTable()
    tbl.rawset(KEY_TYPE, LuaValue.valueOf("Vector3"))
    tbl.rawset(KEY_RAW, LuaValue.userdataOf(v))
    tbl.rawset("X", LuaValue.valueOf(v.x.toDouble()))
    tbl.rawset("Y", LuaValue.valueOf(v.y.toDouble()))
    tbl.rawset("Z", LuaValue.valueOf(v.z.toDouble()))
    tbl.rawset("x", LuaValue.valueOf(v.x.toDouble()))
    tbl.rawset("y", LuaValue.valueOf(v.y.toDouble()))
    tbl.rawset("z", LuaValue.valueOf(v.z.toDouble()))
    val mag = v.magnitude()
    tbl.rawset("Magnitude", LuaValue.valueOf(mag.toDouble()))
    tbl.rawset("magnitude", LuaValue.valueOf(mag.toDouble()))
    tbl.rawset("Unit", LuaValue.NIL) // Avoid infinite recursion; resolved in __index
    val mt = LuaTable()
    for (k in vec3Mt.keys()) mt.rawset(k, vec3Mt.rawget(k))
    mt.rawset("__index", object : TwoArgFunction() {
      override fun call(self: LuaValue, key: LuaValue): LuaValue {
        val k = key.tojstring()
        if (k == "Unit" || k == "unit") {
          val m = v.magnitude()
          return wrapVector3(if (m > 1e-6f) v * (1f / m) else Vector3.Zero)
        }
        return when (k) {
          "Dot", "dot" -> object : TwoArgFunction() {
            override fun call(s: LuaValue, o: LuaValue): LuaValue {
              val b = extractVector3(o) ?: return LuaValue.ZERO
              return LuaValue.valueOf((v.x * b.x + v.y * b.y + v.z * b.z).toDouble())
            }
          }
          "Cross", "cross" -> object : TwoArgFunction() {
            override fun call(s: LuaValue, o: LuaValue): LuaValue {
              val b = extractVector3(o) ?: return wrapVector3(Vector3.Zero)
              return wrapVector3(Vector3(v.y * b.z - v.z * b.y, v.z * b.x - v.x * b.z, v.x * b.y - v.y * b.x))
            }
          }
          "Lerp", "lerp" -> object : ThreeArgFunction() {
            override fun call(s: LuaValue, goal: LuaValue, alpha: LuaValue): LuaValue {
              val g = extractVector3(goal) ?: v
              val a = alpha.tofloat()
              return wrapVector3(v + (g - v) * a)
            }
          }
          "Abs" -> object : OneArgFunction() {
            override fun call(s: LuaValue) = wrapVector3(Vector3(abs(v.x), abs(v.y), abs(v.z)))
          }
          "Floor" -> object : OneArgFunction() {
            override fun call(s: LuaValue) = wrapVector3(Vector3(floor(v.x), floor(v.y), floor(v.z)))
          }
          "Max" -> object : TwoArgFunction() {
            override fun call(s: LuaValue, o: LuaValue): LuaValue {
              val b = extractVector3(o) ?: return wrapVector3(v)
              return wrapVector3(Vector3(max(v.x, b.x), max(v.y, b.y), max(v.z, b.z)))
            }
          }
          "Min" -> object : TwoArgFunction() {
            override fun call(s: LuaValue, o: LuaValue): LuaValue {
              val b = extractVector3(o) ?: return wrapVector3(v)
              return wrapVector3(Vector3(min(v.x, b.x), min(v.y, b.y), min(v.z, b.z)))
            }
          }
          else -> LuaValue.NIL
        }
      }
    })
    tbl.setmetatable(mt)
    return tbl
  }

  fun extractVector3(v: LuaValue): Vector3? {
    if (!v.istable()) return null
    val raw = v.rawget(KEY_RAW)
    if (raw.isuserdata() && raw.touserdata() is Vector3) return raw.touserdata() as Vector3
    return null
  }

  private fun installVector3(globals: Globals) {
    val lib = LuaTable()
    lib.rawset("new", object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs =
        wrapVector3(
          Vector3(
            args.optdouble(1, 0.0).toFloat(),
            args.optdouble(2, 0.0).toFloat(),
            args.optdouble(3, 0.0).toFloat(),
          )
        )
    })
    lib.rawset("zero", wrapVector3(Vector3.Zero))
    lib.rawset("one", wrapVector3(Vector3.One))
    lib.rawset("xAxis", wrapVector3(Vector3(1f, 0f, 0f)))
    lib.rawset("yAxis", wrapVector3(Vector3(0f, 1f, 0f)))
    lib.rawset("zAxis", wrapVector3(Vector3(0f, 0f, 1f)))
    lib.rawset("FromNormalId", object : OneArgFunction() {
      override fun call(arg: LuaValue): LuaValue {
        val name = if (arg.istable()) arg.get("Name").tojstring() else arg.tojstring()
        val vec = when (name) {
          "Top" -> Vector3(0f, 1f, 0f)
          "Bottom" -> Vector3(0f, -1f, 0f)
          "Right" -> Vector3(1f, 0f, 0f)
          "Left" -> Vector3(-1f, 0f, 0f)
          "Back" -> Vector3(0f, 0f, 1f)
          else -> Vector3(0f, 0f, -1f)
        }
        return wrapVector3(vec)
      }
    })
    globals.set("Vector3", lib)
  }

  // ---- Vector2 ----
  data class Vector2Data(val x: Float, val y: Float)

  fun wrapVector2(x: Float, y: Float): LuaTable {
    val data = Vector2Data(x, y)
    val tbl = LuaTable()
    tbl.rawset(KEY_TYPE, LuaValue.valueOf("Vector2"))
    tbl.rawset(KEY_RAW, LuaValue.userdataOf(data))
    tbl.rawset("X", LuaValue.valueOf(x.toDouble()))
    tbl.rawset("Y", LuaValue.valueOf(y.toDouble()))
    tbl.rawset("Magnitude", LuaValue.valueOf(sqrt(x * x + y * y).toDouble()))
    val mt = LuaTable()
    mt.rawset("__add", object : TwoArgFunction() {
      override fun call(a: LuaValue, b: LuaValue): LuaValue {
        val va = extractVector2(a) ?: return LuaValue.NIL
        val vb = extractVector2(b) ?: return LuaValue.NIL
        return wrapVector2(va.x + vb.x, va.y + vb.y)
      }
    })
    mt.rawset("__sub", object : TwoArgFunction() {
      override fun call(a: LuaValue, b: LuaValue): LuaValue {
        val va = extractVector2(a) ?: return LuaValue.NIL
        val vb = extractVector2(b) ?: return LuaValue.NIL
        return wrapVector2(va.x - vb.x, va.y - vb.y)
      }
    })
    mt.rawset("__mul", object : TwoArgFunction() {
      override fun call(a: LuaValue, b: LuaValue): LuaValue {
        val va = extractVector2(a)
        val vb = extractVector2(b)
        return when {
          va != null && b.isnumber() -> wrapVector2(va.x * b.tofloat(), va.y * b.tofloat())
          a.isnumber() && vb != null -> wrapVector2(vb.x * a.tofloat(), vb.y * a.tofloat())
          va != null && vb != null -> wrapVector2(va.x * vb.x, va.y * vb.y)
          else -> LuaValue.NIL
        }
      }
    })
    mt.rawset("__tostring", object : OneArgFunction() {
      override fun call(a: LuaValue): LuaValue = LuaValue.valueOf("$x, $y")
    })
    tbl.setmetatable(mt)
    return tbl
  }

  fun extractVector2(v: LuaValue): Vector2Data? {
    if (!v.istable()) return null
    val raw = v.rawget(KEY_RAW)
    return if (raw.isuserdata() && raw.touserdata() is Vector2Data) raw.touserdata() as Vector2Data else null
  }

  private fun installVector2(globals: Globals) {
    val lib = LuaTable()
    lib.rawset("new", object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs =
        wrapVector2(args.optdouble(1, 0.0).toFloat(), args.optdouble(2, 0.0).toFloat())
    })
    lib.rawset("zero", wrapVector2(0f, 0f))
    lib.rawset("one", wrapVector2(1f, 1f))
    globals.set("Vector2", lib)
  }

  // ---- CFrame ----
  fun wrapCFrame(cf: CFrameData): LuaTable {
    val tbl = LuaTable()
    tbl.rawset(KEY_TYPE, LuaValue.valueOf("CFrame"))
    tbl.rawset(KEY_RAW, LuaValue.userdataOf(cf))
    val mt = LuaTable()
    mt.rawset("__index", object : TwoArgFunction() {
      override fun call(self: LuaValue, key: LuaValue): LuaValue =
        when (key.tojstring()) {
          "Position", "p" -> wrapVector3(cf.pos)
          "X" -> LuaValue.valueOf(cf.pos.x.toDouble())
          "Y" -> LuaValue.valueOf(cf.pos.y.toDouble())
          "Z" -> LuaValue.valueOf(cf.pos.z.toDouble())
          "LookVector", "lookVector" -> wrapVector3(cf.lookVector)
          "RightVector", "rightVector" -> wrapVector3(cf.right)
          "UpVector", "upVector" -> wrapVector3(cf.up)
          "Rotation" -> wrapCFrame(cf.copy(pos = Vector3.Zero))
          "Inverse", "inverse" -> object : OneArgFunction() {
            override fun call(s: LuaValue) = wrapCFrame(cf.inverse())
          }
          "ToWorldSpace", "toWorldSpace" -> object : TwoArgFunction() {
            override fun call(s: LuaValue, o: LuaValue): LuaValue {
              val other = extractCFrame(o) ?: CFrameData.Identity
              return wrapCFrame(cf * other)
            }
          }
          "ToObjectSpace", "toObjectSpace" -> object : TwoArgFunction() {
            override fun call(s: LuaValue, o: LuaValue): LuaValue {
              val other = extractCFrame(o) ?: CFrameData.Identity
              return wrapCFrame(cf.inverse() * other)
            }
          }
          "PointToWorldSpace" -> object : TwoArgFunction() {
            override fun call(s: LuaValue, o: LuaValue): LuaValue {
              val v = extractVector3(o) ?: Vector3.Zero
              return wrapVector3(cf * v)
            }
          }
          "PointToObjectSpace" -> object : TwoArgFunction() {
            override fun call(s: LuaValue, o: LuaValue): LuaValue {
              val v = extractVector3(o) ?: Vector3.Zero
              return wrapVector3(cf.inverse() * v)
            }
          }
          "Lerp" -> object : ThreeArgFunction() {
            override fun call(s: LuaValue, goal: LuaValue, alpha: LuaValue): LuaValue {
              val g = extractCFrame(goal) ?: cf
              val a = alpha.tofloat()
              return wrapCFrame(cf.copy(pos = cf.pos + (g.pos - cf.pos) * a))
            }
          }
          "ToEulerAnglesXYZ", "ToEulerAnglesYXZ", "ToOrientation" -> object : VarArgFunction() {
            override fun invoke(args: Varargs): Varargs {
              val deg = cf.toOrientationDeg()
              val rad = PI.toFloat() / 180f
              return LuaValue.varargsOf(
                arrayOf(
                  LuaValue.valueOf((deg.x * rad).toDouble()),
                  LuaValue.valueOf((deg.y * rad).toDouble()),
                  LuaValue.valueOf((deg.z * rad).toDouble()),
                )
              )
            }
          }
          else -> LuaValue.NIL
        }
    })
    mt.rawset("__mul", object : TwoArgFunction() {
      override fun call(a: LuaValue, b: LuaValue): LuaValue {
        val ca = extractCFrame(a) ?: throw LuaError("CFrame expected")
        val cb = extractCFrame(b)
        if (cb != null) return wrapCFrame(ca * cb)
        val vb = extractVector3(b)
        if (vb != null) return wrapVector3(ca * vb)
        throw LuaError("CFrame * requires CFrame or Vector3")
      }
    })
    mt.rawset("__add", object : TwoArgFunction() {
      override fun call(a: LuaValue, b: LuaValue): LuaValue {
        val ca = extractCFrame(a) ?: throw LuaError("CFrame expected")
        val vb = extractVector3(b) ?: throw LuaError("Vector3 expected")
        return wrapCFrame(ca.copy(pos = ca.pos + vb))
      }
    })
    mt.rawset("__sub", object : TwoArgFunction() {
      override fun call(a: LuaValue, b: LuaValue): LuaValue {
        val ca = extractCFrame(a) ?: throw LuaError("CFrame expected")
        val vb = extractVector3(b) ?: throw LuaError("Vector3 expected")
        return wrapCFrame(ca.copy(pos = ca.pos - vb))
      }
    })
    mt.rawset("__eq", object : TwoArgFunction() {
      override fun call(a: LuaValue, b: LuaValue): LuaValue =
        LuaBoolean.valueOf(extractCFrame(a) == extractCFrame(b))
    })
    mt.rawset("__tostring", object : OneArgFunction() {
      override fun call(a: LuaValue): LuaValue =
        LuaValue.valueOf("${cf.pos.x}, ${cf.pos.y}, ${cf.pos.z}")
    })
    tbl.setmetatable(mt)
    return tbl
  }

  fun extractCFrame(v: LuaValue): CFrameData? {
    if (!v.istable()) return null
    val raw = v.rawget(KEY_RAW)
    return if (raw.isuserdata() && raw.touserdata() is CFrameData) raw.touserdata() as CFrameData else null
  }

  private fun installCFrame(globals: Globals) {
    val lib = LuaTable()
    lib.rawset("new", object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs {
        val n = args.narg()
        return when {
          n == 0 -> wrapCFrame(CFrameData.Identity)
          n == 1 -> wrapCFrame(CFrameData(pos = extractVector3(args.arg(1)) ?: Vector3.Zero))
          n == 2 -> {
            val eye = extractVector3(args.arg(1)) ?: Vector3.Zero
            val target = extractVector3(args.arg(2)) ?: Vector3.Zero
            wrapCFrame(CFrameData.lookAt(eye, target))
          }
          n >= 12 -> {
            val p = Vector3(args.tofloat(1), args.tofloat(2), args.tofloat(3))
            val r = Vector3(args.tofloat(4), args.tofloat(7), args.tofloat(10))
            val u = Vector3(args.tofloat(5), args.tofloat(8), args.tofloat(11))
            val b = Vector3(args.tofloat(6), args.tofloat(9), args.tofloat(12))
            wrapCFrame(CFrameData(p, r, u, b))
          }
          else -> wrapCFrame(CFrameData(pos = Vector3(args.optdouble(1, 0.0).toFloat(), args.optdouble(2, 0.0).toFloat(), args.optdouble(3, 0.0).toFloat())))
        }
      }
    })
    val anglesFn = object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs =
        wrapCFrame(
          CFrameData.fromAnglesRad(
            args.optdouble(1, 0.0).toFloat(),
            args.optdouble(2, 0.0).toFloat(),
            args.optdouble(3, 0.0).toFloat(),
          )
        )
    }
    lib.rawset("Angles", anglesFn)
    lib.rawset("fromEulerAnglesXYZ", anglesFn)
    lib.rawset("fromEulerAnglesYXZ", anglesFn)
    lib.rawset("lookAt", object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs {
        val at = extractVector3(args.arg(1)) ?: Vector3.Zero
        val target = extractVector3(args.arg(2)) ?: Vector3.Zero
        val up = extractVector3(args.arg(3)) ?: Vector3(0f, 1f, 0f)
        return wrapCFrame(CFrameData.lookAt(at, target, up))
      }
    })
    lib.rawset("identity", wrapCFrame(CFrameData.Identity))
    globals.set("CFrame", lib)
  }

  // ---- Color3 ----
  fun wrapColor3(c: Color3): LuaTable {
    val tbl = LuaTable()
    tbl.rawset(KEY_TYPE, LuaValue.valueOf("Color3"))
    tbl.rawset(KEY_RAW, LuaValue.userdataOf(c))
    tbl.rawset("R", LuaValue.valueOf(c.r.toDouble()))
    tbl.rawset("G", LuaValue.valueOf(c.g.toDouble()))
    tbl.rawset("B", LuaValue.valueOf(c.b.toDouble()))
    tbl.rawset("r", LuaValue.valueOf(c.r.toDouble()))
    tbl.rawset("g", LuaValue.valueOf(c.g.toDouble()))
    tbl.rawset("b", LuaValue.valueOf(c.b.toDouble()))
    tbl.rawset("ToHex", object : OneArgFunction() {
      override fun call(s: LuaValue) = LuaValue.valueOf(c.toHex().removePrefix("#").lowercase())
    })
    tbl.rawset("Lerp", object : ThreeArgFunction() {
      override fun call(s: LuaValue, goal: LuaValue, alpha: LuaValue): LuaValue {
        val g = extractColor3(goal) ?: c
        val a = alpha.tofloat().coerceIn(0f, 1f)
        return wrapColor3(Color3(c.r + (g.r - c.r) * a, c.g + (g.g - c.g) * a, c.b + (g.b - c.b) * a))
      }
    })
    val mt = LuaTable()
    mt.rawset("__eq", object : TwoArgFunction() {
      override fun call(a: LuaValue, b: LuaValue) = LuaBoolean.valueOf(extractColor3(a) == extractColor3(b))
    })
    mt.rawset("__tostring", object : OneArgFunction() {
      override fun call(a: LuaValue) = LuaValue.valueOf("${c.r}, ${c.g}, ${c.b}")
    })
    tbl.setmetatable(mt)
    return tbl
  }

  fun extractColor3(v: LuaValue): Color3? {
    if (!v.istable()) return null
    val raw = v.rawget(KEY_RAW)
    return if (raw.isuserdata() && raw.touserdata() is Color3) raw.touserdata() as Color3 else null
  }

  private fun installColor3(globals: Globals) {
    val lib = LuaTable()
    lib.rawset("new", object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs =
        wrapColor3(
          Color3(
            args.optdouble(1, 0.0).toFloat().coerceIn(0f, 1f),
            args.optdouble(2, 0.0).toFloat().coerceIn(0f, 1f),
            args.optdouble(3, 0.0).toFloat().coerceIn(0f, 1f),
          )
        )
    })
    lib.rawset("fromRGB", object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs =
        wrapColor3(
          Color3.fromRgb(
            args.optint(1, 0),
            args.optint(2, 0),
            args.optint(3, 0),
          )
        )
    })
    lib.rawset("fromHex", object : OneArgFunction() {
      override fun call(arg: LuaValue): LuaValue =
        wrapColor3(Color3.fromHex(arg.tojstring()) ?: Color3())
    })
    lib.rawset("fromHSV", object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs {
        val h = ((args.optdouble(1, 0.0) % 1.0 + 1.0) % 1.0).toFloat() * 6f
        val s = args.optdouble(2, 1.0).toFloat().coerceIn(0f, 1f)
        val v = args.optdouble(3, 1.0).toFloat().coerceIn(0f, 1f)
        val i = floor(h).toInt()
        val f = h - i
        val p = v * (1f - s)
        val q = v * (1f - f * s)
        val t = v * (1f - (1f - f) * s)
        val (r, g, b) = when (i % 6) {
          0 -> Triple(v, t, p)
          1 -> Triple(q, v, p)
          2 -> Triple(p, v, t)
          3 -> Triple(p, q, v)
          4 -> Triple(t, p, v)
          else -> Triple(v, p, q)
        }
        return wrapColor3(Color3(r, g, b))
      }
    })
    globals.set("Color3", lib)
  }

  // ---- BrickColor ----
  fun wrapBrickColor(bc: BrickColor): LuaTable {
    val tbl = LuaTable()
    tbl.rawset(KEY_TYPE, LuaValue.valueOf("BrickColor"))
    tbl.rawset(KEY_RAW, LuaValue.userdataOf(bc))
    tbl.rawset("Name", LuaValue.valueOf(bc.name))
    tbl.rawset("Number", LuaValue.valueOf(bc.id))
    tbl.rawset("Color", wrapColor3(bc.color3))
    tbl.rawset("r", LuaValue.valueOf(bc.color3.r.toDouble()))
    tbl.rawset("g", LuaValue.valueOf(bc.color3.g.toDouble()))
    tbl.rawset("b", LuaValue.valueOf(bc.color3.b.toDouble()))
    val mt = LuaTable()
    mt.rawset("__eq", object : TwoArgFunction() {
      override fun call(a: LuaValue, b: LuaValue) = LuaBoolean.valueOf(extractBrickColor(a)?.id == extractBrickColor(b)?.id)
    })
    mt.rawset("__tostring", object : OneArgFunction() {
      override fun call(a: LuaValue) = LuaValue.valueOf(bc.name)
    })
    tbl.setmetatable(mt)
    return tbl
  }

  fun extractBrickColor(v: LuaValue): BrickColor? {
    if (!v.istable()) return null
    val raw = v.rawget(KEY_RAW)
    return if (raw.isuserdata() && raw.touserdata() is BrickColor) raw.touserdata() as BrickColor else null
  }

  private fun installBrickColor(globals: Globals) {
    val lib = LuaTable()
    lib.rawset("new", object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs {
        if (args.narg() >= 3 && args.arg(1).isnumber()) {
          val c = Color3(args.tofloat(1), args.tofloat(2), args.tofloat(3))
          return wrapBrickColor(BrickColor.nearest(c))
        }
        val first = args.arg1()
        if (first.isint()) return wrapBrickColor(BrickColor.fromId(first.toint()))
        extractColor3(first)?.let { return wrapBrickColor(BrickColor.nearest(it)) }
        return wrapBrickColor(BrickColor.fromName(first.tojstring()))
      }
    })
    lib.rawset("Random", object : ZeroArgFunction() {
      override fun call() = wrapBrickColor(BrickColor.palette64.random())
    })
    lib.rawset("palette", object : OneArgFunction() {
      override fun call(arg: LuaValue) =
        wrapBrickColor(BrickColor.palette64[arg.toint().mod(BrickColor.palette64.size)])
    })
    listOf(
      "White" to "White",
      "Gray" to "Medium stone grey",
      "DarkGray" to "Dark stone grey",
      "Black" to "Black",
      "Red" to "Bright red",
      "Yellow" to "Bright yellow",
      "Green" to "Bright green",
      "Blue" to "Bright blue",
    ).forEach { (fn, bcName) ->
      lib.rawset(fn, object : ZeroArgFunction() {
        override fun call() = wrapBrickColor(BrickColor.fromName(bcName))
      })
    }
    globals.set("BrickColor", lib)
  }

  // ---- UDim & UDim2 ----
  data class UDimData(val scale: Float, val offset: Int)

  fun wrapUDim(scale: Float, offset: Int): LuaTable {
    val d = UDimData(scale, offset)
    val tbl = LuaTable()
    tbl.rawset(KEY_TYPE, LuaValue.valueOf("UDim"))
    tbl.rawset(KEY_RAW, LuaValue.userdataOf(d))
    tbl.rawset("Scale", LuaValue.valueOf(scale.toDouble()))
    tbl.rawset("Offset", LuaValue.valueOf(offset))
    val mt = LuaTable()
    mt.rawset("__tostring", object : OneArgFunction() {
      override fun call(a: LuaValue) = LuaValue.valueOf("$scale, $offset")
    })
    tbl.setmetatable(mt)
    return tbl
  }

  fun extractUDim(v: LuaValue): UDimData? {
    if (!v.istable()) return null
    val raw = v.rawget(KEY_RAW)
    return if (raw.isuserdata() && raw.touserdata() is UDimData) raw.touserdata() as UDimData else null
  }

  private fun installUDim(globals: Globals) {
    val lib = LuaTable()
    lib.rawset("new", object : VarArgFunction() {
      override fun invoke(args: Varargs) =
        wrapUDim(args.optdouble(1, 0.0).toFloat(), args.optint(2, 0))
    })
    globals.set("UDim", lib)
  }

  fun wrapUDim2(u: UDim2): LuaTable {
    val tbl = LuaTable()
    tbl.rawset(KEY_TYPE, LuaValue.valueOf("UDim2"))
    tbl.rawset(KEY_RAW, LuaValue.userdataOf(u))
    val xDim = wrapUDim(u.xScale, u.xOffset)
    val yDim = wrapUDim(u.yScale, u.yOffset)
    tbl.rawset("X", xDim)
    tbl.rawset("Y", yDim)
    tbl.rawset("Width", xDim)
    tbl.rawset("Height", yDim)
    tbl.rawset("Lerp", object : ThreeArgFunction() {
      override fun call(s: LuaValue, goal: LuaValue, alpha: LuaValue): LuaValue {
        val g = extractUDim2(goal) ?: u
        val a = alpha.tofloat()
        return wrapUDim2(
          UDim2(
            u.xScale + (g.xScale - u.xScale) * a,
            (u.xOffset + (g.xOffset - u.xOffset) * a).toInt(),
            u.yScale + (g.yScale - u.yScale) * a,
            (u.yOffset + (g.yOffset - u.yOffset) * a).toInt(),
          )
        )
      }
    })
    val mt = LuaTable()
    mt.rawset("__add", object : TwoArgFunction() {
      override fun call(a: LuaValue, b: LuaValue): LuaValue {
        val ua = extractUDim2(a) ?: return LuaValue.NIL
        val ub = extractUDim2(b) ?: return LuaValue.NIL
        return wrapUDim2(UDim2(ua.xScale + ub.xScale, ua.xOffset + ub.xOffset, ua.yScale + ub.yScale, ua.yOffset + ub.yOffset))
      }
    })
    mt.rawset("__sub", object : TwoArgFunction() {
      override fun call(a: LuaValue, b: LuaValue): LuaValue {
        val ua = extractUDim2(a) ?: return LuaValue.NIL
        val ub = extractUDim2(b) ?: return LuaValue.NIL
        return wrapUDim2(UDim2(ua.xScale - ub.xScale, ua.xOffset - ub.xOffset, ua.yScale - ub.yScale, ua.yOffset - ub.yOffset))
      }
    })
    mt.rawset("__tostring", object : OneArgFunction() {
      override fun call(a: LuaValue) = LuaValue.valueOf(u.formatted())
    })
    tbl.setmetatable(mt)
    return tbl
  }

  fun extractUDim2(v: LuaValue): UDim2? {
    if (!v.istable()) return null
    val raw = v.rawget(KEY_RAW)
    return if (raw.isuserdata() && raw.touserdata() is UDim2) raw.touserdata() as UDim2 else null
  }

  private fun installUDim2(globals: Globals) {
    val lib = LuaTable()
    lib.rawset("new", object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs {
        if (args.narg() == 2) {
          val xd = extractUDim(args.arg(1)) ?: UDimData(0f, 0)
          val yd = extractUDim(args.arg(2)) ?: UDimData(0f, 0)
          return wrapUDim2(UDim2(xd.scale, xd.offset, yd.scale, yd.offset))
        }
        return wrapUDim2(
          UDim2(
            args.optdouble(1, 0.0).toFloat(),
            args.optint(2, 0),
            args.optdouble(3, 0.0).toFloat(),
            args.optint(4, 0),
          )
        )
      }
    })
    lib.rawset("fromScale", object : VarArgFunction() {
      override fun invoke(args: Varargs) =
        wrapUDim2(UDim2(args.optdouble(1, 0.0).toFloat(), 0, args.optdouble(2, 0.0).toFloat(), 0))
    })
    lib.rawset("fromOffset", object : VarArgFunction() {
      override fun invoke(args: Varargs) =
        wrapUDim2(UDim2(0f, args.optint(1, 0), 0f, args.optint(2, 0)))
    })
    globals.set("UDim2", lib)
  }

  // ---- Misc Datatypes: NumberRange, ColorSequence, NumberSequence, Rect, DockWidgetPluginGuiInfo ----
  private fun installMiscDatatypes(globals: Globals) {
    val nr = LuaTable()
    nr.rawset("new", object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs {
        val lo = args.optdouble(1, 0.0)
        val hi = args.optdouble(2, lo)
        val t = LuaTable()
        t.rawset(KEY_TYPE, LuaValue.valueOf("NumberRange"))
        t.rawset("Min", LuaValue.valueOf(lo))
        t.rawset("Max", LuaValue.valueOf(hi))
        return t
      }
    })
    globals.set("NumberRange", nr)

    val rect = LuaTable()
    rect.rawset("new", object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs {
        val t = LuaTable()
        t.rawset(KEY_TYPE, LuaValue.valueOf("Rect"))
        return t
      }
    })
    globals.set("Rect", rect)

    val cs = LuaTable()
    cs.rawset("new", object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs {
        val t = LuaTable()
        t.rawset(KEY_TYPE, LuaValue.valueOf("ColorSequence"))
        val first = args.arg1()
        val c1 = extractColor3(first) ?: Color3()
        val c2 = if (args.narg() >= 2) extractColor3(args.arg(2)) ?: c1 else c1
        t.rawset(KEY_RAW, LuaValue.userdataOf(c1 to c2))
        return t
      }
    })
    globals.set("ColorSequence", cs)

    val csk = LuaTable()
    csk.rawset("new", object : TwoArgFunction() {
      override fun call(time: LuaValue, value: LuaValue): LuaValue {
        val t = LuaTable()
        t.rawset("Time", time)
        t.rawset("Value", value)
        return t
      }
    })
    globals.set("ColorSequenceKeypoint", csk)

    val ns = LuaTable()
    ns.rawset("new", object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs {
        val t = LuaTable()
        t.rawset(KEY_TYPE, LuaValue.valueOf("NumberSequence"))
        return t
      }
    })
    globals.set("NumberSequence", ns)

    val dockInfo = LuaTable()
    dockInfo.rawset("new", object : VarArgFunction() {
      override fun invoke(args: Varargs): Varargs {
        val dockEnum = args.arg(1)
        val dockName = if (dockEnum.istable()) dockEnum.get("Name").tojstring() else dockEnum.optjstring("Float")
        val initEnabled = args.optboolean(2, false)
        val overrideRestore = args.optboolean(3, false)
        val w = args.optdouble(4, 250.0).toFloat().coerceIn(160f, 520f)
        val h = args.optdouble(5, 220.0).toFloat().coerceIn(140f, 520f)
        val minW = args.optdouble(6, 160.0).toFloat()
        val minH = args.optdouble(7, 140.0).toFloat()
        val data = DockWidgetInfoData(dockName, initEnabled, overrideRestore, w, h, minW, minH)
        val t = LuaTable()
        t.rawset(KEY_TYPE, LuaValue.valueOf("DockWidgetPluginGuiInfo"))
        t.rawset(KEY_RAW, LuaValue.userdataOf(data))
        t.rawset("InitialDockState", dockEnum)
        t.rawset("InitialEnabled", LuaBoolean.valueOf(initEnabled))
        t.rawset("FloatingXSize", LuaValue.valueOf(w.toDouble()))
        t.rawset("FloatingYSize", LuaValue.valueOf(h.toDouble()))
        return t
      }
    })
    globals.set("DockWidgetPluginGuiInfo", dockInfo)
  }

  // ---- Dynamic Enum System ----
  private fun enumItemTable(enumTypeName: String, name: String, value: Int): LuaTable {
    val item = LuaTable()
    item.rawset(KEY_TYPE, LuaValue.valueOf("EnumItem"))
    item.rawset("Name", LuaValue.valueOf(name))
    item.rawset("Value", LuaValue.valueOf(value))
    item.rawset("EnumType", LuaValue.valueOf(enumTypeName))
    val mt = LuaTable()
    mt.rawset("__eq", object : TwoArgFunction() {
      override fun call(a: LuaValue, b: LuaValue): LuaValue =
        LuaBoolean.valueOf(a.get("Name").tojstring() == b.get("Name").tojstring() && a.get("EnumType").tojstring() == b.get("EnumType").tojstring())
    })
    mt.rawset("__tostring", object : OneArgFunction() {
      override fun call(a: LuaValue) = LuaValue.valueOf("Enum.$enumTypeName.$name")
    })
    item.setmetatable(mt)
    return item
  }

  private fun enumTypeTable(enumName: String, entries: List<Pair<String, Int>>): LuaTable {
    val tbl = LuaTable()
    tbl.rawset(KEY_TYPE, LuaValue.valueOf("Enum"))
    val itemsList = entries.map { (n, v) -> enumItemTable(enumName, n, v) }
    itemsList.forEach { itTbl -> tbl.rawset(itTbl.get("Name"), itTbl) }
    tbl.rawset("GetEnumItems", object : OneArgFunction() {
      override fun call(s: LuaValue): LuaValue {
        val arr = LuaTable()
        itemsList.forEachIndexed { idx, it -> arr.rawset(idx + 1, it) }
        return arr
      }
    })
    val mt = LuaTable()
    mt.rawset("__index", object : TwoArgFunction() {
      override fun call(self: LuaValue, key: LuaValue): LuaValue {
        val name = key.tojstring()
        val created = enumItemTable(enumName, name, name.hashCode() and 0xFF)
        tbl.rawset(key, created)
        return created
      }
    })
    tbl.setmetatable(mt)
    return tbl
  }

  private fun installEnums(globals: Globals) {
    val root = LuaTable()
    root.rawset(KEY_TYPE, LuaValue.valueOf("Enums"))

    root.rawset("Material", enumTypeTable("Material", RobloxMaterial.entries.map { it.name to it.value }))
    root.rawset("PartType", enumTypeTable("PartType", PartType.entries.map { it.name to it.value }))
    root.rawset("NormalId", enumTypeTable("NormalId", NormalId.entries.map { it.name to it.value }))
    root.rawset("SurfaceType", enumTypeTable("SurfaceType", SurfaceType.entries.map { it.name to it.value }))
    root.rawset(
      "InitialDockState",
      enumTypeTable("InitialDockState", listOf("Top" to 0, "Bottom" to 1, "Left" to 2, "Right" to 3, "Float" to 4)),
    )
    root.rawset("FillDirection", enumTypeTable("FillDirection", listOf("Horizontal" to 0, "Vertical" to 1)))
    root.rawset("HorizontalAlignment", enumTypeTable("HorizontalAlignment", listOf("Center" to 0, "Left" to 1, "Right" to 2)))
    root.rawset("VerticalAlignment", enumTypeTable("VerticalAlignment", listOf("Center" to 0, "Top" to 1, "Bottom" to 2)))
    root.rawset("SortOrder", enumTypeTable("SortOrder", listOf("Name" to 0, "LayoutOrder" to 1, "Custom" to 2)))
    root.rawset("TextXAlignment", enumTypeTable("TextXAlignment", listOf("Left" to 0, "Right" to 1, "Center" to 2)))
    root.rawset("TextYAlignment", enumTypeTable("TextYAlignment", listOf("Top" to 0, "Center" to 1, "Bottom" to 2)))
    root.rawset("Font", enumTypeTable("Font", listOf("SourceSans" to 3, "SourceSansBold" to 4, "GothamMedium" to 18, "GothamBold" to 19, "Roboto" to 34, "RobotoMono" to 39, "Code" to 23)))
    root.rawset("ScrollingDirection", enumTypeTable("ScrollingDirection", listOf("X" to 1, "Y" to 2, "XY" to 4)))
    root.rawset("ApplyStrokeMode", enumTypeTable("ApplyStrokeMode", listOf("Contextual" to 0, "Border" to 1)))
    root.rawset("Technology", enumTypeTable("Technology", listOf("Voxel" to 1, "Compatibility" to 2, "ShadowMap" to 3, "Future" to 4)))
    root.rawset("EasingStyle", enumTypeTable("EasingStyle", listOf("Linear" to 0, "Sine" to 1, "Back" to 2, "Quad" to 3, "Quart" to 4, "Quint" to 5, "Bounce" to 6, "Elastic" to 7)))
    root.rawset("EasingDirection", enumTypeTable("EasingDirection", listOf("In" to 0, "Out" to 1, "InOut" to 2)))
    root.rawset("HumanoidRigType", enumTypeTable("HumanoidRigType", listOf("R6" to 0, "R15" to 1)))
    root.rawset("CameraMode", enumTypeTable("CameraMode", listOf("Classic" to 0, "LockFirstPerson" to 1)))

    val mt = LuaTable()
    mt.rawset("__index", object : TwoArgFunction() {
      override fun call(self: LuaValue, key: LuaValue): LuaValue {
        val t = enumTypeTable(key.tojstring(), emptyList())
        root.rawset(key, t)
        return t
      }
    })
    root.setmetatable(mt)
    globals.set("Enum", root)
  }
}
