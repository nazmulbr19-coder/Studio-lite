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
          attributes = mapOf(
            "Neutral" to "true",
            "Duration" to "0",
            "AllowTeamChangeOnTouch" to "false",
            "TeamColor" to "Medium stone grey",
            "Enabled" to "true",
          ),
        )
      "MeshPart" ->
        RobloxInstance(
          className = "MeshPart",
          name = "MeshPart",
          position = Vector3(0f, 2f, 0f),
          size = Vector3(4f, 4f, 4f),
          anchored = true,
          attributes = mapOf("MeshId" to "", "TextureID" to ""),
        )
      "Seat" ->
        RobloxInstance(
          className = "Seat",
          name = "Seat",
          position = Vector3(0f, 1f, 0f),
          size = Vector3(2f, 1f, 2f),
          anchored = true,
          attributes = mapOf("Disabled" to "false"),
        )
      "VehicleSeat" ->
        RobloxInstance(
          className = "VehicleSeat",
          name = "VehicleSeat",
          position = Vector3(0f, 1f, 0f),
          size = Vector3(2f, 1f, 2f),
          anchored = false,
          attributes = mapOf("MaxSpeed" to "25", "Torque" to "10", "TurnSpeed" to "1"),
        )
      "Script" ->
        RobloxInstance(
          className = "Script",
          name = "Script",
          attributes = mapOf("Source" to "print(\"Hello world!\")\n", "Disabled" to "false", "RunContext" to "Legacy"),
        )
      "LocalScript" ->
        RobloxInstance(
          className = "LocalScript",
          name = "LocalScript",
          attributes = mapOf("Source" to "print(\"Hello from client!\")\n", "Disabled" to "false"),
        )
      "ModuleScript" ->
        RobloxInstance(
          className = "ModuleScript",
          name = "ModuleScript",
          attributes = mapOf("Source" to "local module = {}\nreturn module\n"),
        )
      "Folder" -> RobloxInstance(className = "Folder", name = "Folder")
      "Model" -> RobloxInstance(className = "Model", name = "Model", attributes = mapOf("WorldPivot" to "0, 0, 0"))
      "ScreenGui" ->
        RobloxInstance(
          className = "ScreenGui",
          name = "ScreenGui",
          attributes = mapOf("Enabled" to "true", "ResetOnSpawn" to "true", "IgnoreGuiInset" to "false", "DisplayOrder" to "0"),
        )
      "BillboardGui" ->
        RobloxInstance(
          className = "BillboardGui",
          name = "BillboardGui",
          attributes = mapOf("Enabled" to "true", "Size" to "{0, 200}, {0, 50}", "MaxDistance" to "100"),
        )
      "SurfaceGui" ->
        RobloxInstance(
          className = "SurfaceGui",
          name = "SurfaceGui",
          attributes = mapOf("Enabled" to "true", "Face" to "Front"),
        )
      "Frame" ->
        RobloxInstance(
          className = "Frame",
          name = "Frame",
          attributes = mapOf(
            "Visible" to "true",
            "Size" to "{0, 200}, {0, 120}",
            "Position" to "{0.5, 0}, {0.5, 0}",
            "AnchorPoint" to "0.5, 0.5",
            "ZIndex" to "1",
            "ClipsDescendants" to "false",
            "BackgroundColor3" to "255, 255, 255",
            "BackgroundTransparency" to "0",
            "BorderSizePixel" to "0",
          ),
        )
      "TextLabel" ->
        RobloxInstance(
          className = "TextLabel",
          name = "TextLabel",
          attributes = mapOf(
            "Visible" to "true",
            "Text" to "Label",
            "TextSize" to "16",
            "Font" to "SourceSans",
            "TextColor3" to "0, 0, 0",
            "TextXAlignment" to "Center",
            "TextYAlignment" to "Center",
            "Size" to "{0, 200}, {0, 50}",
            "Position" to "{0.5, 0}, {0.35, 0}",
            "AnchorPoint" to "0.5, 0.5",
            "ZIndex" to "1",
            "ClipsDescendants" to "false",
            "BackgroundColor3" to "255, 255, 255",
            "BackgroundTransparency" to "0",
          ),
        )
      "TextButton" ->
        RobloxInstance(
          className = "TextButton",
          name = "TextButton",
          attributes = mapOf(
            "Visible" to "true",
            "Text" to "Button",
            "TextSize" to "16",
            "Font" to "SourceSansBold",
            "TextColor3" to "255, 255, 255",
            "TextXAlignment" to "Center",
            "TextYAlignment" to "Center",
            "Size" to "{0, 180}, {0, 48}",
            "Position" to "{0.5, 0}, {0.5, 0}",
            "AnchorPoint" to "0.5, 0.5",
            "ZIndex" to "1",
            "ClipsDescendants" to "false",
            "BackgroundColor3" to "59, 130, 246",
            "BackgroundTransparency" to "0",
          ),
        )
      "TextBox" ->
        RobloxInstance(
          className = "TextBox",
          name = "TextBox",
          attributes = mapOf(
            "Visible" to "true",
            "Text" to "",
            "PlaceholderText" to "Enter text...",
            "TextSize" to "14",
            "Font" to "SourceSans",
            "TextColor3" to "17, 24, 39",
            "TextXAlignment" to "Left",
            "TextYAlignment" to "Center",
            "Size" to "{0, 200}, {0, 44}",
            "Position" to "{0.5, 0}, {0.65, 0}",
            "AnchorPoint" to "0.5, 0.5",
            "ZIndex" to "1",
            "ClipsDescendants" to "false",
            "BackgroundColor3" to "243, 244, 246",
            "BackgroundTransparency" to "0",
          ),
        )
      "ImageLabel" ->
        RobloxInstance(
          className = "ImageLabel",
          name = "ImageLabel",
          attributes = mapOf(
            "Visible" to "true",
            "Image" to "rbxasset://textures/ui/GuiImagePlaceholder.png",
            "ImageColor3" to "255, 255, 255",
            "ImageTransparency" to "0",
            "Size" to "{0, 100}, {0, 100}",
            "Position" to "{0.5, 0}, {0.5, 0}",
            "AnchorPoint" to "0.5, 0.5",
            "ZIndex" to "1",
            "ClipsDescendants" to "false",
            "BackgroundColor3" to "255, 255, 255",
            "BackgroundTransparency" to "0",
          ),
        )
      "ImageButton" ->
        RobloxInstance(
          className = "ImageButton",
          name = "ImageButton",
          attributes = mapOf(
            "Visible" to "true",
            "Image" to "rbxasset://textures/ui/GuiImagePlaceholder.png",
            "ImageColor3" to "255, 255, 255",
            "ImageTransparency" to "0",
            "Size" to "{0, 100}, {0, 100}",
            "Position" to "{0.5, 0}, {0.5, 0}",
            "AnchorPoint" to "0.5, 0.5",
            "ZIndex" to "1",
            "ClipsDescendants" to "false",
            "BackgroundColor3" to "255, 255, 255",
            "BackgroundTransparency" to "0",
          ),
        )
      "ScrollingFrame" ->
        RobloxInstance(
          className = "ScrollingFrame",
          name = "ScrollingFrame",
          attributes = mapOf(
            "Visible" to "true",
            "Size" to "{0, 220}, {0, 180}",
            "Position" to "{0.5, 0}, {0.5, 0}",
            "AnchorPoint" to "0.5, 0.5",
            "ZIndex" to "1",
            "ClipsDescendants" to "true",
            "CanvasSize" to "{0, 0}, {2, 0}",
            "ScrollingDirection" to "Y",
            "ScrollBarThickness" to "8",
            "BackgroundColor3" to "245, 245, 245",
            "BackgroundTransparency" to "0",
          ),
        )
      "CanvasGroup" ->
        RobloxInstance(
          className = "CanvasGroup",
          name = "CanvasGroup",
          attributes = mapOf(
            "Visible" to "true",
            "GroupTransparency" to "0",
            "GroupColor3" to "255, 255, 255",
            "Size" to "{0, 200}, {0, 120}",
            "Position" to "{0.5, 0}, {0.5, 0}",
            "AnchorPoint" to "0.5, 0.5",
            "ZIndex" to "1",
            "ClipsDescendants" to "true",
            "BackgroundColor3" to "255, 255, 255",
            "BackgroundTransparency" to "0",
          ),
        )
      "UICorner" ->
        RobloxInstance(
          className = "UICorner",
          name = "UICorner",
          attributes = mapOf("CornerRadius" to "0, 10"),
        )
      "UIStroke" ->
        RobloxInstance(
          className = "UIStroke",
          name = "UIStroke",
          attributes = mapOf("Thickness" to "2", "Color" to "0, 0, 0", "Enabled" to "true", "Transparency" to "0", "ApplyStrokeMode" to "Contextual"),
        )
      "UIGradient" ->
        RobloxInstance(
          className = "UIGradient",
          name = "UIGradient",
          attributes = mapOf("Color" to "59, 130, 246 -> 139, 92, 246", "Enabled" to "true", "Rotation" to "0"),
        )
      "UIPadding" ->
        RobloxInstance(
          className = "UIPadding",
          name = "UIPadding",
          attributes = mapOf("PaddingTop" to "0, 8", "PaddingBottom" to "0, 8", "PaddingLeft" to "0, 8", "PaddingRight" to "0, 8"),
        )
      "UIListLayout" ->
        RobloxInstance(
          className = "UIListLayout",
          name = "UIListLayout",
          attributes = mapOf("Padding" to "0, 6", "FillDirection" to "Vertical"),
        )
      "UIGridLayout" ->
        RobloxInstance(
          className = "UIGridLayout",
          name = "UIGridLayout",
          attributes = mapOf("CellSize" to "{0, 100}, {0, 100}", "CellPadding" to "{0, 5}, {0, 5}"),
        )
      "Attachment" ->
        RobloxInstance(
          className = "Attachment",
          name = "Attachment",
          position = Vector3.Zero,
          attributes = mapOf("Visible" to "true", "Position" to "0, 0, 0"),
        )
      "ParticleEmitter" ->
        RobloxInstance(
          className = "ParticleEmitter",
          name = "ParticleEmitter",
          color = Color3.fromRgb(255, 224, 130),
          attributes = mapOf(
            "Enabled" to "true",
            "Rate" to "20",
            "Lifetime" to "2, 4",
            "Speed" to "5, 8",
            "Size" to "0.7",
            "Transparency" to "0",
            "EmissionDirection" to "Top",
            "Shape" to "Box",
            "Acceleration" to "0, 0, 0",
            "Drag" to "0",
          ),
        )
      "PointLight" ->
        RobloxInstance(
          className = "PointLight",
          name = "PointLight",
          attributes = mapOf("Enabled" to "true", "Brightness" to "1", "Range" to "8", "Shadows" to "false"),
        )
      "SpotLight" ->
        RobloxInstance(
          className = "SpotLight",
          name = "SpotLight",
          attributes = mapOf("Enabled" to "true", "Brightness" to "1", "Range" to "16", "Angle" to "90"),
        )
      "SurfaceLight" ->
        RobloxInstance(
          className = "SurfaceLight",
          name = "SurfaceLight",
          attributes = mapOf("Enabled" to "true", "Brightness" to "1", "Range" to "16", "Face" to "Front"),
        )
      "Highlight" ->
        RobloxInstance(
          className = "Highlight",
          name = "Highlight",
          attributes = mapOf("Enabled" to "true", "FillTransparency" to "0.5", "OutlineTransparency" to "0"),
        )
      "WeldConstraint" ->
        RobloxInstance(className = "WeldConstraint", name = "WeldConstraint", attributes = mapOf("Enabled" to "true", "Part0" to "", "Part1" to ""))
      "NoCollisionConstraint" ->
        RobloxInstance(className = "NoCollisionConstraint", name = "NoCollisionConstraint", attributes = mapOf("Enabled" to "true", "Part0" to "", "Part1" to ""))
      "HingeConstraint" ->
        RobloxInstance(className = "HingeConstraint", name = "HingeConstraint", attributes = mapOf("Enabled" to "true"))
      "RopeConstraint" ->
        RobloxInstance(className = "RopeConstraint", name = "RopeConstraint", attributes = mapOf("Enabled" to "true", "Length" to "5"))
      "ClickDetector" ->
        RobloxInstance(className = "ClickDetector", name = "ClickDetector", attributes = mapOf("MaxActivationDistance" to "32"))
      "ProximityPrompt" ->
        RobloxInstance(
          className = "ProximityPrompt",
          name = "ProximityPrompt",
          attributes = mapOf("Enabled" to "true", "ActionText" to "Interact", "ObjectText" to "", "MaxActivationDistance" to "10"),
        )
      "Sound" ->
        RobloxInstance(
          className = "Sound",
          name = "Sound",
          attributes = mapOf("SoundId" to "", "Volume" to "0.5", "Playing" to "false", "Looped" to "false"),
        )
      "RemoteEvent" -> RobloxInstance(className = "RemoteEvent", name = "RemoteEvent")
      "RemoteFunction" -> RobloxInstance(className = "RemoteFunction", name = "RemoteFunction")
      "BindableEvent" -> RobloxInstance(className = "BindableEvent", name = "BindableEvent")
      "StringValue" -> RobloxInstance(className = "StringValue", name = "Value", attributes = mapOf("Value" to ""))
      "IntValue" -> RobloxInstance(className = "IntValue", name = "Value", attributes = mapOf("Value" to "0"))
      "NumberValue" -> RobloxInstance(className = "NumberValue", name = "Value", attributes = mapOf("Value" to "0"))
      "BoolValue" -> RobloxInstance(className = "BoolValue", name = "Value", attributes = mapOf("Value" to "false"))
      "ObjectValue" -> RobloxInstance(className = "ObjectValue", name = "Value")
      "Team" ->
        RobloxInstance(
          className = "Team",
          name = "Team",
          color = BrickColor.BrightBlue.color3,
          brickColorName = BrickColor.BrightBlue.name,
          attributes = mapOf("AutoAssignable" to "true", "TeamColor" to "Bright blue"),
        )
      "Texture" ->
        RobloxInstance(
          className = "Texture",
          name = "Texture",
          transparency = 0f,
          attributes = mapOf("Face" to "Top", "StudsPerTileU" to "2", "StudsPerTileV" to "2", "Texture" to ""),
        )
      "Decal" ->
        RobloxInstance(
          className = "Decal",
          name = "Decal",
          transparency = 0f,
          attributes = mapOf("Face" to "Top", "Texture" to ""),
        )
      "Sky" ->
        RobloxInstance(
          className = "Sky",
          name = "Sky",
          attributes = mapOf("SunAngularSize" to "11", "MoonAngularSize" to "11", "StarCount" to "3000"),
        )
      "Atmosphere" ->
        RobloxInstance(
          className = "Atmosphere",
          name = "Atmosphere",
          attributes = mapOf("Density" to "0.3", "Offset" to "0.25", "Glare" to "0", "Haze" to "0"),
        )
      "KeyframeSequence" ->
        RobloxInstance(
          className = "KeyframeSequence",
          name = "KeyframeSequence",
          attributes = mapOf("Loop" to "true", "Priority" to "Action"),
        )
      "Animation" ->
        RobloxInstance(
          className = "Animation",
          name = "Animation",
          attributes = mapOf("AnimationId" to "rbxassetid://0"),
        )
      "Accessory" ->
        RobloxInstance(
          className = "Accessory",
          name = "Accessory",
          children =
            listOf(
              RobloxInstance(
                className = "Part",
                name = "Handle",
                size = Vector3(1f, 1f, 1f),
                anchored = false,
                canCollide = false,
              )
            ),
        )
      else -> RobloxInstance(className = className, name = className)
    }

  data class InsertableClassMeta(
    val className: String,
    val category: String,
    val summary: String,
  )

  val insertableClassCatalog: List<InsertableClassMeta> =
    listOf(
      InsertableClassMeta("Part", "3D Objects", "Standard BasePart block primitive"),
      InsertableClassMeta("MeshPart", "3D Objects", "Custom 3D mesh BasePart"),
      InsertableClassMeta("WedgePart", "3D Objects", "Sloped wedge BasePart"),
      InsertableClassMeta("CornerWedgePart", "3D Objects", "Corner sloped wedge BasePart"),
      InsertableClassMeta("TrussPart", "3D Objects", "Climbable truss lattice part"),
      InsertableClassMeta("SpawnLocation", "Gameplay", "Player spawn pad with TeamColor"),
      InsertableClassMeta("Seat", "Gameplay", "Interactive sitting part"),
      InsertableClassMeta("VehicleSeat", "Gameplay", "Driver seat with throttle & steer"),
      InsertableClassMeta("Model", "Containers", "Physical grouping container with PrimaryPart"),
      InsertableClassMeta("Folder", "Containers", "Organizational hierarchy container"),
      InsertableClassMeta("Script", "Scripting", "Server-side Luau script"),
      InsertableClassMeta("LocalScript", "Scripting", "Client-side Luau script"),
      InsertableClassMeta("ModuleScript", "Scripting", "Reusable Luau module"),
      InsertableClassMeta("RemoteEvent", "Networking", "Client-server asynchronous event"),
      InsertableClassMeta("RemoteFunction", "Networking", "Client-server synchronous callback"),
      InsertableClassMeta("BindableEvent", "Networking", "Same-context custom event"),
      InsertableClassMeta("ScreenGui", "UI", "Root 2D screen container (StarterGui)"),
      InsertableClassMeta("BillboardGui", "UI", "3D world-space floating UI container"),
      InsertableClassMeta("SurfaceGui", "UI", "UI rendered onto a BasePart face"),
      InsertableClassMeta("Frame", "UI", "Rectangular GuiObject container"),
      InsertableClassMeta("ScrollingFrame", "UI", "Scrollable UI canvas container"),
      InsertableClassMeta("CanvasGroup", "UI", "Grouped UI transparency compositor"),
      InsertableClassMeta("TextLabel", "UI", "Non-editable text display"),
      InsertableClassMeta("TextButton", "UI", "Interactive clickable text button"),
      InsertableClassMeta("TextBox", "UI", "Editable player text field"),
      InsertableClassMeta("ImageLabel", "UI", "2D image display element"),
      InsertableClassMeta("ImageButton", "UI", "Interactive clickable image button"),
      InsertableClassMeta("UICorner", "UI Modifiers", "Rounded corner modifier"),
      InsertableClassMeta("UIStroke", "UI Modifiers", "Border or text outline stroke"),
      InsertableClassMeta("UIGradient", "UI Modifiers", "ColorSequence gradient overlay"),
      InsertableClassMeta("UIPadding", "UI Modifiers", "Inner padding offsets"),
      InsertableClassMeta("UIListLayout", "UI Modifiers", "Automatic vertical/horizontal list"),
      InsertableClassMeta("UIGridLayout", "UI Modifiers", "Automatic grid cell layout"),
      InsertableClassMeta("Texture", "Textures", "Tiled surface image on a Part face"),
      InsertableClassMeta("Decal", "Textures", "Stretched surface image on a Part face"),
      InsertableClassMeta("PointLight", "Lighting", "Omnidirectional point light"),
      InsertableClassMeta("SpotLight", "Lighting", "Directional cone spotlight"),
      InsertableClassMeta("SurfaceLight", "Lighting", "Area light emitted from a Part face"),
      InsertableClassMeta("Highlight", "Effects", "Outline & fill highlight effect"),
      InsertableClassMeta("ParticleEmitter", "Effects", "2D billboard particle system"),
      InsertableClassMeta("Sky", "Lighting", "Skybox & celestial bodies"),
      InsertableClassMeta("Atmosphere", "Lighting", "Volumetric sky & haze scattering"),
      InsertableClassMeta("Attachment", "Constraints", "3D offset anchor point on a Part"),
      InsertableClassMeta("WeldConstraint", "Constraints", "Rigid weld joining two BaseParts"),
      InsertableClassMeta("NoCollisionConstraint", "Constraints", "Disables collision between two parts"),
      InsertableClassMeta("HingeConstraint", "Constraints", "Rotational mechanical hinge"),
      InsertableClassMeta("RopeConstraint", "Constraints", "Flexible rope tether constraint"),
      InsertableClassMeta("ClickDetector", "Interaction", "Detects mouse/tap clicks on a Part"),
      InsertableClassMeta("ProximityPrompt", "Interaction", "Context prompt when player is nearby"),
      InsertableClassMeta("Sound", "Audio", "Spatial or global audio playback"),
      InsertableClassMeta("Team", "Teams", "Player team definition (Teams service)"),
      InsertableClassMeta("StringValue", "Values", "Stores a string value"),
      InsertableClassMeta("IntValue", "Values", "Stores a 64-bit integer value"),
      InsertableClassMeta("NumberValue", "Values", "Stores a double-precision number"),
      InsertableClassMeta("BoolValue", "Values", "Stores a boolean value"),
      InsertableClassMeta("ObjectValue", "Values", "Stores an Instance reference"),
      InsertableClassMeta("Accessory", "Avatar", "Wearable avatar accessory with Handle"),
      InsertableClassMeta("Animation", "Avatar", "Animation asset reference"),
      InsertableClassMeta("KeyframeSequence", "Avatar", "Editable animation keyframes"),
    )

  fun createCharacterRig(
    rigType: GameAvatarType,
    origin: Vector3 = Vector3(0f, 3f, 0f),
    rigName: String = "Dummy",
    appearance: com.example.data.RobloxAvatarAppearance? = null,
    walkSpeed: Float = 16f,
    jumpPower: Float = 50f,
  ): RobloxInstance {
    val headColor = appearance?.headColor ?: BrickColor.BrightYellow.color3
    val torsoColor = appearance?.torsoColor ?: BrickColor.BrightBlue.color3
    val leftArmColor = appearance?.leftArmColor ?: BrickColor.BrightYellow.color3
    val rightArmColor = appearance?.rightArmColor ?: BrickColor.BrightYellow.color3
    val leftLegColor = appearance?.leftLegColor ?: BrickColor.BrightGreen.color3
    val rightLegColor = appearance?.rightLegColor ?: BrickColor.BrightGreen.color3
    val baseY = origin.y
    val cx = origin.x
    val cz = origin.z

    val accessoryParts =
      if (appearance != null && appearance.accessoryNames.isNotEmpty()) {
        listOf(
          RobloxInstance(
            className = "Part",
            name = "Hat",
            position = Vector3(cx, baseY + if (rigType == GameAvatarType.R6) 5.15f else 5.3f, cz),
            size = Vector3(1.5f, 0.45f, 1.5f),
            color = BrickColor.DarkStoneGrey.color3,
            brickColorName = BrickColor.DarkStoneGrey.name,
            material = RobloxMaterial.SmoothPlastic,
            anchored = true,
            canCollide = false,
            attributes = mapOf("AccessoryName" to appearance.accessoryNames.first()),
          )
        )
      } else {
        emptyList()
      }

    val humanoidAttrs =
      mapOf(
        "RigType" to rigType.displayName,
        "WalkSpeed" to walkSpeed.toString(),
        "JumpPower" to jumpPower.toString(),
        "Health" to "100",
        "MaxHealth" to "100",
      )

    val parts =
      if (rigType == GameAvatarType.R6) {
        listOf(
          RobloxInstance(
            className = "Humanoid",
            name = "Humanoid",
            attributes = humanoidAttrs,
          ),
          RobloxInstance(
            className = "Part",
            name = "HumanoidRootPart",
            position = Vector3(cx, baseY + 3f, cz),
            size = Vector3(2f, 2f, 1f),
            transparency = 1f,
            anchored = true,
            canCollide = false,
          ),
          RobloxInstance(
            className = "Part",
            name = "Torso",
            position = Vector3(cx, baseY + 3f, cz),
            size = Vector3(2f, 2f, 1f),
            color = torsoColor,
            brickColorName = BrickColor.nearest(torsoColor).name,
            anchored = true,
          ),
          RobloxInstance(
            className = "Part",
            name = "Head",
            position = Vector3(cx, baseY + 4.5f, cz),
            size = Vector3(2f, 1f, 1f),
            color = headColor,
            brickColorName = BrickColor.nearest(headColor).name,
            anchored = true,
          ),
          RobloxInstance(
            className = "Part",
            name = "Left Arm",
            position = Vector3(cx - 1.5f, baseY + 3f, cz),
            size = Vector3(1f, 2f, 1f),
            color = leftArmColor,
            brickColorName = BrickColor.nearest(leftArmColor).name,
            anchored = true,
          ),
          RobloxInstance(
            className = "Part",
            name = "Right Arm",
            position = Vector3(cx + 1.5f, baseY + 3f, cz),
            size = Vector3(1f, 2f, 1f),
            color = rightArmColor,
            brickColorName = BrickColor.nearest(rightArmColor).name,
            anchored = true,
          ),
          RobloxInstance(
            className = "Part",
            name = "Left Leg",
            position = Vector3(cx - 0.5f, baseY + 1f, cz),
            size = Vector3(1f, 2f, 1f),
            color = leftLegColor,
            brickColorName = BrickColor.nearest(leftLegColor).name,
            anchored = true,
          ),
          RobloxInstance(
            className = "Part",
            name = "Right Leg",
            position = Vector3(cx + 0.5f, baseY + 1f, cz),
            size = Vector3(1f, 2f, 1f),
            color = rightLegColor,
            brickColorName = BrickColor.nearest(rightLegColor).name,
            anchored = true,
          ),
        ) + accessoryParts
      } else {
        listOf(
          RobloxInstance(
            className = "Humanoid",
            name = "Humanoid",
            attributes = humanoidAttrs,
          ),
          RobloxInstance(
            className = "Part",
            name = "HumanoidRootPart",
            position = Vector3(cx, baseY + 3f, cz),
            size = Vector3(2f, 2f, 1f),
            transparency = 1f,
            anchored = true,
            canCollide = false,
          ),
          RobloxInstance(
            className = "Part",
            name = "LowerTorso",
            position = Vector3(cx, baseY + 2.2f, cz),
            size = Vector3(2f, 0.4f, 1f),
            color = torsoColor,
            brickColorName = BrickColor.nearest(torsoColor).name,
            anchored = true,
          ),
          RobloxInstance(
            className = "Part",
            name = "UpperTorso",
            position = Vector3(cx, baseY + 3.2f, cz),
            size = Vector3(2f, 1.6f, 1f),
            color = torsoColor,
            brickColorName = BrickColor.nearest(torsoColor).name,
            anchored = true,
          ),
          RobloxInstance(
            className = "Part",
            name = "Head",
            position = Vector3(cx, baseY + 4.6f, cz),
            size = Vector3(1.2f, 1.2f, 1.2f),
            color = headColor,
            brickColorName = BrickColor.nearest(headColor).name,
            anchored = true,
          ),
          RobloxInstance(
            className = "Part",
            name = "LeftUpperArm",
            position = Vector3(cx - 1.5f, baseY + 3.5f, cz),
            size = Vector3(1f, 0.8f, 1f),
            color = leftArmColor,
            brickColorName = BrickColor.nearest(leftArmColor).name,
            anchored = true,
          ),
          RobloxInstance(
            className = "Part",
            name = "LeftLowerArm",
            position = Vector3(cx - 1.5f, baseY + 2.7f, cz),
            size = Vector3(1f, 0.7f, 1f),
            color = leftArmColor,
            brickColorName = BrickColor.nearest(leftArmColor).name,
            anchored = true,
          ),
          RobloxInstance(
            className = "Part",
            name = "LeftHand",
            position = Vector3(cx - 1.5f, baseY + 2.15f, cz),
            size = Vector3(1f, 0.3f, 1f),
            color = leftArmColor,
            brickColorName = BrickColor.nearest(leftArmColor).name,
            anchored = true,
          ),
          RobloxInstance(
            className = "Part",
            name = "RightUpperArm",
            position = Vector3(cx + 1.5f, baseY + 3.5f, cz),
            size = Vector3(1f, 0.8f, 1f),
            color = rightArmColor,
            brickColorName = BrickColor.nearest(rightArmColor).name,
            anchored = true,
          ),
          RobloxInstance(
            className = "Part",
            name = "RightLowerArm",
            position = Vector3(cx + 1.5f, baseY + 2.7f, cz),
            size = Vector3(1f, 0.7f, 1f),
            color = rightArmColor,
            brickColorName = BrickColor.nearest(rightArmColor).name,
            anchored = true,
          ),
          RobloxInstance(
            className = "Part",
            name = "RightHand",
            position = Vector3(cx + 1.5f, baseY + 2.15f, cz),
            size = Vector3(1f, 0.3f, 1f),
            color = rightArmColor,
            brickColorName = BrickColor.nearest(rightArmColor).name,
            anchored = true,
          ),
          RobloxInstance(
            className = "Part",
            name = "LeftUpperLeg",
            position = Vector3(cx - 0.5f, baseY + 1.6f, cz),
            size = Vector3(1f, 0.8f, 1f),
            color = leftLegColor,
            brickColorName = BrickColor.nearest(leftLegColor).name,
            anchored = true,
          ),
          RobloxInstance(
            className = "Part",
            name = "LeftLowerLeg",
            position = Vector3(cx - 0.5f, baseY + 0.8f, cz),
            size = Vector3(1f, 0.7f, 1f),
            color = leftLegColor,
            brickColorName = BrickColor.nearest(leftLegColor).name,
            anchored = true,
          ),
          RobloxInstance(
            className = "Part",
            name = "LeftFoot",
            position = Vector3(cx - 0.5f, baseY + 0.2f, cz),
            size = Vector3(1f, 0.3f, 1f),
            color = leftLegColor,
            brickColorName = BrickColor.nearest(leftLegColor).name,
            anchored = true,
          ),
          RobloxInstance(
            className = "Part",
            name = "RightUpperLeg",
            position = Vector3(cx + 0.5f, baseY + 1.6f, cz),
            size = Vector3(1f, 0.8f, 1f),
            color = rightLegColor,
            brickColorName = BrickColor.nearest(rightLegColor).name,
            anchored = true,
          ),
          RobloxInstance(
            className = "Part",
            name = "RightLowerLeg",
            position = Vector3(cx + 0.5f, baseY + 0.8f, cz),
            size = Vector3(1f, 0.7f, 1f),
            color = rightLegColor,
            brickColorName = BrickColor.nearest(rightLegColor).name,
            anchored = true,
          ),
          RobloxInstance(
            className = "Part",
            name = "RightFoot",
            position = Vector3(cx + 0.5f, baseY + 0.2f, cz),
            size = Vector3(1f, 0.3f, 1f),
            color = rightLegColor,
            brickColorName = BrickColor.nearest(rightLegColor).name,
            anchored = true,
          ),
        ) + accessoryParts
      }

    return RobloxInstance(
      className = "Model",
      name = rigName,
      children = parts,
      attributes = mapOf("RigType" to rigType.displayName),
    )
  }
}
