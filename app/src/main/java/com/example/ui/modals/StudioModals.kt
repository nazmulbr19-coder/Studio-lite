package com.example.ui.modals

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.RobloxAccountProfile
import com.example.data.StudioSettingsState
import com.example.engine.GameAvatarType
import com.example.ui.start.AvatarHeadshot
import com.example.ui.theme.StudioBlueBright
import com.example.ui.theme.StudioBluePrimary
import com.example.ui.theme.StudioDivider
import com.example.ui.theme.StudioGlassBackdrop
import com.example.ui.theme.StudioGlassBorder
import com.example.ui.theme.StudioGlassSurface
import com.example.ui.theme.StudioPanelBorder
import com.example.ui.theme.StudioStopRed
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@Composable
fun GlassModalWrapper(
  visible: Boolean,
  onDismiss: () -> Unit,
  content: @Composable () -> Unit,
) {
  AnimatedVisibility(
    visible = visible,
    enter = fadeIn() + scaleIn(initialScale = 0.94f),
    exit = fadeOut() + scaleOut(targetScale = 0.94f),
  ) {
    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .background(StudioGlassBackdrop)
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onDismiss,
          ),
      contentAlignment = Alignment.Center,
    ) {
      Surface(
        color = StudioGlassSurface,
        shape = RoundedCornerShape(18.dp),
        modifier =
          Modifier
            .padding(20.dp)
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .border(1.dp, StudioGlassBorder, RoundedCornerShape(18.dp))
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
              onClick = {},
            ),
      ) {
        content()
      }
    }
  }
}

@Composable
fun RobloxAccountModal(
  visible: Boolean,
  accounts: List<RobloxAccountProfile>,
  activeAccount: RobloxAccountProfile?,
  playtestAvatarMode: String,
  onSelectAccount: (RobloxAccountProfile) -> Unit,
  onSelectGuest: () -> Unit,
  onAddAccount: () -> Unit,
  onCyclePlaytestAvatar: () -> Unit,
  onOpenMyGames: () -> Unit,
  onDismiss: () -> Unit,
) {
  GlassModalWrapper(visible = visible, onDismiss = onDismiss) {
    Column(
      modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Roblox Account",
        style = MaterialTheme.typography.titleLarge,
        color = StudioTextPrimary,
      )

      accounts.forEach { acc ->
        val isActive = activeAccount?.userId == acc.userId
        Surface(
          onClick = { onSelectAccount(acc) },
          color = if (isActive) StudioBluePrimary.copy(alpha = 0.16f) else StudioSurfaceVariant,
          shape = RoundedCornerShape(12.dp),
          modifier =
            Modifier
              .fillMaxWidth()
              .border(
                1.dp,
                if (isActive) StudioBluePrimary else StudioPanelBorder,
                RoundedCornerShape(12.dp),
              )
              .testTag("account_row_${acc.username}"),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            AvatarHeadshot(account = acc, sizeDp = 40)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(acc.displayName, style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
              Text(
                "@${acc.username} • ${if (isActive) "signed in" else "saved"}",
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary,
              )
            }
            if (isActive) {
              Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "Active account",
                tint = StudioBlueBright,
              )
            }
          }
        }
      }

      // Guest Option
      val isGuest = activeAccount == null
      Surface(
        onClick = onSelectGuest,
        color = if (isGuest) StudioBluePrimary.copy(alpha = 0.16f) else StudioSurfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier =
          Modifier
            .fillMaxWidth()
            .border(
              1.dp,
              if (isGuest) StudioBluePrimary else StudioPanelBorder,
              RoundedCornerShape(12.dp),
            )
            .testTag("account_row_guest"),
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier = Modifier.size(40.dp).clip(CircleShape).background(StudioSurface),
            contentAlignment = Alignment.Center,
          ) {
            Icon(Icons.Default.Person, contentDescription = null, tint = StudioTextSecondary)
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text("Guest", style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
            Text(
              "Use without an account",
              style = MaterialTheme.typography.bodySmall,
              color = StudioTextSecondary,
            )
          }
          if (isGuest) {
            Icon(
              imageVector = Icons.Default.CheckCircle,
              contentDescription = "Active guest",
              tint = StudioBlueBright,
            )
          }
        }
      }

      OutlinedButton(
        onClick = onAddAccount,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().testTag("account_add_another"),
      ) {
        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Add another account...", color = StudioTextPrimary)
      }

      HorizontalDivider(color = StudioDivider)

      Surface(
        onClick = onCyclePlaytestAvatar,
        color = StudioSurfaceVariant,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().testTag("account_playtest_avatar"),
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Default.SportsEsports, contentDescription = null, tint = StudioBlueBright)
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text =
              if (activeAccount != null)
                "Playtest avatar: $playtestAvatarMode (@${activeAccount.username})..."
              else "Playtest avatar: $playtestAvatarMode (Guest)...",
            style = MaterialTheme.typography.bodyMedium,
            color = StudioTextPrimary,
          )
        }
      }

      Surface(
        onClick = onOpenMyGames,
        color = StudioSurfaceVariant,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().testTag("account_my_games"),
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("My Games...", style = MaterialTheme.typography.bodyMedium, color = StudioBlueBright)
        }
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Button(
          onClick = onDismiss,
          colors = ButtonDefaults.buttonColors(containerColor = StudioBluePrimary),
          modifier = Modifier.testTag("account_modal_close"),
        ) {
          Text("CLOSE")
        }
      }
    }
  }
}

