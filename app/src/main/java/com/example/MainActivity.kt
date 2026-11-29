package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.StartPageTab
import com.example.engine.DataModelTreeOps
import com.example.ui.editor.EditorWorkspaceScreen
import com.example.ui.modals.AboutMobileStudioModal
import com.example.ui.modals.AddRobloxAccountDialog
import com.example.ui.modals.ConfirmRemoveRecentDialog
import com.example.ui.modals.FlySpeedModal
import com.example.ui.modals.GameSettingsModal
import com.example.ui.modals.LoadingProgressOverlay
import com.example.ui.modals.PlaytestAvatarModal
import com.example.ui.modals.RobloxAccountModal
import com.example.ui.modals.SaveFormatChooserDialog
import com.example.ui.modals.StudioSettingsModal
import com.example.ui.modals.UnsavedChangesDialog
import com.example.ui.start.StartPageScreen
import com.example.ui.theme.MobileStudioTheme
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBluePrimary
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioTextPrimary
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

  private val studioViewModel: StudioViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val darkBar = SystemBarStyle.dark(StudioBackground.toArgb())
    enableEdgeToEdge(statusBarStyle = darkBar, navigationBarStyle = darkBar)
    handleOAuthIntent(intent)
    setContent {
      MobileStudioTheme {
        MobileStudioRoot(
          viewModel = studioViewModel,
          onLaunchExternalUri = { uri ->
            runCatching {
              startActivity(Intent(Intent.ACTION_VIEW, uri))
            }.onFailure {
              studioViewModel.showToast("Unable to open browser for Roblox OAuth.")
            }
          },
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleOAuthIntent(intent)
  }

  private fun handleOAuthIntent(intent: Intent?) {
    val data = intent?.data ?: return
    if (data.scheme == "mobilestudio" && data.host == "oauth") {
      studioViewModel.handleOAuthCallbackUri(data)
    }
  }
}

@Composable
fun MobileStudioRoot(
  viewModel: StudioViewModel,
  onLaunchExternalUri: (Uri) -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current

  val openFileLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
      if (uri != null) {
        runCatching {
          context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val name = resolveDisplayName(context, uri)
        viewModel.openExternalPlaceUri(uri, name)
      }
    }

  val exportBinaryPlaceLauncher =
    rememberLauncherForActivityResult(
      ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
      if (uri != null) {
        viewModel.exportPlaceToUri(uri, exportBinary = true)
      }
    }

  val exportXmlPlaceLauncher =
    rememberLauncherForActivityResult(
      ActivityResultContracts.CreateDocument("application/xml")
    ) { uri: Uri? ->
      if (uri != null) {
        viewModel.exportPlaceToUri(uri, exportBinary = false)
      }
    }

  val exportBinarySelectionLauncher =
    rememberLauncherForActivityResult(
      ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
      if (uri != null) {
        viewModel.exportSelectionToUri(uri, exportBinary = true)
      }
    }

  val exportXmlSelectionLauncher =
    rememberLauncherForActivityResult(
      ActivityResultContracts.CreateDocument("application/xml")
    ) { uri: Uri? ->
      if (uri != null) {
        viewModel.exportSelectionToUri(uri, exportBinary = false)
      }
    }

  val importModelLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
      if (uri != null) {
        runCatching {
          context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val name = resolveDisplayName(context, uri)
        viewModel.importModelIntoToolbox(uri, name)
      }
    }

  val installPluginFileLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
      if (uri != null) {
        runCatching {
          context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val name = resolveDisplayName(context, uri)
        viewModel.installPluginFromFile(uri, name)
      }
    }

  LaunchedEffect(state.toastMessage) {
    if (state.toastMessage != null) {
      delay(2600L)
      viewModel.dismissToast()
    }
  }

  Box(modifier = Modifier.fillMaxSize()) {
    Crossfade(targetState = state.isInEditor, label = "root_screen_switch") { inEditor ->
      if (inEditor) {
        EditorWorkspaceScreen(
          state = state,
          viewModel = viewModel,
          onOpenFilePicker = { openFileLauncher.launch(arrayOf("*/*")) },
          onImportModelPicker = { importModelLauncher.launch(arrayOf("*/*")) },
          onInstallPluginFilePicker = { installPluginFileLauncher.launch(arrayOf("*/*")) },
        )
      } else {
        StartPageScreen(
          state = state,
          onSelectTab = viewModel::selectStartTab,
          onOpenTemplate = { tpl -> viewModel.openTemplate(tpl) },
          onOpenRecent = viewModel::openRecentPlace,
          onRemoveRecent = viewModel::requestRemoveRecent,
          onOpenCloudPlace = viewModel::openCloudOrLocalPlace,
          onOpenFilePicker = { openFileLauncher.launch(arrayOf("*/*")) },
          onOpenAccountModal = { viewModel.setAccountModalVisible(true) },
          onOpenSettingsModal = { viewModel.setSettingsModalVisible(true) },
          onOpenAboutModal = { viewModel.setAboutModalVisible(true) },
          onUpdateRecentSearch = viewModel::updateRecentSearch,
          onUpdateGamesSearch = viewModel::updateGamesSearch,
        )
      }
    }

    // Shared Translucent Studio Modals
    RobloxAccountModal(
      visible = state.showAccountModal,
      accounts = state.accounts,
      activeAccount = state.activeAccount,
      playtestAvatarMode = state.settings.playtestAvatarMode,
      onSelectAccount = viewModel::selectAccount,
      onSelectGuest = viewModel::switchToGuest,
      onAddAccount = { viewModel.setAddAccountDialogVisible(true) },
      onCyclePlaytestAvatar = { viewModel.setPlaytestAvatarDialogVisible(true) },
      onOpenMyGames = {
        viewModel.setAccountModalVisible(false)
        viewModel.requestNavigateHome()
        viewModel.selectStartTab(StartPageTab.MyGames)
      },
      onDismiss = { viewModel.setAccountModalVisible(false) },
    )

    AddRobloxAccountDialog(
      visible = state.showAddAccountDialog,
      savedClientId = state.settings.oauthClientId,
      isLoading = state.isLookingUpAccount,
      awaitingOAuthCallback = state.oauthAwaitingCallback,
      error = state.accountLookupError,
      onLaunchOAuthPkce = { clientId ->
        val authUri = viewModel.beginOAuthPkceFlow(clientId)
        if (authUri != null) onLaunchExternalUri(authUri)
      },
      onPasteOAuthCallback = { rawUrl ->
        runCatching { Uri.parse(rawUrl.trim()) }.getOrNull()?.let { uri ->
          viewModel.handleOAuthCallbackUri(uri)
        }
      },
      onConfirmUsername = viewModel::addRobloxAccount,
      onDismiss = { viewModel.setAddAccountDialogVisible(false) },
    )

    PlaytestAvatarModal(
      visible = state.showPlaytestAvatarDialog,
      activeAccount = state.activeAccount,
      currentMode = state.settings.playtestAvatarMode,
      currentRig = state.settings.playtestAvatarRig,
      onSave = { mode, rig ->
        viewModel.updateSettings {
          it.copy(playtestAvatarMode = mode, playtestAvatarRig = rig)
        }
        viewModel.updateAvatarType(rig)
      },
      onDismiss = { viewModel.setPlaytestAvatarDialogVisible(false) },
    )

    ConfirmRemoveRecentDialog(
      placeTitle = state.pendingRemoveRecent?.title,
      onConfirm = viewModel::confirmRemoveRecent,
      onDismiss = viewModel::dismissRemoveRecent,
    )

    StudioSettingsModal(
      visible = state.showSettingsModal,
      settings = state.settings,
      onUpdate = viewModel::updateSettings,
      onDismiss = { viewModel.setSettingsModalVisible(false) },
    )

    AboutMobileStudioModal(
      visible = state.showAboutModal,
      onDismiss = { viewModel.setAboutModalVisible(false) },
    )

    GameSettingsModal(
      visible = state.showGameSettingsModal,
      placeTitle = state.document.title,
      avatarType = state.document.avatarType,
      gravity = state.document.gravity,
      walkSpeed = state.document.walkSpeed,
      jumpPower = state.document.jumpPower,
      onSaveGameSettings = viewModel::updateGameSettings,
      onDismiss = { viewModel.setGameSettingsModalVisible(false) },
    )

    FlySpeedModal(
      visible = state.showFlySpeedModal,
      currentSpeed = state.settings.flySpeedMultiplier,
      onSelectSpeed = { speed ->
        viewModel.updateSettings { it.copy(flySpeedMultiplier = speed) }
      },
      onDismiss = { viewModel.setFlySpeedModalVisible(false) },
    )

    val exportBaseName =
      if (state.saveFormatIsSelection) {
        DataModelTreeOps.findById(state.document.rootServices, state.selectedInstanceId)?.name
          ?: "Model"
      } else {
        state.document.title
      }

    SaveFormatChooserDialog(
      visible = state.showSaveFormatDialog,
      isSelectionExport = state.saveFormatIsSelection,
      baseName = exportBaseName,
      onChooseBinary = {
        if (state.saveFormatIsSelection) {
          exportBinarySelectionLauncher.launch("${exportBaseName}.rbxm")
        } else {
          exportBinaryPlaceLauncher.launch("${exportBaseName}.rbxl")
        }
      },
      onChooseXml = {
        if (state.saveFormatIsSelection) {
          exportXmlSelectionLauncher.launch("${exportBaseName}.rbxmx")
        } else {
          exportXmlPlaceLauncher.launch("${exportBaseName}.rbxlx")
        }
      },
      onDismiss = viewModel::dismissSaveFormatDialog,
    )

    UnsavedChangesDialog(
      placeTitle = state.document.title,
      visible = state.pendingUnsavedAction != null,
      onSaveAndContinue = viewModel::confirmSaveBeforeUnsavedAction,
      onDiscardAndContinue = viewModel::discardUnsavedAction,
      onDismiss = viewModel::dismissUnsavedAction,
    )

    LoadingProgressOverlay(message = state.loadingMessage)

    // Studio Toast Pill
    AnimatedVisibility(
      visible = state.toastMessage != null,
      enter = fadeIn() + slideInVertically { it },
      exit = fadeOut() + slideOutVertically { it },
      modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp),
    ) {
      Surface(
        color = StudioSurface,
        shape = RoundedCornerShape(24.dp),
        shadowElevation = 8.dp,
        modifier =
          Modifier
            .border(1.dp, StudioBluePrimary, RoundedCornerShape(24.dp))
            .testTag("studio_toast"),
      ) {
        Text(
          text = state.toastMessage.orEmpty(),
          style = MaterialTheme.typography.bodyMedium,
          color = StudioTextPrimary,
          modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
        )
      }
    }
  }
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String {
  context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
    if (idx >= 0 && cursor.moveToFirst()) {
      return cursor.getString(idx) ?: "Place.rbxlx"
    }
  }
  return uri.lastPathSegment?.substringAfterLast("/") ?: "Place.rbxlx"
}
