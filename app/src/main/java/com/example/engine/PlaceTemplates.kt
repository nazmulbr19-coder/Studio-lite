package com.example.engine

/**
 * Generates canonical Roblox Studio PlaceTemplates matching actual Explorer hierarchy and properties.
 */
object PlaceTemplates {

  val canonicalServiceNames: List<String> =
    listOf(
      "Workspace",
      "Players",
      "Lighting",
      "MaterialService",
      "ReplicatedFirst",
      "ReplicatedStorage",
      "ServerScriptService",
      "ServerStorage",
      "StarterGui",
      "StarterPack",
      "StarterPlayer",
      "Teams",
      "SoundService",
    )

  fun create(type: PlaceTemplateType): List<RobloxInstance> {
    val workspaceChildren =
      when (type) {
        PlaceTemplateType.Baseplate ->
          listOf(
            RobloxInstance(
              id = "SVC_Camera",
              className = "Camera",
              name = "Camera",
              attributes = mapOf("FieldOfView" to "70", "CameraType" to "Fixed"),
            ),
            RobloxInstance(
              id = "SVC_Terrain",
              className = "Terrain",
              name = "Terrain",
              attributes = mapOf("WaterTransparency" to "0.3", "WaterWaveSize" to "0.15"),
            ),
            RobloxInstance(
              id = "OBJ_Baseplate",
              className = "Part",
              name = "Baseplate",
              position = Vector3(0f, -8f, 0f),
              size = Vector3(2048f, 16f, 2048f),
              color = Color3.fromRgb(91, 93, 105),
              brickColorName = "Dark stone grey",
              material = RobloxMaterial.Plastic,
              anchored = true,
              locked = true,
              children =
                listOf(
                  RobloxInstance(
                    id = "OBJ_BaseplateTexture",
                    className = "Texture",
                    name = "Texture",
                    color = Color3.fromRgb(0, 0, 0),
                    transparency = 0.8f,
                    attributes =
                      mapOf(
                        "Face" to "Top",
                        "StudsPerTileU" to "8",
                        "StudsPerTileV" to "8",
                        "Texture" to "rbxassetid://6372755229",
                      ),
                  )
                ),
            ),
            RobloxInstance(
              id = "OBJ_SpawnLocation",
              className = "SpawnLocation",
              name = "SpawnLocation",
              position = Vector3(0f, 0.5f, 0f),
              size = Vector3(12f, 1f, 12f),
              color = BrickColor.MediumStoneGrey.color3,
              brickColorName = BrickColor.MediumStoneGrey.name,
              material = RobloxMaterial.SmoothPlastic,
              anchored = true,
              attributes = mapOf("Neutral" to "true", "Duration" to "0"),
              children =
                listOf(
                  RobloxInstance(
                    id = "OBJ_SpawnDecal",
                    className = "Decal",
                    name = "Decal",
                    attributes =
                      mapOf(
                        "Face" to "Top",
                        "Texture" to "rbxasset://textures/SpawnLocation.png",
                      ),
                  )
                ),
            ),
          )
        PlaceTemplateType.ClassicBaseplate ->
          listOf(
            RobloxInstance(
              id = "SVC_Camera",
              className = "Camera",
              name = "Camera",
              attributes = mapOf("FieldOfView" to "70", "CameraType" to "Fixed"),
            ),
            RobloxInstance(
              id = "SVC_Terrain",
              className = "Terrain",
              name = "Terrain",
            ),
            RobloxInstance(
              id = "OBJ_ClassicBaseplate",
              className = "Part",
              name = "Baseplate",
              position = Vector3(0f, -10f, 0f),
              size = Vector3(512f, 20f, 512f),
              color = BrickColor.MediumStoneGrey.color3,
              brickColorName = BrickColor.MediumStoneGrey.name,
              material = RobloxMaterial.Plastic,
              topSurface = SurfaceType.Studs,
              bottomSurface = SurfaceType.Inlet,
              anchored = true,
              locked = true,
            ),
            RobloxInstance(
              id = "OBJ_ClassicSpawn",
              className = "SpawnLocation",
              name = "SpawnLocation",
              position = Vector3(0f, 0.5f, 0f),
              size = Vector3(6f, 1f, 6f),
              color = BrickColor.MediumStoneGrey.color3,
              brickColorName = BrickColor.MediumStoneGrey.name,
              material = RobloxMaterial.Plastic,
              topSurface = SurfaceType.Studs,
              anchored = true,
              attributes = mapOf("Neutral" to "true", "Duration" to "0"),
              children =
                listOf(
                  RobloxInstance(
                    id = "OBJ_ClassicSpawnDecal",
                    className = "Decal",
                    name = "Decal",
                    attributes =
                      mapOf(
                        "Face" to "Top",
                        "Texture" to "rbxasset://textures/SpawnLocation.png",
                      ),
                  )
                ),
            ),
          )
        PlaceTemplateType.EmptyPlace ->
          listOf(
            RobloxInstance(
              id = "SVC_Camera",
              className = "Camera",
              name = "Camera",
              attributes = mapOf("FieldOfView" to "70", "CameraType" to "Fixed"),
            ),
            RobloxInstance(
              id = "SVC_Terrain",
              className = "Terrain",
              name = "Terrain",
            ),
          )
      }

    return listOf(
      RobloxInstance(
        id = "SVC_Workspace",
        className = "Workspace",
        name = "Workspace",
        isService = true,
        children = workspaceChildren,
      ),
      RobloxInstance(
        id = "SVC_Players",
        className = "Players",
        name = "Players",
        isService = true,
        attributes = mapOf("CharacterAutoLoads" to "true", "MaxPlayers" to "50"),
      ),
      RobloxInstance(
        id = "SVC_Lighting",
        className = "Lighting",
        name = "Lighting",
        isService = true,
        attributes =
          if (type == PlaceTemplateType.ClassicBaseplate) {
            mapOf(
              "Ambient" to "128, 128, 128",
              "Brightness" to "1",
              "ClockTime" to "14",
              "GlobalShadows" to "true",
              "OutdoorAmbient" to "128, 128, 128",
              "Technology" to "Compatibility",
            )
          } else {
            mapOf(
              "Ambient" to "70, 70, 70",
              "Brightness" to "2",
              "ClockTime" to "14.5",
              "EnvironmentDiffuseScale" to "1",
              "EnvironmentSpecularScale" to "1",
              "GeographicLatitude" to "41.73",
              "GlobalShadows" to "true",
              "OutdoorAmbient" to "70, 70, 70",
              "ShadowSoftness" to "0.2",
              "Technology" to "ShadowMap",
            )
          },
        children =
          listOf(
            RobloxInstance(
              id = "OBJ_Sky",
              className = "Sky",
              name = "Sky",
              attributes = mapOf("SunAngularSize" to "11", "MoonAngularSize" to "11"),
            ),
            RobloxInstance(
              id = "OBJ_Atmosphere",
              className = "Atmosphere",
              name = "Atmosphere",
              attributes = mapOf("Density" to "0.3", "Offset" to "0.25"),
            ),
          ),
      ),
      RobloxInstance(
        id = "SVC_MaterialService",
        className = "MaterialService",
        name = "MaterialService",
        isService = true,
      ),
      RobloxInstance(
        id = "SVC_ReplicatedFirst",
        className = "ReplicatedFirst",
        name = "ReplicatedFirst",
        isService = true,
      ),
      RobloxInstance(
        id = "SVC_ReplicatedStorage",
        className = "ReplicatedStorage",
        name = "ReplicatedStorage",
        isService = true,
      ),
      RobloxInstance(
        id = "SVC_ServerScriptService",
        className = "ServerScriptService",
        name = "ServerScriptService",
        isService = true,
      ),
      RobloxInstance(
        id = "SVC_ServerStorage",
        className = "ServerStorage",
        name = "ServerStorage",
        isService = true,
      ),
      RobloxInstance(
        id = "SVC_StarterGui",
        className = "StarterGui",
        name = "StarterGui",
        isService = true,
      ),
      RobloxInstance(
        id = "SVC_StarterPack",
        className = "StarterPack",
        name = "StarterPack",
        isService = true,
      ),
      RobloxInstance(
        id = "SVC_StarterPlayer",
        className = "StarterPlayer",
        name = "StarterPlayer",
        isService = true,
        children =
          listOf(
            RobloxInstance(
              id = "SVC_StarterCharacterScripts",
              className = "StarterCharacterScripts",
              name = "StarterCharacterScripts",
              isService = true,
            ),
            RobloxInstance(
              id = "SVC_StarterPlayerScripts",
              className = "StarterPlayerScripts",
              name = "StarterPlayerScripts",
              isService = true,
            ),
          ),
      ),
      RobloxInstance(
        id = "SVC_Teams",
        className = "Teams",
        name = "Teams",
        isService = true,
      ),
      RobloxInstance(
        id = "SVC_SoundService",
        className = "SoundService",
        name = "SoundService",
        isService = true,
      ),
    )
  }