@Composable
fun AddRobloxAccountDialog(
  visible: Boolean,
  savedClientId: String,
  isLoading: Boolean,
  awaitingOAuthCallback: Boolean,
  error: String?,
  onLaunchOAuthPkce: (String) -> Unit,
  onPasteOAuthCallback: (String) -> Unit,
  onConfirmUsername: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  if (!visible) return
  var useOAuthTab by remember { mutableStateOf(true) }
  var clientId by remember(savedClientId) { mutableStateOf(savedClientId) }
  var callbackUrl by remember { mutableStateOf("") }
  var username by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    title = { Text("Add Roblox Account", color = StudioTextPrimary) },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Surface(
            onClick = { useOAuthTab = true },
            color = if (useOAuthTab) StudioBluePrimary else StudioSurfaceVariant,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.weight(1f),
          ) {
            Box(Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
              Text("OAuth 2.0 PKCE", style = MaterialTheme.typography.labelMedium, color = Color.White)
            }
          }
          Surface(
            onClick = { useOAuthTab = false },
            color = if (!useOAuthTab) StudioBluePrimary else StudioSurfaceVariant,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.weight(1f),
          ) {
            Box(Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
              Text("Username Lookup", style = MaterialTheme.typography.labelMedium, color = Color.White)
            }
          }
        }

        if (useOAuthTab) {
          Text(
            "Sign in via Roblox Open Cloud OAuth 2.0 (S256 PKCE). Redirect URI: mobilestudio://oauth/callback",
            style = MaterialTheme.typography.bodySmall,
            color = StudioTextSecondary,
          )
          OutlinedTextField(
            value = clientId,
            onValueChange = { clientId = it },
            label = { Text("Roblox OAuth Client ID") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("oauth_client_id_input"),
          )
          if (awaitingOAuthCallback) {
            OutlinedTextField(
              value = callbackUrl,
              onValueChange = { callbackUrl = it },
              label = { Text("Paste callback URL if browser didn't redirect") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            if (callbackUrl.isNotBlank()) {
              Button(
                onClick = { onPasteOAuthCallback(callbackUrl) },
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text("Complete OAuth Sign-In")
              }
            }
          }
        } else {
          Text(
            "Connect any public Roblox account by handle to load avatar headshot, My Games, and Group Games.",
            style = MaterialTheme.typography.bodySmall,
            color = StudioTextSecondary,
          )
          OutlinedTextField(
            value = username,
            onValueChange = { username = it },
            label = { Text("Username (e.g. Builderman)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("add_account_username_input"),
          )
        }

        if (error != null) {
          Text(error, style = MaterialTheme.typography.bodySmall, color = StudioStopRed)
        }
        if (isLoading) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Authenticating with Roblox...", style = MaterialTheme.typography.bodySmall)
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (useOAuthTab) onLaunchOAuthPkce(clientId)
          else onConfirmUsername(username)
        },
        enabled = !isLoading && if (useOAuthTab) clientId.isNotBlank() else username.isNotBlank(),
        modifier = Modifier.testTag("add_account_confirm"),
      ) {
        Text(if (useOAuthTab) "Authorize Roblox" else "Connect")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("CANCEL") }
    },
  )
}

