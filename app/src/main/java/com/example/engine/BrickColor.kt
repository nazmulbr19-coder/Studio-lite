package com.example.engine

import kotlin.math.abs

/**
 * Verified Roblox BrickColor palette (64 standard Studio palette entries + canonical IDs).
 */
data class BrickColor(
  val id: Int,
  val name: String,
  val r: Int,
  val g: Int,
  val b: Int,
) {
  val color3: Color3
    get() = Color3(r / 255f, g / 255f, b / 255f)

  companion object {
    val palette64: List<BrickColor> =
      listOf(
        BrickColor(1, "White", 242, 243, 243),
        BrickColor(2, "Grey", 161, 165, 162),
        BrickColor(3, "Light yellow", 249, 233, 153),
        BrickColor(5, "Brick yellow", 215, 197, 154),
        BrickColor(6, "Light green (Mint)", 194, 218, 184),
        BrickColor(9, "Light reddish violet", 232, 186, 200),
        BrickColor(11, "Pastel Blue", 128, 187, 219),
        BrickColor(12, "Light orange brown", 203, 132, 66),
        BrickColor(18, "Nougat", 204, 142, 105),
        BrickColor(21, "Bright red", 196, 40, 28),
        BrickColor(22, "Med. reddish violet", 196, 112, 160),
        BrickColor(23, "Bright blue", 13, 105, 172),
        BrickColor(24, "Bright yellow", 245, 205, 48),
        BrickColor(25, "Earth orange", 98, 71, 50),
        BrickColor(26, "Black", 27, 42, 53),
        BrickColor(27, "Dark grey", 109, 110, 108),
        BrickColor(28, "Dark green", 40, 127, 71),
        BrickColor(29, "Medium green", 161, 196, 140),
        BrickColor(36, "Lig. Yellowich orange", 243, 207, 155),
        BrickColor(37, "Bright green", 75, 151, 75),
        BrickColor(38, "Dark orange", 160, 95, 53),
        BrickColor(39, "Light bluish violet", 193, 202, 222),
        BrickColor(40, "Transparent", 236, 236, 236),
        BrickColor(41, "Tr. Red", 205, 84, 75),
        BrickColor(42, "Tr. Lg blue", 193, 223, 240),
        BrickColor(43, "Tr. Blue", 123, 182, 232),
        BrickColor(44, "Tr. Yellow", 247, 241, 141),
        BrickColor(45, "Light blue", 180, 210, 228),
        BrickColor(47, "Tr. Flu. Reddish orange", 217, 133, 108),
        BrickColor(48, "Tr. Green", 132, 182, 141),
        BrickColor(49, "Tr. Flu. Green", 248, 241, 132),
        BrickColor(50, "Phosph. White", 236, 232, 222),
        BrickColor(100, "Light red", 238, 196, 182),
        BrickColor(101, "Medium red", 218, 134, 122),
        BrickColor(102, "Medium blue", 110, 153, 202),
        BrickColor(103, "Light grey", 199, 193, 183),
        BrickColor(104, "Bright violet", 107, 50, 124),
        BrickColor(105, "Br. yellowish orange", 226, 155, 64),
        BrickColor(106, "Bright orange", 218, 133, 65),
        BrickColor(107, "Bright bluish green", 0, 143, 156),
        BrickColor(108, "Earth yellow", 104, 92, 67),
        BrickColor(110, "Bright bluish violet", 67, 84, 147),
        BrickColor(111, "Tr. Brown", 191, 183, 177),
        BrickColor(112, "Medium bluish violet", 104, 116, 172),
        BrickColor(113, "Tr. Medi. reddish violet", 229, 173, 200),
        BrickColor(115, "Med. yellowish green", 199, 210, 60),
        BrickColor(116, "Med. bluish green", 85, 165, 175),
        BrickColor(118, "Light bluish green", 183, 215, 213),
        BrickColor(119, "Br. yellowish green", 164, 189, 71),
        BrickColor(120, "Lig. yellowish green", 217, 228, 167),
        BrickColor(121, "Med. yellowish orange", 231, 172, 88),
        BrickColor(123, "Br. reddish orange", 211, 111, 76),
        BrickColor(124, "Bright reddish violet", 146, 57, 120),
        BrickColor(125, "Light orange", 236, 174, 134),
        BrickColor(126, "Bright bluish light green", 43, 167, 153),
        BrickColor(127, "Light purple", 194, 133, 158),
        BrickColor(128, "Medium purple", 125, 93, 138),
        BrickColor(129, "Light pink", 239, 184, 194),
        BrickColor(131, "Dark orange brown", 136, 85, 58),
        BrickColor(133, "Bird blue", 112, 142, 183),
        BrickColor(199, "Dark stone grey", 99, 95, 98),
        BrickColor(194, "Medium stone grey", 163, 162, 165),
        BrickColor(208, "Light stone grey", 229, 228, 223),
        BrickColor(137, "Dark blue", 20, 67, 116),
      )

    val MediumStoneGrey = BrickColor(194, "Medium stone grey", 163, 162, 165)
    val DarkStoneGrey = BrickColor(199, "Dark stone grey", 99, 95, 98)
    val BrightBlue = BrickColor(23, "Bright blue", 13, 105, 172)
    val BrightYellow = BrickColor(24, "Bright yellow", 245, 205, 48)
    val BrightGreen = BrickColor(37, "Bright green", 75, 151, 75)

    private val extraAvatarColors: Map<Int, BrickColor> =
      mapOf(
        192 to BrickColor(192, "Reddish brown", 105, 64, 40),
        217 to BrickColor(217, "Brown", 124, 92, 70),
        226 to BrickColor(226, "Cool yellow", 253, 234, 141),
        305 to BrickColor(305, "Grime", 127, 142, 100),
        317 to BrickColor(317, "Olive", 193, 190, 66),
        330 to BrickColor(330, "Alder", 180, 128, 255),
        361 to BrickColor(361, "Dirt brown", 86, 66, 54),
        1001 to BrickColor(1001, "Institutional white", 248, 248, 248),
        1002 to BrickColor(1002, "Mid gray", 205, 205, 205),
        1003 to BrickColor(1003, "Really black", 17, 17, 17),
        1004 to BrickColor(1004, "Really red", 255, 0, 0),
        1005 to BrickColor(1005, "Deep orange", 255, 176, 0),
        1010 to BrickColor(1010, "Really blue", 0, 0, 255),
        1020 to BrickColor(1020, "Lime green", 0, 255, 0),
        1030 to BrickColor(1030, "Gold", 239, 184, 56),
      )

    fun fromId(id: Int): BrickColor =
      palette64.firstOrNull { it.id == id } ?: extraAvatarColors[id] ?: MediumStoneGrey

    fun fromNumber(number: Int): BrickColor = fromId(number)

    fun fromName(name: String): BrickColor =
      palette64.firstOrNull { it.name.equals(name, ignoreCase = true) }
        ?: extraAvatarColors.values.firstOrNull { it.name.equals(name, ignoreCase = true) }
        ?: MediumStoneGrey

    fun nearest(color: Color3): BrickColor {
      val cr = (color.r * 255f).toInt()
      val cg = (color.g * 255f).toInt()
      val cb = (color.b * 255f).toInt()
      return palette64.minByOrNull {
        abs(it.r - cr) + abs(it.g - cg) + abs(it.b - cb)
      } ?: MediumStoneGrey
    }
  }
}