  fun createDefaultInstance(className: String): RobloxInstance =
    when (className) {
      "Part" ->
        RobloxInstance(
          className = "Part",
          name = "Part",
          position = Vector3(0f, 1.5f, 0f),
          size = Vector3(4f, 1f, 2f),
          anchored = true,
          shape = PartType.Block,
        )
      "WedgePart" ->
        RobloxInstance(
          className = "WedgePart",
          name = "Wedge",
          position = Vector3(0f, 1.5f, 0f),
          size = Vector3(4f, 2f, 4f),
          anchored = true,
          shape = PartType.Wedge,
        )
      "CornerWedgePart" ->
        RobloxInstance(
          className = "CornerWedgePart",
          name = "CornerWedge",
          position = Vector3(0f, 1.5f, 0f),
          size = Vector3(4f, 2f, 4f),
          anchored = true,
          shape = PartType.CornerWedge,
        )
      "TrussPart" ->
        RobloxInstance(
          className = "TrussPart",
          name = "Truss",
          position = Vector3(0f, 4f, 0f),
          size = Vector3(2f, 8f, 2f),
          anchored = true,
        )
      "SpawnLocation" ->
        RobloxInstance(
          className = "SpawnLocation",
          name = "SpawnLocation",
          position = Vector3(0f, 0.5f, 0f),
          size = Vector3(12f, 1f, 12f),
          anchored = true,
          attributes = mapOf("Neutral" to "true", "Duration" to "0"),
        )
      "Script" ->
        RobloxInstance(
          className = "Script",
          name = "Script",
          attributes = mapOf("Source" to "print(\"Hello world!\")\n"),
        )
      "LocalScript" ->
        RobloxInstance(
          className = "LocalScript",
          name = "LocalScript",
          attributes = mapOf("Source" to "print(\"Hello from client!\")\n"),
        )
      "ModuleScript" ->
        RobloxInstance(
          className = "ModuleScript",
          name = "ModuleScript",
          attributes = mapOf("Source" to "local module = {}\nreturn module\n"),
        )
      "Folder" -> RobloxInstance(className = "Folder", name = "Folder")
      "Model" -> RobloxInstance(className = "Model", name = "Model")
      "ScreenGui" -> RobloxInstance(className = "ScreenGui", name = "ScreenGui")
      "Frame" ->
        RobloxInstance(
          className = "Frame",
          name = "Frame",
          attributes = mapOf("Size" to "{0, 200}, {0, 120}", "Position" to "{0.5, -100}, {0.5, -60}"),
        )
      "TextLabel" ->
        RobloxInstance(
          className = "TextLabel",
          name = "TextLabel",
          attributes = mapOf("Text" to "Label", "Size" to "{0, 200}, {0, 50}"),
        )
      "TextButton" ->
        RobloxInstance(
          className = "TextButton",
          name = "TextButton",
          attributes = mapOf("Text" to "Button", "Size" to "{0, 180}, {0, 48}"),
        )
      "TextBox" ->
        RobloxInstance(
          className = "TextBox",
          name = "TextBox",
          attributes = mapOf("PlaceholderText" to "Enter text...", "Size" to "{0, 200}, {0, 44}"),
        )
      "ImageLabel" ->
        RobloxInstance(
          className = "ImageLabel",
          name = "ImageLabel",
          attributes = mapOf("Image" to "rbxasset://textures/ui/GuiImagePlaceholder.png"),
        )
      "ImageButton" ->
        RobloxInstance(
          className = "ImageButton",
          name = "ImageButton",
          attributes = mapOf("Image" to "rbxasset://textures/ui/GuiImagePlaceholder.png"),
        )
      "ScrollingFrame" -> RobloxInstance(className = "ScrollingFrame", name = "ScrollingFrame")
      "CanvasGroup" -> RobloxInstance(className = "CanvasGroup", name = "CanvasGroup")
      "UICorner" ->
        RobloxInstance(
          className = "UICorner",
          name = "UICorner",
          attributes = mapOf("CornerRadius" to "0, 8"),
        )
      "UIStroke" ->
        RobloxInstance(
          className = "UIStroke",
          name = "UIStroke",
          attributes = mapOf("Thickness" to "2"),
        )
      "UIGradient" -> RobloxInstance(className = "UIGradient", name = "UIGradient")
      "UIPadding" -> RobloxInstance(className = "UIPadding", name = "UIPadding")
      "Attachment" -> RobloxInstance(className = "Attachment", name = "Attachment")
      "ParticleEmitter" ->
        RobloxInstance(
          className = "ParticleEmitter",
          name = "ParticleEmitter",
          attributes = mapOf("Rate" to "20", "Lifetime" to "5, 10"),
        )
      "WeldConstraint" -> RobloxInstance(className = "WeldConstraint", name = "WeldConstraint")
      "NoCollisionConstraint" ->
        RobloxInstance(className = "NoCollisionConstraint", name = "NoCollisionConstraint")
      "Team" ->
        RobloxInstance(
          className = "Team",
          name = "Team",
          color = BrickColor.BrightBlue.color3,
          brickColorName = BrickColor.BrightBlue.name,
          attributes = mapOf("AutoAssignable" to "true"),
        )
      "Texture" ->
        RobloxInstance(
          className = "Texture",
          name = "Texture",
          attributes = mapOf("Face" to "Top", "StudsPerTileU" to "2", "StudsPerTileV" to "2"),
        )
      "Decal" ->
        RobloxInstance(
          className = "Decal",
          name = "Decal",
          attributes = mapOf("Face" to "Top"),
        )
      else -> RobloxInstance(className = className, name = className)
    }
}