@Composable
fun PlaytestAvatarModal(
  visible: Boolean,
  activeAccount: RobloxAccountProfile?,
  currentMode: String,
  currentRig: GameAvatarType,
  onSave: (mode: String, rig: GameAvatarType) -> Unit,
  onDismiss: () -> Unit,
) {
  if (!visible) return
  var selectedMode by remember(currentMode) { mutableStateOf(currentMode) }
  var selectedRig by remember(currentRig) { mutableStateOf(currentRig) }
  val modes = listOf("My avatar", "Classic Noob", "Guest Avatar")

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    title = { Text("Playtest Avatar", color = StudioTextPrimary) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text =
            if (activeAccount != null) "Character appearance for @${activeAccount.username}"
            else "Character appearance in Guest mode",
          style = MaterialTheme.typography.bodySmall,
          color = StudioTextSecondary,
        )
        modes.forEach { mode ->
          val active = selectedMode == mode
          Surface(
            onClick = { selectedMode = mode },
            color = if (active) StudioBluePrimary.copy(alpha = 0.2f) else StudioSurfaceVariant,
            shape = RoundedCornerShape(8.dp),
            modifier =
              Modifier
                .fillMaxWidth()
                .border(1.dp, if (active) StudioBluePrimary else StudioPanelBorder, RoundedCornerShape(8.dp)),
          ) {
            Text(
              text = mode,
              style = MaterialTheme.typography.bodyMedium,
              color = StudioTextPrimary,
              modifier = Modifier.padding(12.dp),
            )
          }
        }
        Text("Rig Type", style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          GameAvatarType.entries.forEach { rig ->
            val selected = selectedRig == rig
            Surface(
              onClick = { selectedRig = rig },
              color = if (selected) StudioBluePrimary else StudioSurfaceVariant,
              shape = RoundedCornerShape(8.dp),
            ) {
              Text(
                text = rig.displayName,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) Color.White else StudioTextPrimary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              )
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(selectedMode, selectedRig)
          onDismiss()
        },
        colors = ButtonDefaults.buttonColors(containerColor = StudioBluePrimary),
      ) {
        Text("SAVE")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("CANCEL") }
    },
  )
}

@Composable
fun ConfirmRemoveRecentDialog(
  placeTitle: String?,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  if (placeTitle == null) return
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    title = { Text("Remove from Recent?", color = StudioTextPrimary) },
    text = {
      Text(
        "Remove \"$placeTitle\" from your Recent list? Local files on your device will not be deleted.",
        style = MaterialTheme.typography.bodyMedium,
        color = StudioTextSecondary,
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        colors = ButtonDefaults.buttonColors(containerColor = StudioStopRed),
        modifier = Modifier.testTag("confirm_remove_recent_btn"),
      ) {
        Text("Remove")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("CANCEL") }
    },
  )
}

@Composable
fun StudioSettingsModal(
  visible: Boolean,
  settings: StudioSettingsState,
  onUpdate: ((StudioSettingsState) -> StudioSettingsState) -> Unit,
  onDismiss: () -> Unit,
) {
  GlassModalWrapper(visible = visible, onDismiss = onDismiss) {
    Column(
      modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("Studio Settings", style = MaterialTheme.typography.titleLarge, color = StudioTextPrimary)
      SettingToggleRow(
        label = "Viewport Shadows",
        checked = settings.showShadows,
        onCheckedChange = { v -> onUpdate { it.copy(showShadows = v) } },
      )
      SettingToggleRow(
        label = "Collisions Enabled",
        checked = settings.collisionsEnabled,
        onCheckedChange = { v -> onUpdate { it.copy(collisionsEnabled = v) } },
      )
      SettingToggleRow(
        label = "Select Whole Models",
        checked = settings.selectModelsWhole,
        onCheckedChange = { v -> onUpdate { it.copy(selectModelsWhole = v) } },
      )
      SettingToggleRow(
        label = "Auto-Save Places",
        checked = settings.autoSaveEnabled,
        onCheckedChange = { v -> onUpdate { it.copy(autoSaveEnabled = v) } },
      )
      OutlinedTextField(
        value = settings.openCloudApiKey,
        onValueChange = { key -> onUpdate { it.copy(openCloudApiKey = key) } },
        label = { Text("Open Cloud API Key (optional)") },
        placeholder = { Text("Used for universe-places write/read") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("settings_open_cloud_key"),
      )
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Button(onClick = onDismiss) { Text("CLOSE") }
      }
    }
  }
}

