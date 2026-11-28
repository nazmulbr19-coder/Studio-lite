package com.example.engine

import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class Vector3(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f) {
  operator fun plus(other: Vector3) = Vector3(x + other.x, y + other.y, z + other.z)
  operator fun minus(other: Vector3) = Vector3(x - other.x, y - other.y, z - other.z)
  operator fun times(scalar: Float) = Vector3(x * scalar, y * scalar, z * scalar)

  fun magnitude(): Float = sqrt(x * x + y * y + z * z)

  fun formatted(): String =
    "${trimFloat(x)}, ${trimFloat(y)}, ${trimFloat(z)}"

  companion object {
    val Zero = Vector3(0f, 0f, 0f)
    val One = Vector3(1f, 1f, 1f)

    fun parse(text: String): Vector3? {
      val parts = text.split(",", " ").mapNotNull { it.trim().toFloatOrNull() }
      return if (parts.size >= 3) Vector3(parts[0], parts[1], parts[2]) else null
    }
  }
}

data class Color3(val r: Float = 0.639f, val g: Float = 0.635f, val b: Float = 0.647f) {
  fun toComposeColor(alpha: Float = 1f): Color =
    Color(
      red = r.coerceIn(0f, 1f),
      green = g.coerceIn(0f, 1f),
      blue = b.coerceIn(0f, 1f),
      alpha = alpha.coerceIn(0f, 1f),
    )

  fun toRgbTriple(): Triple<Int, Int, Int> =
    Triple(
      (r.coerceIn(0f, 1f) * 255f).roundToInt(),
      (g.coerceIn(0f, 1f) * 255f).roundToInt(),
      (b.coerceIn(0f, 1f) * 255f).roundToInt(),
    )

  fun toHex(): String {
    val (ri, gi, bi) = toRgbTriple()
    return "#%02X%02X%02X".format(ri, gi, bi)
  }

  companion object {
    fun fromRgb(r: Int, g: Int, b: Int) =
      Color3(
        (r.coerceIn(0, 255)) / 255f,
        (g.coerceIn(0, 255)) / 255f,
        (b.coerceIn(0, 255)) / 255f,
      )

    fun fromHex(hex: String): Color3? {
      val clean = hex.trim().removePrefix("#")
      if (clean.length != 6) return null
      val value = clean.toIntOrNull(16) ?: return null
      val r = (value shr 16) and 0xFF
      val g = (value shr 8) and 0xFF
      val b = value and 0xFF
      return fromRgb(r, g, b)
    }
  }
}

data class UDim2(
  val xScale: Float = 0f,
  val xOffset: Int = 0,
  val yScale: Float = 0f,
  val yOffset: Int = 0,
) {
  fun formatted(): String = "{$xScale, $xOffset}, {$yScale, $yOffset}"
}

private fun trimFloat(v: Float): String {
  val rounded = (v * 100f).roundToInt() / 100f
  return if (rounded == rounded.toInt().toFloat()) {
    rounded.toInt().toString()
  } else {
    rounded.toString()
  }
}
