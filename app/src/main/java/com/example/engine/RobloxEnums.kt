package com.example.engine

/**
 * Verified Roblox Engine Enums matching actual Roblox Studio specifications.
 */
enum class RobloxMaterial(val displayName: String, val value: Int, val roughness: Float) {
  Plastic("Plastic", 256, 0.55f),
  SmoothPlastic("SmoothPlastic", 272, 0.2f),
  Neon("Neon", 288, 0.05f),
  Wood("Wood", 512, 0.72f),
  WoodPlanks("WoodPlanks", 528, 0.75f),
  Marble("Marble", 784, 0.25f),
  Slate("Slate", 800, 0.78f),
  Concrete("Concrete", 816, 0.85f),
  Granite("Granite", 832, 0.65f),
  Brick("Brick", 848, 0.82f),
  Pebble("Pebble", 864, 0.88f),
  Cobblestone("Cobblestone", 880, 0.84f),
  CorrodedMetal("CorrodedMetal", 1040, 0.68f),
  DiamondPlate("DiamondPlate", 1056, 0.38f),
  Foil("Foil", 1072, 0.18f),
  Metal("Metal", 1088, 0.30f),
  Grass("Grass", 1280, 0.90f),
  Sand("Sand", 1296, 0.92f),
  Fabric("Fabric", 1312, 0.86f),
  Snow("Snow", 1328, 0.80f),
  Mud("Mud", 1344, 0.94f),
  Ground("Ground", 1360, 0.90f),
  Rock("Rock", 1376, 0.85f),
  Ice("Ice", 1536, 0.12f),
  Glacier("Glacier", 1552, 0.22f),
  Glass("Glass", 1568, 0.08f),
  ForceField("ForceField", 1584, 0.10f),
  Asphalt("Asphalt", 1600, 0.86f),
  Basalt("Basalt", 1616, 0.82f),
  CrackedLava("CrackedLava", 1632, 0.70f),
  LeafyGrass("LeafyGrass", 1648, 0.88f),
  Limestone("Limestone", 1664, 0.82f),
  Pavement("Pavement", 1680, 0.78f),
  Salt("Salt", 1696, 0.76f),
  Sandstone("Sandstone", 1712, 0.84f),
  Cardboard("Cardboard", 1728, 0.80f),
  Carpet("Carpet", 1744, 0.92f),
  CeramicTiles("CeramicTiles", 1760, 0.30f),
  Clay("Clay", 1776, 0.76f),
  Masonry("Masonry", 1792, 0.82f),
  Planks("Planks", 1808, 0.75f),
  RoofingShingles("RoofingShingles", 1824, 0.80f),
  Rust("Rust", 1840, 0.74f),
  SmoothSlate("SmoothSlate", 1856, 0.45f),
  Air("Air", 17920, 0.0f);

  companion object {
    val partMaterials: List<RobloxMaterial> = entries.filter { it != Air }

    fun fromName(name: String): RobloxMaterial =
      entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: Plastic

    fun fromValue(value: Int): RobloxMaterial =
      entries.firstOrNull { it.value == value } ?: Plastic
  }
}

enum class SurfaceType(val displayName: String, val value: Int) {
  Smooth("Smooth", 0),
  Glue("Glue", 1),
  Weld("Weld", 2),
  Studs("Studs", 3),
  Inlet("Inlet", 4),
  Universal("Universal", 5),
  Hinge("Hinge", 6),
  Motor("Motor", 7),
  SmoothNoOutlines("SmoothNoOutlines", 10);

  companion object {
    val selectableTypes: List<SurfaceType> =
      listOf(Glue, Weld, Studs, Inlet, Universal, Hinge, Motor, Smooth)

    fun fromValue(value: Int): SurfaceType =
      entries.firstOrNull { it.value == value } ?: Smooth
  }
}

enum class NormalId(val displayName: String, val value: Int) {
  Right("Right", 0),
  Top("Top", 1),
  Back("Back", 2),
  Left("Left", 3),
  Bottom("Bottom", 4),
  Front("Front", 5);

  companion object {
    fun fromValue(value: Int): NormalId =
      entries.firstOrNull { it.value == value } ?: Top
  }
}

enum class PartType(val displayName: String, val value: Int) {
  Ball("Ball", 0),
  Block("Block", 1),
  Cylinder("Cylinder", 2),
  Wedge("Wedge", 3),
  CornerWedge("CornerWedge", 4);

  companion object {
    fun fromValue(value: Int): PartType =
      entries.firstOrNull { it.value == value } ?: Block
  }
}

enum class GameAvatarType(val displayName: String) {
  R6("R6"),
  R15("R15"),
  PlayerChoice("PlayerChoice"),
}

enum class StudioRibbonTab(val title: String) {
  File("File"),
  Home("Home"),
  Model("Model"),
  Avatar("Avatar"),
  UI("UI"),
  Test("Test"),
  View("View"),
  Plugins("Plugins"),
}

enum class EditorTool(val label: String) {
  Select("Select"),
  Move("Move"),
  Scale("Scale"),
  Rotate("Rotate"),
}

enum class OutputLogLevel {
  Info,
  Warning,
  Error,
  Print,
}

enum class PlaceTemplateType(
  val title: String,
  val subtitle: String,
  val description: String,
) {
  Baseplate(
    title = "Baseplate",
    subtitle = "Modern 2048x16x2048",
    description = "Clean grid-textured baseplate with SpawnLocation and modern lighting.",
  ),
  ClassicBaseplate(
    title = "Classic Baseplate",
    subtitle = "Legacy 512x20x512 Studs",
    description = "Nostalgic Medium stone grey studded baseplate with classic SpawnLocation.",
  ),
  EmptyPlace(
    title = "Empty Place",
    subtitle = "Blank World",
    description = "Minimal DataModel services and skybox ready for custom builds.",
  ),
}