@Composable
private fun SettingToggleRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodyLarge, color = StudioTextPrimary)
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@Composable
fun AboutMobileStudioModal(
  visible: Boolean,
  onDismiss: () -> Unit,
) {
  GlassModalWrapper(visible = visible, onDismiss = onDismiss) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
          painter = painterResource(id = R.drawable.app_icon_studio_cube_1795789545992),
          contentDescription = "Mobile Studio",
          modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)),
          contentScale = ContentScale.Crop,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column {
          Text("Mobile Studio v2.5", style = MaterialTheme.typography.titleLarge, color = StudioTextPrimary)
          Text("Native Android Roblox Studio Replica", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
        }
      }
      Text(
        "Built with canonical Roblox DataModel services, BrickColor 64 palette, Studio Ribbon & Dockable Windows, and full .rbxl / .rbxm / .rbxlx / .rbxmx binary & XML compatibility.",
        style = MaterialTheme.typography.bodyMedium,
        color = StudioTextSecondary,
      )
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Button(onClick = onDismiss) { Text("CLOSE") }
      }
    }
  }
}

@Composable
fun GameSettingsModal(
  visible: Boolean,
  placeTitle: String,
  avatarType: GameAvatarType,
  gravity: Float,
  walkSpeed: Float,
  jumpPower: Float,
  onSaveGameSettings: (
    title: String,
    avatarType: GameAvatarType,
    gravity: Float,
    walkSpeed: Float,
    jumpPower: Float,
  ) -> Unit,
  onDismiss: () -> Unit,
) {
  if (!visible) return
  var titleText by remember(placeTitle) { mutableStateOf(placeTitle) }
  var selectedAvatar by remember(avatarType) { mutableStateOf(avatarType) }
  var gravityText by remember(gravity) { mutableStateOf(gravity.toString()) }
  var walkSpeedText by remember(walkSpeed) { mutableStateOf(walkSpeed.toString()) }
  var jumpPowerText by remember(jumpPower) { mutableStateOf(jumpPower.toString()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    title = { Text("Game Settings", color = StudioTextPrimary) },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = titleText,
          onValueChange = { titleText = it },
          label = { Text("Game Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("game_settings_name"),
        )
        Text("Avatar Type", style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          GameAvatarType.entries.forEach { rig ->
            val selected = rig == selectedAvatar
            Surface(
              onClick = { selectedAvatar = rig },
              color = if (selected) StudioBluePrimary else StudioSurfaceVariant,
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.testTag("game_settings_avatar_${rig.name.lowercase()}"),
            ) {
              Text(
                text = rig.displayName,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) Color.White else StudioTextPrimary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
              )
            }
          }
        }
        HorizontalDivider(color = StudioDivider)
        Text("World & Character", style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
        OutlinedTextField(
          value = gravityText,
          onValueChange = { gravityText = it },
          label = { Text("World Gravity (studs/s², default 196.2)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("game_settings_gravity"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = walkSpeedText,
            onValueChange = { walkSpeedText = it },
            label = { Text("WalkSpeed") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("game_settings_walkspeed"),
          )
          OutlinedTextField(
            value = jumpPowerText,
            onValueChange = { jumpPowerText = it },
            label = { Text("JumpPower") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("game_settings_jumppower"),
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSaveGameSettings(
            titleText,
            selectedAvatar,
            gravityText.toFloatOrNull()?.coerceIn(0f, 1000f) ?: gravity,
            walkSpeedText.toFloatOrNull()?.coerceIn(0f, 500f) ?: walkSpeed,
            jumpPowerText.toFloatOrNull()?.coerceIn(0f, 500f) ?: jumpPower,
          )
          onDismiss()
        },
        colors = ButtonDefaults.buttonColors(containerColor = StudioBluePrimary),
        modifier = Modifier.testTag("game_settings_save"),
      ) {
        Text("SAVE")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("CANCEL") }
    },
  )
}

@Composable
fun LoadingProgressOverlay(message: String?) {
  if (message == null) return
  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(StudioGlassBackdrop)
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = {},
        ),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      color = StudioGlassSurface,
      shape = RoundedCornerShape(16.dp),
      modifier =
        Modifier
          .padding(24.dp)
          .border(1.dp, StudioGlassBorder, RoundedCornerShape(16.dp))
          .testTag("loading_progress_overlay"),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        CircularProgressIndicator(
          color = StudioBluePrimary,
          modifier = Modifier.size(26.dp),
          strokeWidth = 3.dp,
        )
        Text(
          text = message,
          style = MaterialTheme.typography.titleMedium,
          color = StudioTextPrimary,
        )
      }
    }
  }
}

