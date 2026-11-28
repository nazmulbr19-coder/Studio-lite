package com.example.ui.editor

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.CloudPlaceItem
import com.example.data.InstalledPlugin
import com.example.data.PlaceVersionEntry
import com.example.data.RobloxAccountProfile
import com.example.engine.GameAvatarType
import com.example.ui.theme.StudioBlueBright
import com.example.ui.theme.StudioBluePrimary
import com.example.ui.theme.StudioDivider
import com.example.ui.theme.StudioPanelBorder
import com.example.ui.theme.StudioStopRed
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@Composable
fun OpenFromRobloxDialog(
  activeAccount: RobloxAccountProfile?,
  cloudGames: List<CloudPlaceItem>,
  localGames: List<CloudPlaceItem>,
  onOpenPlace: (CloudPlaceItem) -> Unit,
  onOpenAccountModal: () -> Unit,
  onDismiss: () -> Unit,
) {
  val items = remember(cloudGames, localGames) { cloudGames + localGames }
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    title = { Text("Open from Roblox (My Games)", color = StudioTextPrimary) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (activeAccount == null) {
          Text(
            "Sign in with a Roblox account to load your online universes, or open a saved local place below.",
            style = MaterialTheme.typography.bodySmall,
            color = StudioTextSecondary,
          )
          OutlinedButton(onClick = {
            onDismiss()
            onOpenAccountModal()
          }) {
            Text("Sign in to Roblox Account...")
          }
        } else {
          Text(
            "Signed in as @${activeAccount.username}",
            style = MaterialTheme.typography.labelMedium,
            color = StudioBlueBright,
          )
        }
        HorizontalDivider(color = StudioDivider)
        if (items.isEmpty()) {
          Text(
            "No cloud or local saved games found yet.",
            style = MaterialTheme.typography.bodySmall,
            color = StudioTextSecondary,
          )
        } else {
          LazyColumn(
            modifier = Modifier.height(230.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            items(items, key = { it.id }) { item ->
              Surface(
                onClick = {
                  onOpenPlace(item)
                  onDismiss()
                },
                color = StudioSurfaceVariant,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().border(0.5.dp, StudioPanelBorder, RoundedCornerShape(8.dp)),
              ) {
                Column(modifier = Modifier.padding(10.dp)) {
                  Text(item.name, style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
                  Text("${item.ownerLabel} • ${item.updatedLabel}", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = { TextButton(onClick = onDismiss) { Text("CLOSE") } },
  )
}

@Composable
fun PublishToRobloxDialog(
  initialTitle: String,
  initialUniverseId: Long?,
  initialPlaceId: Long?,
  savedOpenCloudKey: String,
  publishAsMode: Boolean,
  activeAccount: RobloxAccountProfile?,
  onConfirm: (
    title: String,
    description: String,
    publishAs: Boolean,
    universeId: Long?,
    placeId: Long?,
    openCloudKey: String,
  ) -> Unit,
  onDismiss: () -> Unit,
) {
  var title by remember(initialTitle) { mutableStateOf(initialTitle) }
  var description by remember { mutableStateOf("") }
  var universeIdText by remember(initialUniverseId) { mutableStateOf(initialUniverseId?.toString() ?: "") }
  var placeIdText by remember(initialPlaceId) { mutableStateOf(initialPlaceId?.toString() ?: "") }
  var apiKeyText by remember(savedOpenCloudKey) { mutableStateOf(savedOpenCloudKey) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    title = {
      Text(
        if (publishAsMode) "Publish to Roblox As..." else "Publish to Roblox",
        color = StudioTextPrimary,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          when {
            activeAccount?.isOAuthAuthenticated == true -> "OAuth Creator: @${activeAccount.username}"
            activeAccount != null -> "Profile: @${activeAccount.username} (Local snapshot or Open Cloud key)"
            else -> "Guest (saves local snapshot & version history)"
          },
          style = MaterialTheme.typography.labelMedium,
          color = StudioBlueBright,
        )
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("Place Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("publish_title_input"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = universeIdText,
            onValueChange = { universeIdText = it.filter { ch -> ch.isDigit() } },
            label = { Text("Universe ID") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("publish_universe_id"),
          )
          OutlinedTextField(
            value = placeIdText,
            onValueChange = { placeIdText = it.filter { ch -> ch.isDigit() } },
            label = { Text("Place ID") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("publish_place_id"),
          )
        }
        if (activeAccount?.isOAuthAuthenticated != true) {
          OutlinedTextField(
            value = apiKeyText,
            onValueChange = { apiKeyText = it },
            label = { Text("Open Cloud API Key (for live .rbxl upload)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text("Version / Publish Note (optional)") },
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onConfirm(
            title,
            description,
            publishAsMode,
            universeIdText.toLongOrNull(),
            placeIdText.toLongOrNull(),
            apiKeyText.trim(),
          )
        },
        colors = ButtonDefaults.buttonColors(containerColor = StudioBluePrimary),
        modifier = Modifier.testTag("publish_confirm_btn"),
      ) {
        Text("PUBLISH")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL") } },
  )
}

@Composable
fun VersionHistoryDialog(
  placeTitle: String,
  linkedPlaceId: Long?,
  versions: List<PlaceVersionEntry>,
  onRestore: (PlaceVersionEntry) -> Unit,
  onDownloadCloudVersion: (placeId: Long, versionNumber: Int) -> Unit,
  onDismiss: () -> Unit,
) {
  var placeIdText by remember(linkedPlaceId) { mutableStateOf(linkedPlaceId?.toString() ?: "") }
  var versionText by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    title = { Text("Download & Version History — $placeTitle", color = StudioTextPrimary) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          OutlinedTextField(
            value = placeIdText,
            onValueChange = { placeIdText = it.filter { c -> c.isDigit() } },
            label = { Text("Place ID") },
            singleLine = true,
            modifier = Modifier.weight(1.3f),
          )
          OutlinedTextField(
            value = versionText,
            onValueChange = { versionText = it.filter { c -> c.isDigit() } },
            label = { Text("Ver #") },
            singleLine = true,
            modifier = Modifier.weight(0.9f),
          )
          Button(
            onClick = {
              val pid = placeIdText.toLongOrNull() ?: return@Button
              val ver = versionText.toIntOrNull() ?: 1
              onDismiss()
              onDownloadCloudVersion(pid, ver)
            },
            enabled = (placeIdText.toLongOrNull() ?: 0L) > 0L,
            colors = ButtonDefaults.buttonColors(containerColor = StudioBluePrimary),
          ) {
            Text("Fetch")
          }
        }
        HorizontalDivider(color = StudioDivider)
        if (versions.isEmpty()) {
          Text("No local snapshots recorded yet.", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
        } else {
          LazyColumn(
            modifier = Modifier.height(210.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            items(versions, key = { it.versionNumber }) { ver ->
              Surface(
                color = StudioSurfaceVariant,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().border(0.5.dp, StudioPanelBorder, RoundedCornerShape(8.dp)),
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("Version ${ver.versionNumber} • ${ver.timestampLabel}", style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
                    Text(ver.note, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
                  }
                  IconButton(onClick = { onRestore(ver) }) {
                    Icon(Icons.Default.Restore, contentDescription = "Restore Version ${ver.versionNumber}", tint = StudioBlueBright)
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = { TextButton(onClick = onDismiss) { Text("CLOSE") } },
  )
}

@Composable
fun InstallPluginRobloxDialog(
  onInstall: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var input by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    title = { Text("Install Plugin from Roblox", color = StudioTextPrimary) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          "Enter a Roblox Plugin Asset ID or Creator Store URL to add it to the Plugins ribbon.",
          style = MaterialTheme.typography.bodySmall,
          color = StudioTextSecondary,
        )
        OutlinedTextField(
          value = input,
          onValueChange = { input = it },
          label = { Text("Asset ID or create.roblox.com URL") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("plugin_roblox_id_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onInstall(input) },
        colors = ButtonDefaults.buttonColors(containerColor = StudioBluePrimary),
      ) {
        Text("INSTALL")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL") } },
  )
}

@Composable
fun PluginManagerDialog(
  plugins: List<InstalledPlugin>,
  onToggleEnabled: (String) -> Unit,
  onRemove: (String) -> Unit,
  onInstallFromRoblox: () -> Unit,
  onInstallFromFile: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    title = { Text("Manage Plugins", color = StudioTextPrimary) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(onClick = {
            onDismiss()
            onInstallFromRoblox()
          }, modifier = Modifier.weight(1f)) {
            Text("From Roblox")
          }
          OutlinedButton(onClick = {
            onDismiss()
            onInstallFromFile()
          }, modifier = Modifier.weight(1f)) {
            Text("From File")
          }
        }
        HorizontalDivider(color = StudioDivider)
        if (plugins.isEmpty()) {
          Text(
            "No plugins installed yet. Install a plugin from Roblox ID or a local .rbxm/.lua file.",
            style = MaterialTheme.typography.bodySmall,
            color = StudioTextSecondary,
          )
        } else {
          LazyColumn(
            modifier = Modifier.height(220.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            items(plugins, key = { it.id }) { plg ->
              Surface(
                color = StudioSurfaceVariant,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(plg.name, style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
                    Text(plg.sourceLabel, style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
                  }
                  Switch(checked = plg.enabled, onCheckedChange = { onToggleEnabled(plg.id) })
                  IconButton(onClick = { onRemove(plg.id) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Uninstall ${plg.name}", tint = StudioStopRed)
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = { TextButton(onClick = onDismiss) { Text("CLOSE") } },
  )
}

@Composable
fun RigBuilderDialog(
  onInsertRig: (GameAvatarType, String) -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    title = { Text("Rig Builder", color = StudioTextPrimary) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          "Insert a standard Roblox character dummy rig with Humanoid & HumanoidRootPart.",
          style = MaterialTheme.typography.bodySmall,
          color = StudioTextSecondary,
        )
        listOf(
          Triple(GameAvatarType.R15, "R15 Block Rig", "15-joint articulated rig (UpperTorso, LowerTorso, Limbs)"),
          Triple(GameAvatarType.R6, "R6 Classic Rig", "Classic 6-part rig (Torso, Head, Left/Right Arms & Legs)"),
        ).forEach { (rigType, title, desc) ->
          Surface(
            onClick = { onInsertRig(rigType, title.replace(" ", "")) },
            color = StudioSurfaceVariant,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth().border(0.5.dp, StudioPanelBorder, RoundedCornerShape(8.dp)),
          ) {
            Column(modifier = Modifier.padding(12.dp)) {
              Text(title, style = MaterialTheme.typography.titleSmall, color = Color.White)
              Spacer(modifier = Modifier.height(2.dp))
              Text(desc, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
            }
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL") } },
  )
}

@Composable
fun AnimationEditorDialog(
  onCreateKeyframeSequence: () -> Unit,
  onCreateAnimationInstance: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    title = { Text("Animation Editor", color = StudioTextPrimary) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          "Create animation assets inside your selected rig or Workspace.",
          style = MaterialTheme.typography.bodySmall,
          color = StudioTextSecondary,
        )
        Surface(
          onClick = {
            onCreateKeyframeSequence()
            onDismiss()
          },
          color = StudioSurfaceVariant,
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(10.dp)) {
            Text("Create KeyframeSequence", style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
            Text("Adds an editable KeyframeSequence (Action priority) to your rig", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
          }
        }
        Surface(
          onClick = {
            onCreateAnimationInstance()
            onDismiss()
          },
          color = StudioSurfaceVariant,
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(10.dp)) {
            Text("Insert Animation Object", style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
            Text("Adds an Animation (rbxassetid://) to the selected instance", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = { TextButton(onClick = onDismiss) { Text("CLOSE") } },
  )
}

@Composable
fun AccessoryFittingDialog(
  onInsertAccessory: () -> Unit,
  onInsertAttachment: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    title = { Text("Accessory Fitting Tool", color = StudioTextPrimary) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          "Attach an Accessory (with Handle) or Attachment point to fit items onto R6/R15 rigs.",
          style = MaterialTheme.typography.bodySmall,
          color = StudioTextSecondary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = {
              onInsertAccessory()
              onDismiss()
            },
            colors = ButtonDefaults.buttonColors(containerColor = StudioBluePrimary),
            modifier = Modifier.weight(1f),
          ) {
            Text("Add Accessory")
          }
          Spacer(modifier = Modifier.width(2.dp))
          OutlinedButton(
            onClick = {
              onInsertAttachment()
              onDismiss()
            },
            modifier = Modifier.weight(1f),
          ) {
            Text("Add Attachment")
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = { TextButton(onClick = onDismiss) { Text("CLOSE") } },
  )
}
