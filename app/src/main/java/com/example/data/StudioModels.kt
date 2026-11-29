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
  val universeId: Long? = null,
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
  val openCloudApiKey: String = "",
  // In-game Playtest Escape Menu Settings
  val shiftLockEnabled: Boolean = true,
  val playtestCameraMode: String = "Classic",
  val playtestMovementMode: String = "DynamicThumbstick",
  val cameraSensitivity: Float = 1.0f,
  val playtestVolume: Float = 0.7f,
  val graphicsQuality: Int = 6,
  val showPerformanceStats: Boolean = false,
)

data class OutputLogEntry(
  val id: Long,
  val timestamp: String,
  val message: String,
  val level: OutputLogLevel = OutputLogLevel.Info,
)

enum class OutputLogFilter(val label: String) {
  All("All"),
  Messages("Messages"),
  Warnings("Warnings"),
  Errors("Errors"),
}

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
  val lastDockedZone: DockZone = if (zone == DockZone.Floating || zone == DockZone.Hidden) DockZone.Right else zone,
  val floatX: Float = 40f,
  val floatY: Float = 120f,
  val floatWidthDp: Float = 260f,
  val floatHeightDp: Float = 300f,
)

data class DockLayoutMetrics(
  val leftWidthDp: Float = 200f,
  val rightWidthDp: Float = 220f,
  val topHeightDp: Float = 160f,
  val bottomHeightDp: Float = 175f,
  val leftStackRatio: Float = 0.5f,
  val rightStackRatio: Float = 0.5f,
  val topStackRatio: Float = 0.5f,
  val bottomStackRatio: Float = 0.5f,
)

data class InstalledPlugin(
  val id: String,
  val name: String,
  val sourceLabel: String,
  val enabled: Boolean = true,
  val ribbonLabel: String = name.take(14),
  val actionCount: Int = 0,
  val assetId: Long? = null,
  val sourceCode: String = "",
  val rootInstances: List<com.example.engine.RobloxInstance> = emptyList(),
)

data class PluginDockWidgetUiState(
  val widgetId: String,
  val pluginId: String,
  val pluginName: String,
  val title: String,
  val enabled: Boolean,
  val rootInstance: com.example.engine.RobloxInstance,
  val floatX: Float = 64f,
  val floatY: Float = 96f,
  val floatWidthDp: Float = 250f,
  val floatHeightDp: Float = 240f,
)

data class PlaceVersionEntry(
  val versionNumber: Int,
  val timestampLabel: String,
  val note: String,
  val snapshot: List<com.example.engine.RobloxInstance>,
)

enum class PlaytestMenuTab(val label: String) {
  People("People"),
  Settings("Settings"),
  Help("Help"),
}

data class InGameChatMessage(
  val id: Long,
  val senderDisplayName: String,
  val senderUsername: String,
  val text: String,
  val isSystem: Boolean = false,
  val timestampMs: Long = System.currentTimeMillis(),
)

data class BubbleChatEntry(
  val id: Long,
  val text: String,
  val createdAtMs: Long = System.currentTimeMillis(),
  val durationMs: Long = 8000L,
)

data class PlaytestRuntimeStats(
  val fps: Int = 60,
  val frameTimeMs: Float = 16.6f,
  val partCount: Int = 0,
  val playerPosition: com.example.engine.Vector3 = com.example.engine.Vector3.Zero,
  val speed: Float = 0f,
  val health: Float = 100f,
  val maxHealth: Float = 100f,
  val rigType: GameAvatarType = GameAvatarType.R15,
  val isGrounded: Boolean = true,
)