@Composable
fun UnsavedChangesDialog(
  placeTitle: String,
  visible: Boolean,
  onSaveAndContinue: () -> Unit,
  onDiscardAndContinue: () -> Unit,
  onDismiss: () -> Unit,
) {
  if (!visible) return
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    title = { Text("Save changes to \"$placeTitle\"?", color = StudioTextPrimary) },
    text = {
      Text(
        "Your place has unsaved changes. Save a local copy before closing?",
        style = MaterialTheme.typography.bodyMedium,
        color = StudioTextSecondary,
      )
    },
    confirmButton = {
      Button(
        onClick = onSaveAndContinue,
        colors = ButtonDefaults.buttonColors(containerColor = StudioBluePrimary),
        modifier = Modifier.testTag("unsaved_save_btn"),
      ) {
        Text("Save")
      }
    },
    dismissButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton(onClick = onDismiss) { Text("Cancel") }
        TextButton(
          onClick = onDiscardAndContinue,
          modifier = Modifier.testTag("unsaved_discard_btn"),
        ) {
          Text("Don't Save", color = StudioStopRed)
        }
      }
    },
  )
}

@Composable
fun SaveFormatChooserDialog(
  visible: Boolean,
  isSelectionExport: Boolean,
  baseName: String,
  onChooseBinary: () -> Unit,
  onChooseXml: () -> Unit,
  onDismiss: () -> Unit,
) {
  if (!visible) return
  val binExt = if (isSelectionExport) ".rbxm" else ".rbxl"
  val xmlExt = if (isSelectionExport) ".rbxmx" else ".rbxlx"
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    title = {
      Text(
        if (isSelectionExport) "Export Selection Format" else "Save Place Copy Format",
        color = StudioTextPrimary,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          "Choose how to save \"$baseName\":",
          style = MaterialTheme.typography.bodySmall,
          color = StudioTextSecondary,
        )
        Surface(
          onClick = {
            onDismiss()
            onChooseBinary()
          },
          color = StudioSurfaceVariant,
          shape = RoundedCornerShape(10.dp),
          modifier =
            Modifier
              .fillMaxWidth()
              .border(1.dp, StudioPanelBorder, RoundedCornerShape(10.dp))
              .testTag("save_format_binary"),
        ) {
          Column(modifier = Modifier.padding(12.dp)) {
            Text("Roblox Binary ($binExt)", style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
            Text("Compact LZ4-compressed binary compatible with Roblox Studio & Open Cloud", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
          }
        }
        Surface(
          onClick = {
            onDismiss()
            onChooseXml()
          },
          color = StudioSurfaceVariant,
          shape = RoundedCornerShape(10.dp),
          modifier =
            Modifier
              .fillMaxWidth()
              .border(1.dp, StudioPanelBorder, RoundedCornerShape(10.dp))
              .testTag("save_format_xml"),
        ) {
          Column(modifier = Modifier.padding(12.dp)) {
            Text("Roblox XML ($xmlExt)", style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
            Text("Human-readable XML v4 format", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
fun FlySpeedModal(
  visible: Boolean,
  currentSpeed: Float,
  onSelectSpeed: (Float) -> Unit,
  onDismiss: () -> Unit,
) {
  val speeds = listOf(0.1f, 0.25f, 0.5f, 1f, 2f, 4f, 8f, 16f)
  GlassModalWrapper(visible = visible, onDismiss = onDismiss) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("Fly speed", style = MaterialTheme.typography.titleLarge, color = StudioTextPrimary)
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        speeds.chunked(4).forEach { row ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            row.forEach { speed ->
              val label =
                if (speed >= 1f) "x${speed.toInt()}" else "x$speed"
              val selected = currentSpeed == speed
              Surface(
                onClick = {
                  onSelectSpeed(speed)
                  onDismiss()
                },
                color = if (selected) StudioBluePrimary else StudioSurfaceVariant,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f),
              ) {
                Box(
                  modifier = Modifier.padding(vertical = 10.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) Color.White else StudioTextPrimary,
                  )
                }
              }
            }
          }
        }
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = onDismiss) { Text("CANCEL") }
      }
    }
  }
}
