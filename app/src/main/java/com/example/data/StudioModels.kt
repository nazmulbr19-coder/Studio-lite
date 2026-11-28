package com.example.data

import com.example.engine.GameAvatarType
import com.example.engine.OutputLogLevel
import com.example.engine.PlaceTemplateType

enum class StartPageTab(val label: String) {
  Home("Home"),
  Recent("Recent"),
  MyGames("My Games"),
  SharedWithMe("Shared With Me"),
  GroupGames("Group Games"),
  OpenFile("Open File..."),
}

data class RobloxAccountProfile(
  val userId: Long,
  val username: String,
  val displayName: String,
  val avatarUrl: String? = null,
  val isVerifiedOnline: Boolean = false,
  val accessToken: String? = null,
  val isOAuthAuthenticated: Boolean = false,
)

data class RecentPlaceEntry(
  val id: String,
  val title: String,
  val subtitle: String,
  val templateType: PlaceTemplateType = PlaceTemplateType.Baseplate,
  val filePath: String? = null,
  val updatedEpochMs: Long = System.currentTimeMillis(),
)

data class CloudPlaceItem(
  val id: String,
  val name: String,
  val ownerLabel: String,
  val updatedLabel: String,
  val avatarType: GameAvatarType = GameAvatarType.R15,
  val templateType: PlaceTemplateType = PlaceTemplateType.Baseplate,
  val thumbnailUrl: String? = null,
  val rootPlaceId: Long? = null,
  val localFilePath: String? = null,
  val isShared: Boolean = false,
  val isGroupGame: Boolean = false,
)

data class StudioSettingsState(
  val showShadows: Boolean = true,
  val gridSnapMoveEnabled: Boolean = true,
  val gridSnapMoveStuds: Float = 1.0f,
  val gridSnapRotateEnabled: Boolean = true,
  val gridSnapRotateDegrees: Float = 15.0f,
  val collisionsEnabled: Boolean = true,
  val selectModelsWhole: Boolean = true,
  val flySpeedMultiplier: Float = 1.0f,
  val autoSaveEnabled: Boolean = true,
  val playtestAvatarMode: String = "My avatar",
  val playtestAvatarRig: GameAvatarType = GameAvatarType.R15,
  val oauthClientId: String = "",
)

data class OutputLogEntry(
  val id: Long,
  val timestamp: String,
  val message: String,
  val level: OutputLogLevel = OutputLogLevel.Info,
)

enum class StudioPanelId(val title: String) {
  Explorer("Explorer"),
  Properties("Properties"),
  Toolbox("Toolbox"),
  Output("Output"),
}

enum class DockZone {
  Left,
  Right,
  Top,
  Bottom,
  Floating,
  Hidden,
}

data class PanelDockState(
  val panelId: StudioPanelId,
  val zone: DockZone,
  val floatX: Float = 40f,
  val floatY: Float = 120f,
  val floatWidthDp: Float = 260f,
  val floatHeightDp: Float = 300f,
)
