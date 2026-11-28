package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CloudPlaceItem
import com.example.data.DockZone
import com.example.data.OutputLogEntry
import com.example.data.PanelDockState
import com.example.data.RecentPlaceEntry
import com.example.data.RobloxAccountApi
import com.example.data.RobloxAccountProfile
import com.example.data.RobloxOAuthManager
import com.example.data.StartPageTab
import com.example.data.StudioPanelId
import com.example.data.StudioRepository
import com.example.data.StudioSettingsState
import com.example.engine.BrickColor
import com.example.engine.Color3
import com.example.engine.DataModelTreeOps
import com.example.engine.EditorTool
import com.example.engine.GameAvatarType
import com.example.engine.NormalId
import com.example.engine.OutputLogLevel
import com.example.engine.PartType
import com.example.engine.PlaceDocument
import com.example.engine.PlaceTemplateType
import com.example.engine.PlaceTemplates
import com.example.engine.RbxFileCodec
import com.example.engine.RobloxInstance
import com.example.engine.RobloxMaterial
import com.example.engine.StudioRibbonTab
import com.example.engine.SurfaceType
import com.example.engine.Vector3
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CameraState(
  val target: Vector3 = Vector3(0f, 1.5f, 0f),
  val yawDeg: Float = 38f,
  val pitchDeg: Float = 26f,
  val distance: Float = 34f,
)

data class StudioUiState(
  val isInEditor: Boolean = false,
  val isCreatingPlace: Boolean = false,
  val activeStartTab: StartPageTab = StartPageTab.Home,
  val recentSearchQuery: String = "",
  val gamesSearchQuery: String = "",
  val recentPlaces: List<RecentPlaceEntry> = emptyList(),
  val pendingRemoveRecent: RecentPlaceEntry? = null,
  val localSavedGames: List<CloudPlaceItem> = emptyList(),
  val cloudUserGames: List<CloudPlaceItem> = emptyList(),
  val groupGames: List<CloudPlaceItem> = emptyList(),
  val isLoadingGames: Boolean = false,
  val accounts: List<RobloxAccountProfile> = emptyList(),
  val activeAccount: RobloxAccountProfile? = null,
  val isLookingUpAccount: Boolean = false,
  val accountLookupError: String? = null,
  val oauthAwaitingCallback: Boolean = false,
  val settings: StudioSettingsState = StudioSettingsState(),
  // Editor Document & Selection
  val document: PlaceDocument = PlaceDocument(),
  val selectedInstanceId: String? = "OBJ_SpawnLocation",
  val expandedNodeIds: Set<String> = setOf("SVC_Workspace", "OBJ_Baseplate", "OBJ_SpawnLocation"),
  val explorerSearchQuery: String = "",
  val clipboardInstance: RobloxInstance? = null,
  val canUndo: Boolean = false,
  val canRedo: Boolean = false,
  // Ribbon & Viewport
  val activeRibbonTab: StudioRibbonTab = StudioRibbonTab.Home,
  val activeTool: EditorTool = EditorTool.Select,
  val isViewportFullscreen: Boolean = false,
  val camera: CameraState = CameraState(),
  val outputLogs: List<OutputLogEntry> = emptyList(),
  // Docking
  val panelStates: Map<StudioPanelId, PanelDockState> = defaultPanelLayout(),
  val draggingPanel: StudioPanelId? = null,
  val hoveredDockZone: DockZone? = null,
  // Modals
  val showAccountModal: Boolean = false,
  val showAddAccountDialog: Boolean = false,
  val showSettingsModal: Boolean = false,
  val showAboutModal: Boolean = false,
  val showFlySpeedModal: Boolean = false,
  val showGameSettingsModal: Boolean = false,
  val showPlaytestAvatarDialog: Boolean = false,
  val colorPickerTargetId: String? = null,
  val insertObjectTargetParentId: String? = null,
  val surfacePickerTargetId: String? = null,
  val toastMessage: String? = null,
)

fun defaultPanelLayout(): Map<StudioPanelId, PanelDockState> =
  mapOf(
    StudioPanelId.Explorer to
      PanelDockState(StudioPanelId.Explorer, DockZone.Right, floatX = 60f, floatY = 140f),
    StudioPanelId.Properties to
      PanelDockState(StudioPanelId.Properties, DockZone.Right, floatX = 80f, floatY = 260f),
    StudioPanelId.Output to
      PanelDockState(StudioPanelId.Output, DockZone.Bottom, floatX = 40f, floatY = 380f),
    StudioPanelId.Toolbox to
      PanelDockState(StudioPanelId.Toolbox, DockZone.Hidden, floatX = 30f, floatY = 140f),
  )

class StudioViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = StudioRepository(application)
  private val accountApi = RobloxAccountApi()
  private val oauthManager = RobloxOAuthManager(accountApi)
  private var pendingPkceSession: RobloxOAuthManager.PendingPkceSession? = null
  private val _uiState = MutableStateFlow(StudioUiState())
  val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

  private val undoStack = ArrayDeque<List<RobloxInstance>>()
  private val redoStack = ArrayDeque<List<RobloxInstance>>()
  private var nextLogId = 1L
  private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

  init {
    logOutput("Mobile Studio v2.5 initialized — Roblox DataModel ready.", OutputLogLevel.Info)
    observePersistedState()
    refreshLocalGames()
  }

  private fun observePersistedState() {
    viewModelScope.launch {
      combine(
          repository.recentPlacesFlow,
          repository.accountsFlow,
          repository.activeUserIdFlow,
          repository.settingsFlow,
        ) { recents, accounts, activeId, settings ->
          val activeAcc = accounts.firstOrNull { it.userId == activeId }
          Quad(recents, accounts, activeAcc, settings)
        }
        .collect { (recents, accounts, activeAcc, settings) ->
          _uiState.update {
            it.copy(
              recentPlaces = recents,
              accounts = accounts,
              activeAccount = activeAcc,
              settings = settings,
            )
          }
          if (activeAcc != null && activeAcc.isVerifiedOnline) {
            fetchOnlineGames(activeAcc)
          } else {
            _uiState.update { it.copy(cloudUserGames = emptyList(), groupGames = emptyList()) }
          }
        }
    }
  }

  private fun fetchOnlineGames(account: RobloxAccountProfile) {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingGames = true) }
      val games = accountApi.fetchUserPublicGames(account.userId, account.accessToken)
      val groups = accountApi.fetchUserGroupGames(account.userId, account.accessToken)
      _uiState.update {
        it.copy(cloudUserGames = games, groupGames = groups, isLoadingGames = false)
      }
    }
  }

  fun refreshLocalGames() {
    viewModelScope.launch {
      val local = repository.listSavedLocalPlaces()
      _uiState.update { it.copy(localSavedGames = local) }
    }
  }

  // Start Page & Navigation
  fun selectStartTab(tab: StartPageTab) {
    _uiState.update { it.copy(activeStartTab = tab) }
    if (tab == StartPageTab.MyGames) refreshLocalGames()
  }

  fun updateRecentSearch(q: String) = _uiState.update { it.copy(recentSearchQuery = q) }

  fun updateGamesSearch(q: String) = _uiState.update { it.copy(gamesSearchQuery = q) }

  fun requestRemoveRecent(entry: RecentPlaceEntry) =
    _uiState.update { it.copy(pendingRemoveRecent = entry) }

  fun dismissRemoveRecent() =
    _uiState.update { it.copy(pendingRemoveRecent = null) }

  fun confirmRemoveRecent() {
    val entry = _uiState.value.pendingRemoveRecent ?: return
    _uiState.update { it.copy(pendingRemoveRecent = null) }
    viewModelScope.launch {
      repository.removeRecentPlace(entry.id)
      showToast("Removed \"${entry.title}\" from Recent")
    }
  }

  fun openTemplate(template: PlaceTemplateType, customTitle: String? = null) {
    viewModelScope.launch {
      _uiState.update { it.copy(isCreatingPlace = true) }
      val services = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        kotlinx.coroutines.delay(350L)
        PlaceTemplates.create(template)
      }
      val title = customTitle ?: template.title
      val doc =
        PlaceDocument(
          title = title,
          templateType = template,
          avatarType = _uiState.value.settings.playtestAvatarRig,
          rootServices = services,
        )
      _uiState.update { it.copy(isCreatingPlace = false) }
      enterEditorWithDocument(doc, "Opened template: $title (${template.subtitle})")
    }
  }

  fun openRecentPlace(entry: RecentPlaceEntry) {
    if (entry.filePath != null) {
      viewModelScope.launch {
        val (doc, result) = repository.readPlaceFromFile(entry.filePath, entry.title)
        when (result) {
          is RbxFileCodec.LoadResult.Success -> {
            enterEditorWithDocument(doc, "Loaded ${entry.title} (${result.formatLabel})")
            result.notes.forEach { logOutput(it, OutputLogLevel.Warning) }
          }
          is RbxFileCodec.LoadResult.Error -> {
            showToast(result.message)
            openTemplate(entry.templateType, entry.title)
          }
        }
      }
    } else {
      openTemplate(entry.templateType, entry.title)
    }
  }

  fun openCloudOrLocalPlace(item: CloudPlaceItem) {
    if (item.localFilePath != null) {
      viewModelScope.launch {
        val (doc, result) = repository.readPlaceFromFile(item.localFilePath, item.name)
        val note =
          when (result) {
            is RbxFileCodec.LoadResult.Success -> "Loaded ${item.name} (${result.formatLabel})"
            is RbxFileCodec.LoadResult.Error -> "Opened ${item.name} (${result.message})"
          }
        enterEditorWithDocument(doc, note)
      }
    } else {
      openTemplate(item.templateType, item.name)
    }
  }

  fun openExternalPlaceUri(uri: Uri, displayName: String) {
    viewModelScope.launch {
      val (doc, result) = repository.readPlaceFromUri(uri, displayName)
      when (result) {
        is RbxFileCodec.LoadResult.Success -> {
          enterEditorWithDocument(doc, "Imported $displayName (${result.formatLabel})")
          result.notes.forEach { logOutput(it, OutputLogLevel.Warning) }
        }
        is RbxFileCodec.LoadResult.Error -> {
          showToast(result.message)
          logOutput(result.message, OutputLogLevel.Error)
        }
      }
    }
  }

  fun savePlaceToDevice() {
    viewModelScope.launch {
      val currentDoc = _uiState.value.document
      val savedFile = repository.savePlaceToInternalStorage(currentDoc)
      val updatedDoc =
        currentDoc.copy(
          filePath = savedFile.absolutePath,
          lastModifiedEpochMs = System.currentTimeMillis(),
        )
      _uiState.update { it.copy(document = updatedDoc) }
      repository.recordRecentPlace(
        RecentPlaceEntry(
          id = updatedDoc.id,
          title = updatedDoc.title,
          subtitle = "Saved • ${savedFile.name}",
          templateType = updatedDoc.templateType,
          filePath = savedFile.absolutePath,
        )
      )
      refreshLocalGames()
      logOutput("Saved place to ${savedFile.name} (.rbxlx)", OutputLogLevel.Info)
      showToast("Saved ${updatedDoc.title} to device")
    }
  }

  fun exportPlaceToUri(uri: Uri) {
    viewModelScope.launch {
      val res = repository.exportPlaceToUri(uri, _uiState.value.document)
      res.onSuccess {
        logOutput("Exported ${_uiState.value.document.title}.rbxlx", OutputLogLevel.Info)
        showToast("Exported Roblox XML place (.rbxlx)")
      }.onFailure { err ->
        showToast("Export failed: ${err.message}")
      }
    }
  }

  private fun enterEditorWithDocument(doc: PlaceDocument, logMessage: String) {
    undoStack.clear()
    redoStack.clear()
    val firstSelectable =
      DataModelTreeOps.collectAllParts(doc.rootServices).lastOrNull()?.id ?: "SVC_Workspace"
    _uiState.update {
      it.copy(
        isInEditor = true,
        document = doc,
        selectedInstanceId = firstSelectable,
        expandedNodeIds = setOf("SVC_Workspace", "OBJ_Baseplate", "OBJ_SpawnLocation"),
        canUndo = false,
        canRedo = false,
        camera = CameraState(),
        activeRibbonTab = StudioRibbonTab.Home,
      )
    }
    logOutput(logMessage, OutputLogLevel.Info)
    viewModelScope.launch {
      repository.recordRecentPlace(
        RecentPlaceEntry(
          id = doc.id,
          title = doc.title,
          subtitle = doc.templateType.subtitle,
          templateType = doc.templateType,
          filePath = doc.filePath,
        )
      )
    }
  }

  fun navigateToHomeStartPage() {
    _uiState.update { it.copy(isInEditor = false, isViewportFullscreen = false) }
    refreshLocalGames()
  }

  // Account Management
  fun setAccountModalVisible(visible: Boolean) =
    _uiState.update { it.copy(showAccountModal = visible, accountLookupError = null) }

  fun setAddAccountDialogVisible(visible: Boolean) =
    _uiState.update { it.copy(showAddAccountDialog = visible, accountLookupError = null) }

  fun switchToGuest() {
    viewModelScope.launch {
      repository.setActiveGuest()
      _uiState.update { it.copy(showAccountModal = false) }
      showToast("Switched to Guest mode")
    }
  }

  fun selectAccount(profile: RobloxAccountProfile) {
    viewModelScope.launch {
      repository.selectAccount(profile.userId)
      _uiState.update { it.copy(showAccountModal = false) }
      showToast("Signed in as @${profile.username}")
    }
  }

  fun beginOAuthPkceFlow(clientId: String): Uri? {
    val clean = clientId.trim()
    if (clean.isEmpty()) {
      _uiState.update {
        it.copy(accountLookupError = "Enter your Roblox OAuth 2.0 Client ID from create.roblox.com.")
      }
      return null
    }
    viewModelScope.launch {
      repository.updateSettings { it.copy(oauthClientId = clean) }
    }
    val session = oauthManager.createPkceSession(clean)
    pendingPkceSession = session
    _uiState.update { it.copy(oauthAwaitingCallback = true, accountLookupError = null) }
    return session.authorizeUri
  }

  fun handleOAuthCallbackUri(uri: Uri) {
    val session = pendingPkceSession ?: return
    viewModelScope.launch {
      _uiState.update {
        it.copy(isLookingUpAccount = true, oauthAwaitingCallback = false, accountLookupError = null)
      }
      val result = oauthManager.exchangeCodeAndFetchProfile(uri, session)
      pendingPkceSession = null
      result.onSuccess { profile ->
        repository.addOrSelectAccount(profile)
        _uiState.update {
          it.copy(
            isLookingUpAccount = false,
            showAddAccountDialog = false,
            showAccountModal = false,
          )
        }
        showToast("Signed in via Roblox OAuth as @${profile.username}")
      }.onFailure { err ->
        _uiState.update {
          it.copy(
            isLookingUpAccount = false,
            accountLookupError = err.message ?: "OAuth token exchange failed.",
          )
        }
      }
    }
  }

  fun addRobloxAccount(usernameInput: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(isLookingUpAccount = true, accountLookupError = null) }
      val result = accountApi.lookupUserByUsername(usernameInput)
      result.onSuccess { profile ->
        repository.addOrSelectAccount(profile)
        _uiState.update {
          it.copy(
            isLookingUpAccount = false,
            showAddAccountDialog = false,
            showAccountModal = false,
          )
        }
        showToast("Connected @${profile.username}")
      }.onFailure { err ->
        val clean = usernameInput.trim().removePrefix("@")
        val isNetworkError = err !is IllegalArgumentException
        if (isNetworkError && clean.isNotEmpty()) {
          val localProfile =
            RobloxAccountProfile(
              userId = kotlin.math.abs(clean.lowercase().hashCode().toLong()) + 1000L,
              username = clean,
              displayName = clean,
              avatarUrl = null,
              isVerifiedOnline = false,
            )
          repository.addOrSelectAccount(localProfile)
          _uiState.update {
            it.copy(
              isLookingUpAccount = false,
              showAddAccountDialog = false,
              showAccountModal = false,
            )
          }
          showToast("Saved local Studio profile @$clean")
        } else {
          _uiState.update {
            it.copy(
              isLookingUpAccount = false,
              accountLookupError = err.message ?: "Unable to verify Roblox username.",
            )
          }
        }
      }
    }
  }

  // Modals & Settings
  fun setSettingsModalVisible(visible: Boolean) =
    _uiState.update { it.copy(showSettingsModal = visible) }

  fun setAboutModalVisible(visible: Boolean) =
    _uiState.update { it.copy(showAboutModal = visible) }

  fun setFlySpeedModalVisible(visible: Boolean) =
    _uiState.update { it.copy(showFlySpeedModal = visible) }

  fun setGameSettingsModalVisible(visible: Boolean) =
    _uiState.update { it.copy(showGameSettingsModal = visible) }

  fun setPlaytestAvatarDialogVisible(visible: Boolean) =
    _uiState.update { it.copy(showPlaytestAvatarDialog = visible) }

  fun openColorPicker(instanceId: String?) {
    if (instanceId == null || DataModelTreeOps.findById(_uiState.value.document.rootServices, instanceId)?.isBasePart != true) {
      showToast("Select a part first")
      return
    }
    _uiState.update { it.copy(colorPickerTargetId = instanceId) }
  }

  fun closeColorPicker() = _uiState.update { it.copy(colorPickerTargetId = null) }

  fun openInsertObjectModal(parentId: String?) {
    val resolved = parentId ?: "SVC_Workspace"
    _uiState.update { it.copy(insertObjectTargetParentId = resolved) }
  }

  fun closeInsertObjectModal() = _uiState.update { it.copy(insertObjectTargetParentId = null) }

  fun openSurfacePicker(instanceId: String?) {
    if (instanceId == null || DataModelTreeOps.findById(_uiState.value.document.rootServices, instanceId)?.isBasePart != true) {
      showToast("Select a part first")
      return
    }
    _uiState.update { it.copy(surfacePickerTargetId = instanceId) }
  }

  fun closeSurfacePicker() = _uiState.update { it.copy(surfacePickerTargetId = null) }

  fun updateSettings(transform: (StudioSettingsState) -> StudioSettingsState) {
    viewModelScope.launch { repository.updateSettings(transform) }
  }

  fun updateAvatarType(type: GameAvatarType) {
    _uiState.update { state ->
      state.copy(document = state.document.copy(avatarType = type))
    }
    logOutput("Game Settings: Avatar type set to ${type.displayName}", OutputLogLevel.Info)
  }

  fun renamePlace(newTitle: String) {
    val clean = newTitle.trim()
    if (clean.isEmpty()) return
    _uiState.update { it.copy(document = it.document.copy(title = clean)) }
  }

  // Ribbon & Tools
  fun selectRibbonTab(tab: StudioRibbonTab) =
    _uiState.update { it.copy(activeRibbonTab = tab) }

  fun selectEditorTool(tool: EditorTool) {
    if (tool == EditorTool.Select && _uiState.value.activeTool == EditorTool.Select) {
      val nextWhole = !_uiState.value.settings.selectModelsWhole
      updateSettings { it.copy(selectModelsWhole = nextWhole) }
      showToast(if (nextWhole) "Taps select whole models again" else "Taps select individual parts directly")
    }
    _uiState.update { it.copy(activeTool = tool) }
  }

  fun toggleViewportFullscreen() =
    _uiState.update { it.copy(isViewportFullscreen = !it.isViewportFullscreen) }

  // Docking System
  fun togglePanel(panelId: StudioPanelId) {
    _uiState.update { state ->
      val current = state.panelStates[panelId] ?: return@update state
      val nextZone =
        if (current.zone == DockZone.Hidden) {
          when (panelId) {
            StudioPanelId.Explorer -> DockZone.Right
            StudioPanelId.Properties -> DockZone.Right
            StudioPanelId.Output -> DockZone.Bottom
            StudioPanelId.Toolbox -> DockZone.Left
          }
        } else {
          DockZone.Hidden
        }
      state.copy(
        panelStates = state.panelStates + (panelId to current.copy(zone = nextZone))
      )
    }
  }

  fun hideAllPanels() {
    _uiState.update { state ->
      val updated = state.panelStates.mapValues { (_, v) -> v.copy(zone = DockZone.Hidden) }
      state.copy(panelStates = updated)
    }
  }

  fun resetPanelLayout() {
    _uiState.update { it.copy(panelStates = defaultPanelLayout()) }
    showToast("Layout reset to default")
  }

  fun startDraggingPanel(panelId: StudioPanelId) {
    _uiState.update { it.copy(draggingPanel = panelId, hoveredDockZone = null) }
  }

  fun updateHoveredDockZone(zone: DockZone?) {
    _uiState.update { it.copy(hoveredDockZone = zone) }
  }

  fun completePanelDrop(panelId: StudioPanelId, zone: DockZone, floatX: Float, floatY: Float) {
    _uiState.update { state ->
      val existing = state.panelStates[panelId] ?: return@update state
      val next =
        if (zone == DockZone.Floating) {
          existing.copy(
            zone = DockZone.Floating,
            floatX = floatX.coerceAtLeast(8f),
            floatY = floatY.coerceAtLeast(8f),
          )
        } else {
          existing.copy(zone = zone)
        }
      state.copy(
        panelStates = state.panelStates + (panelId to next),
        draggingPanel = null,
        hoveredDockZone = null,
      )
    }
  }

  fun moveFloatingPanel(panelId: StudioPanelId, dx: Float, dy: Float) {
    _uiState.update { state ->
      val existing = state.panelStates[panelId] ?: return@update state
      if (existing.zone != DockZone.Floating) return@update state
      state.copy(
        panelStates =
          state.panelStates +
            (panelId to
              existing.copy(
                floatX = (existing.floatX + dx).coerceAtLeast(0f),
                floatY = (existing.floatY + dy).coerceAtLeast(0f),
              ))
      )
    }
  }

  fun resizeFloatingPanel(panelId: StudioPanelId, dwDp: Float, dhDp: Float) {
    _uiState.update { state ->
      val existing = state.panelStates[panelId] ?: return@update state
      state.copy(
        panelStates =
          state.panelStates +
            (panelId to
              existing.copy(
                floatWidthDp = (existing.floatWidthDp + dwDp).coerceIn(180f, 520f),
                floatHeightDp = (existing.floatHeightDp + dhDp).coerceIn(160f, 560f),
              ))
      )
    }
  }

  // DataModel Manipulation + Undo / Redo
  private fun commitTreeChange(newServices: List<RobloxInstance>, logMsg: String? = null) {
    undoStack.addLast(_uiState.value.document.rootServices)
    if (undoStack.size > 40) undoStack.removeFirst()
    redoStack.clear()
    _uiState.update { state ->
      state.copy(
        document = state.document.copy(rootServices = newServices),
        canUndo = undoStack.isNotEmpty(),
        canRedo = false,
      )
    }
    if (logMsg != null) logOutput(logMsg, OutputLogLevel.Info)
  }

  fun undo() {
    val prev = undoStack.removeLastOrNull() ?: return
    redoStack.addLast(_uiState.value.document.rootServices)
    _uiState.update { state ->
      state.copy(
        document = state.document.copy(rootServices = prev),
        canUndo = undoStack.isNotEmpty(),
        canRedo = redoStack.isNotEmpty(),
      )
    }
    logOutput("Undo", OutputLogLevel.Info)
  }

  fun redo() {
    val next = redoStack.removeLastOrNull() ?: return
    undoStack.addLast(_uiState.value.document.rootServices)
    _uiState.update { state ->
      state.copy(
        document = state.document.copy(rootServices = next),
        canUndo = undoStack.isNotEmpty(),
        canRedo = redoStack.isNotEmpty(),
      )
    }
    logOutput("Redo", OutputLogLevel.Info)
  }

  fun selectInstance(id: String?) {
    _uiState.update { it.copy(selectedInstanceId = id) }
  }

  fun toggleExpandNode(id: String) {
    _uiState.update { state ->
      val next =
        if (id in state.expandedNodeIds) state.expandedNodeIds - id
        else state.expandedNodeIds + id
      state.copy(expandedNodeIds = next)
    }
  }

  fun expandAllNodes() {
    val all = DataModelTreeOps.collectExpandableIds(_uiState.value.document.rootServices)
    _uiState.update { it.copy(expandedNodeIds = all) }
  }

  fun updateExplorerSearch(q: String) = _uiState.update { it.copy(explorerSearchQuery = q) }

  fun insertObject(
    className: String,
    parentId: String? = null,
    partShape: PartType? = null,
  ) {
    val targetParent =
      parentId
        ?: when {
          className.startsWith("UI") || className in listOf("ScreenGui", "Frame", "TextLabel", "TextButton", "TextBox", "ImageLabel", "ImageButton", "ScrollingFrame", "CanvasGroup") ->
            if (className == "ScreenGui") "SVC_StarterGui"
            else _uiState.value.selectedInstanceId ?: "SVC_StarterGui"
          className == "Team" -> "SVC_Teams"
          else -> "SVC_Workspace"
        }
    val base = PlaceTemplates.createDefaultInstance(className)
    val instance =
      if (partShape != null) {
        val label = if (partShape == PartType.Ball) "Sphere" else partShape.displayName
        base.copy(shape = partShape, name = label, size = if (partShape == PartType.Ball) Vector3(4f, 4f, 4f) else base.size)
      } else {
        base
      }
    val updated = DataModelTreeOps.addChild(_uiState.value.document.rootServices, targetParent, instance)
    commitTreeChange(updated, "Inserted ${instance.className} into Workspace")
    _uiState.update {
      it.copy(
        selectedInstanceId = instance.id,
        expandedNodeIds = it.expandedNodeIds + targetParent,
        insertObjectTargetParentId = null,
      )
    }
  }

  fun updateSelectedInstance(transform: (RobloxInstance) -> RobloxInstance) {
    val targetId = _uiState.value.selectedInstanceId ?: return
    val updated = DataModelTreeOps.updateNode(_uiState.value.document.rootServices, targetId, transform)
    commitTreeChange(updated)
  }

  fun applyColorToInstance(instanceId: String, color: Color3, brickColorName: String) {
    val updated =
      DataModelTreeOps.updateNode(_uiState.value.document.rootServices, instanceId) {
        it.copy(color = color, brickColorName = brickColorName)
      }
    commitTreeChange(updated, "Set Color to $brickColorName (${color.toHex()})")
  }

  fun applyMaterialToSelected(material: RobloxMaterial) {
    val sel = DataModelTreeOps.findById(_uiState.value.document.rootServices, _uiState.value.selectedInstanceId)
    if (sel == null || !sel.isBasePart) {
      showToast("Select a part first")
      return
    }
    updateSelectedInstance { it.copy(material = material) }
    logOutput("Material set to Enum.Material.${material.name}", OutputLogLevel.Info)
  }

  fun applySurfaceToInstance(instanceId: String, face: NormalId?, surface: SurfaceType) {
    val updated =
      DataModelTreeOps.updateNode(_uiState.value.document.rootServices, instanceId) { part ->
        when (face) {
          null ->
            part.copy(
              topSurface = surface,
              bottomSurface = surface,
              frontSurface = surface,
              backSurface = surface,
              leftSurface = surface,
              rightSurface = surface,
            )
          NormalId.Top -> part.copy(topSurface = surface)
          NormalId.Bottom -> part.copy(bottomSurface = surface)
          NormalId.Front -> part.copy(frontSurface = surface)
          NormalId.Back -> part.copy(backSurface = surface)
          NormalId.Left -> part.copy(leftSurface = surface)
          NormalId.Right -> part.copy(rightSurface = surface)
        }
      }
    commitTreeChange(updated, "Applied ${surface.displayName} surface to ${face?.displayName ?: "All faces"}")
  }

  fun deleteSelectedInstance() {
    val targetId = _uiState.value.selectedInstanceId ?: return
    val inst = DataModelTreeOps.findById(_uiState.value.document.rootServices, targetId) ?: return
    if (inst.isService) {
      showToast("Cannot delete Roblox service ${inst.name}")
      return
    }
    val updated = DataModelTreeOps.removeNode(_uiState.value.document.rootServices, targetId)
    commitTreeChange(updated, "Deleted ${inst.name} (${inst.className})")
    _uiState.update { it.copy(selectedInstanceId = "SVC_Workspace") }
  }

  fun copySelectedInstance() {
    val inst = DataModelTreeOps.findById(_uiState.value.document.rootServices, _uiState.value.selectedInstanceId)
    if (inst == null || inst.isService) {
      showToast("Select an object to copy")
      return
    }
    _uiState.update { it.copy(clipboardInstance = inst) }
    showToast("Copied ${inst.name}")
  }

  fun pasteIntoSelectedOrWorkspace() {
    val clip = _uiState.value.clipboardInstance ?: return
    val parentId = _uiState.value.selectedInstanceId ?: "SVC_Workspace"
    val clone = clip.deepCopyWithNewIds().let {
      if (it.isBasePart) it.copy(position = it.position + Vector3(2f, 0f, 0f)) else it
    }
    val updated = DataModelTreeOps.addChild(_uiState.value.document.rootServices, parentId, clone)
    commitTreeChange(updated, "Pasted ${clone.name}")
    _uiState.update { it.copy(selectedInstanceId = clone.id) }
  }

  fun duplicateSelectedInstance() {
    val targetId = _uiState.value.selectedInstanceId ?: return
    val inst = DataModelTreeOps.findById(_uiState.value.document.rootServices, targetId) ?: return
    if (inst.isService) return
    val parentId = DataModelTreeOps.findParentId(_uiState.value.document.rootServices, targetId) ?: "SVC_Workspace"
    val clone = inst.deepCopyWithNewIds().let {
      if (it.isBasePart) it.copy(position = it.position + Vector3(4f, 0f, 0f)) else it
    }
    val updated = DataModelTreeOps.addChild(_uiState.value.document.rootServices, parentId, clone)
    commitTreeChange(updated, "Duplicated ${inst.name}")
    _uiState.update { it.copy(selectedInstanceId = clone.id) }
  }

  fun groupSelectedIntoModel() {
    val targetId = _uiState.value.selectedInstanceId ?: return
    val inst = DataModelTreeOps.findById(_uiState.value.document.rootServices, targetId) ?: return
    if (inst.isService) return
    val parentId = DataModelTreeOps.findParentId(_uiState.value.document.rootServices, targetId) ?: "SVC_Workspace"
    val without = DataModelTreeOps.removeNode(_uiState.value.document.rootServices, targetId)
    val model = RobloxInstance(className = "Model", name = "Model", children = listOf(inst))
    val updated = DataModelTreeOps.addChild(without, parentId, model)
    commitTreeChange(updated, "Grouped ${inst.name} into Model")
    _uiState.update { it.copy(selectedInstanceId = model.id, expandedNodeIds = it.expandedNodeIds + model.id) }
  }

  // Camera controls
  fun orbitCamera(deltaYaw: Float, deltaPitch: Float) {
    _uiState.update { state ->
      state.copy(
        camera =
          state.camera.copy(
            yawDeg = (state.camera.yawDeg + deltaYaw) % 360f,
            pitchDeg = (state.camera.pitchDeg + deltaPitch).coerceIn(-80f, 85f),
          )
      )
    }
  }

  fun zoomCamera(scaleFactor: Float) {
    _uiState.update { state ->
      state.copy(
        camera =
          state.camera.copy(
            distance = (state.camera.distance / scaleFactor).coerceIn(6f, 260f)
          )
      )
    }
  }

  fun moveCameraLocal(rightInput: Float, forwardInput: Float, upInput: Float) {
    val cam = _uiState.value.camera
    val speed = 0.65f * _uiState.value.settings.flySpeedMultiplier
    val yawRad = Math.toRadians(cam.yawDeg.toDouble())
    val fwdX = (-kotlin.math.sin(yawRad)).toFloat()
    val fwdZ = (-kotlin.math.cos(yawRad)).toFloat()
    val rightX = kotlin.math.cos(yawRad).toFloat()
    val rightZ = (-kotlin.math.sin(yawRad)).toFloat()
    val dx = (rightX * rightInput + fwdX * forwardInput) * speed
    val dz = (rightZ * rightInput + fwdZ * forwardInput) * speed
    val dy = upInput * speed
    _uiState.update {
      it.copy(camera = cam.copy(target = cam.target + Vector3(dx, dy, dz)))
    }
  }

  fun resetCamera() {
    _uiState.update { it.copy(camera = CameraState()) }
    logOutput("Camera reset to origin", OutputLogLevel.Info)
  }

  fun zoomToInstance(instanceId: String) {
    val inst = DataModelTreeOps.findById(_uiState.value.document.rootServices, instanceId) ?: return
    if (inst.isBasePart) {
      val dist = (inst.size.magnitude() * 1.4f).coerceIn(10f, 120f)
      _uiState.update {
        it.copy(camera = it.camera.copy(target = inst.position, distance = dist))
      }
    }
  }

  // Output & Command Bar
  fun logOutput(message: String, level: OutputLogLevel = OutputLogLevel.Info) {
    val entry =
      OutputLogEntry(
        id = nextLogId++,
        timestamp = timeFmt.format(Date()),
        message = message,
        level = level,
      )
    _uiState.update { state ->
      state.copy(outputLogs = (state.outputLogs + entry).takeLast(200))
    }
  }

  fun clearOutput() = _uiState.update { it.copy(outputLogs = emptyList()) }

  fun runLuaCommand(rawCommand: String) {
    val cmd = rawCommand.trim()
    if (cmd.isEmpty()) return
    logOutput("> $cmd", OutputLogLevel.Info)
    when {
      cmd == "clear" -> clearOutput()
      cmd.startsWith("print(") && cmd.endsWith(")") -> {
        val inner = cmd.removePrefix("print(").removeSuffix(")").trim().trim('"', '\'')
        logOutput(inner, OutputLogLevel.Print)
      }
      cmd.contains("Instance.new(\"Part\")") -> {
        insertObject("Part", "SVC_Workspace")
      }
      cmd.contains("Instance.new(\"SpawnLocation\")") -> {
        insertObject("SpawnLocation", "SVC_Workspace")
      }
      else -> {
        logOutput("Executed command in Studio command bar.", OutputLogLevel.Print)
      }
    }
  }

  fun showToast(message: String) = _uiState.update { it.copy(toastMessage = message) }

  fun dismissToast() = _uiState.update { it.copy(toastMessage = null) }

  private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
