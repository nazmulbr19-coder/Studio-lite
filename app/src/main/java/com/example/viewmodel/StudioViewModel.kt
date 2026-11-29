package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BubbleChatEntry
import com.example.data.CloudPlaceItem
import com.example.data.DockLayoutMetrics
import com.example.data.DockZone
import com.example.data.InGameChatMessage
import com.example.data.InstalledPlugin
import com.example.data.OutputLogEntry
import com.example.data.OutputLogFilter
import com.example.data.PanelDockState
import com.example.data.PlaceVersionEntry
import com.example.data.PlaytestMenuTab
import com.example.data.PlaytestRuntimeStats
import com.example.data.PluginDockWidgetUiState
import com.example.data.RecentPlaceEntry
import com.example.data.RobloxAccountApi
import com.example.data.RobloxAccountProfile
import com.example.data.RobloxAvatarAppearance
import com.example.data.RobloxOAuthManager
import com.example.data.RobloxToolboxApi
import com.example.data.StartPageTab
import com.example.data.StudioPanelId
import com.example.data.StudioRepository
import com.example.data.StudioSettingsState
import com.example.data.ToolboxCatalogItem
import com.example.data.ToolboxCategory
import com.example.data.ToolboxPriceFilter
import com.example.data.ToolboxTab
import com.example.engine.BrickColor
import com.example.engine.Color3
import com.example.engine.CsgGeometryOps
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
import com.example.engine.luau.LuauEngineHost
import com.example.engine.luau.PluginDockWidgetRuntime
import com.example.engine.luau.PluginToolbarButtonRuntime
import com.example.engine.luau.RobloxLuauEngine
import com.example.engine.playtest.CharacterAnimState
import com.example.engine.playtest.CharacterRuntimeState
import com.example.engine.playtest.PlaytestPhysicsController
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class CameraState(
  val target: Vector3 = Vector3(0f, 1.5f, 0f),
  val yawDeg: Float = 38f,
  val pitchDeg: Float = 26f,
  val distance: Float = 34f,
  val shoulderOffset: Vector3 = Vector3.Zero,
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
  // Editor Document & SelectionService
  val document: PlaceDocument = PlaceDocument(),
  val selectedInstanceId: String? = "OBJ_SpawnLocation",
  val selectedInstanceIds: Set<String> = setOf("OBJ_SpawnLocation"),
  val isMultiSelectMode: Boolean = false,
  val expandedNodeIds: Set<String> = setOf("SVC_Workspace", "OBJ_Baseplate", "OBJ_SpawnLocation"),
  val explorerSearchQuery: String = "",
  val propertiesSearchQuery: String = "",
  val clipboardInstances: List<RobloxInstance> = emptyList(),
  val canUndo: Boolean = false,
  val canRedo: Boolean = false,
  // Ribbon & Viewport
  val activeRibbonTab: StudioRibbonTab = StudioRibbonTab.Home,
  val activeTool: EditorTool = EditorTool.Select,
  val isViewportFullscreen: Boolean = false,
  val isPlaytesting: Boolean = false,
  val isShiftLockActive: Boolean = false,
  val isEscapeMenuOpen: Boolean = false,
  val activeEscapeMenuTab: PlaytestMenuTab = PlaytestMenuTab.People,
  val isPlayerListVisible: Boolean = true,
  val isChatOpen: Boolean = false,
  val chatMessages: List<InGameChatMessage> = emptyList(),
  val activeBubbleChat: BubbleChatEntry? = null,
  val playtestCharacterModelId: String? = null,
  val playtestLocalPlayerId: String? = null,
  val playtestStats: PlaytestRuntimeStats = PlaytestRuntimeStats(),
  val camera: CameraState = CameraState(),
  val outputLogs: List<OutputLogEntry> = emptyList(),
  val outputFilter: OutputLogFilter = OutputLogFilter.All,
  val commandHistory: List<String> = emptyList(),
  val commandBarFocusTick: Int = 0,
  val editingScriptId: String? = null,
  // Docking
  val panelStates: Map<StudioPanelId, PanelDockState> = defaultPanelLayout(),
  val dockMetrics: DockLayoutMetrics = DockLayoutMetrics(),
  val draggingPanel: StudioPanelId? = null,
  val hoveredDockZone: DockZone? = null,
  // Plugins, Versions & Toolbox / Creator Store
  val installedPlugins: List<InstalledPlugin> = emptyList(),
  val pluginToolbarButtons: List<PluginToolbarButtonRuntime> = emptyList(),
  val pluginDockWidgets: List<PluginDockWidgetUiState> = emptyList(),
  val placeVersions: List<PlaceVersionEntry> = emptyList(),
  val toolboxUserModels: List<RobloxInstance> = emptyList(),
  val toolboxTab: ToolboxTab = ToolboxTab.CreatorStore,
  val toolboxCategory: ToolboxCategory = ToolboxCategory.Models,
  val toolboxPriceFilter: ToolboxPriceFilter = ToolboxPriceFilter.Any,
  val toolboxSearchQuery: String = "",
  val toolboxCatalogItems: List<ToolboxCatalogItem> = emptyList(),
  val isLoadingToolboxCatalog: Boolean = false,
  val toolboxStatusMessage: String? = null,
  val toolboxStatusIsError: Boolean = false,
  // Modals
  val showAccountModal: Boolean = false,
  val showAddAccountDialog: Boolean = false,
  val showSettingsModal: Boolean = false,
  val showAboutModal: Boolean = false,
  val showFlySpeedModal: Boolean = false,
  val showGameSettingsModal: Boolean = false,
  val showPlaytestAvatarDialog: Boolean = false,
  val showOpenFromRobloxDialog: Boolean = false,
  val showPublishDialog: Boolean = false,
  val publishAsMode: Boolean = false,
  val showVersionHistoryDialog: Boolean = false,
  val showPluginManagerDialog: Boolean = false,
  val showInstallPluginRobloxDialog: Boolean = false,
  val showRigBuilderDialog: Boolean = false,
  val showAnimationEditorDialog: Boolean = false,
  val showAccessoryFittingDialog: Boolean = false,
  val renameTargetId: String? = null,
  val colorPickerTargetId: String? = null,
  val showMaterialPicker: Boolean = false,
  val insertObjectTargetParentId: String? = null,
  val surfacePickerTargetId: String? = null,
  val loadingMessage: String? = null,
  val isDirty: Boolean = false,
  val pendingUnsavedAction: String? = null,
  val showSaveFormatDialog: Boolean = false,
  val saveFormatIsSelection: Boolean = false,
  val toastMessage: String? = null,
)

fun defaultPanelLayout(): Map<StudioPanelId, PanelDockState> =
  mapOf(
    StudioPanelId.Explorer to
      PanelDockState(StudioPanelId.Explorer, DockZone.Right, lastDockedZone = DockZone.Right, floatX = 60f, floatY = 140f),
    StudioPanelId.Properties to
      PanelDockState(StudioPanelId.Properties, DockZone.Right, lastDockedZone = DockZone.Right, floatX = 80f, floatY = 260f),
    StudioPanelId.Output to
      PanelDockState(StudioPanelId.Output, DockZone.Bottom, lastDockedZone = DockZone.Bottom, floatX = 40f, floatY = 380f),
    StudioPanelId.Toolbox to
      PanelDockState(StudioPanelId.Toolbox, DockZone.Hidden, lastDockedZone = DockZone.Left, floatX = 30f, floatY = 140f),
  )

class StudioViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = StudioRepository(application)
  private val accountApi = RobloxAccountApi()
  private val toolboxApi = RobloxToolboxApi()
  private val oauthManager = RobloxOAuthManager(accountApi)
  private var pendingPkceSession: RobloxOAuthManager.PendingPkceSession? = null
  private val _uiState = MutableStateFlow(StudioUiState())
  val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

  private val undoStack = ArrayDeque<List<RobloxInstance>>()
  private val redoStack = ArrayDeque<List<RobloxInstance>>()
  private var prePlaySnapshot: List<RobloxInstance>? = null
  private var prePlaySelectionId: String? = null
  private var prePlayCamera: CameraState? = null
  private var preGizmoSnapshot: List<RobloxInstance>? = null
  private var preLuauWaypointSnapshot: List<RobloxInstance>? = null
  private var nextLogId = 1L
  private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

  // Phase 9 Playtest Runtime state
  private val avatarAppearanceCache = mutableMapOf<Long, RobloxAvatarAppearance>()
  private var playtestLoopJob: Job? = null
  private var characterRuntimeState: CharacterRuntimeState? = null
  @Volatile private var playMoveRight: Float = 0f
  @Volatile private var playMoveForward: Float = 0f
  @Volatile private var playJumpQueued: Boolean = false
  private var nextChatMsgId = 1L
  private var nextBubbleId = 1L
  private var isStartingPlaytest = false

  private val luauEngine: RobloxLuauEngine =
    RobloxLuauEngine(
      host =
        object : LuauEngineHost {
          override fun getServices(): List<RobloxInstance> = _uiState.value.document.rootServices

          override fun commitServices(newServices: List<RobloxInstance>) {
            _uiState.update { state ->
              state.copy(
                document = state.document.copy(rootServices = newServices),
                isDirty = if (state.isPlaytesting) state.isDirty else true,
              )
            }
          }

          override fun getSelectedIds(): Set<String> = _uiState.value.selectedInstanceIds

          override fun setSelectedIds(ids: Set<String>) {
            _uiState.update { state ->
              state.copy(
                selectedInstanceIds = ids,
                selectedInstanceId = ids.firstOrNull(),
              )
            }
          }

          override fun isPlaytesting(): Boolean = _uiState.value.isPlaytesting

          override fun onSetWaypoint(name: String) {
            if (_uiState.value.isPlaytesting) return
            val current = _uiState.value.document.rootServices
            val before = preLuauWaypointSnapshot
            if (before != null && before != current) {
              undoStack.addLast(before)
              if (undoStack.size > 40) undoStack.removeFirst()
              redoStack.clear()
              _uiState.update {
                it.copy(
                  isDirty = true,
                  canUndo = undoStack.isNotEmpty(),
                  canRedo = false,
                )
              }
            }
            preLuauWaypointSnapshot = current
            logOutput("ChangeHistoryService: Waypoint \"$name\"", OutputLogLevel.Info)
          }

          override fun onLog(message: String, level: OutputLogLevel) {
            logOutput(message, level)
          }

          override fun onClearOutput() {
            clearOutput()
          }

          override fun onUpsertToolbarButton(button: PluginToolbarButtonRuntime) {
            _uiState.update { state ->
              val remaining =
                state.pluginToolbarButtons.filterNot {
                  it.pluginId == button.pluginId && it.buttonId == button.buttonId
                }
              state.copy(pluginToolbarButtons = remaining + button)
            }
          }

          override fun onUpsertDockWidget(widget: PluginDockWidgetRuntime) {
            _uiState.update { state ->
              val existing = state.pluginDockWidgets.firstOrNull { it.widgetId == widget.widgetId }
              val nextUi =
                if (existing != null) {
                  existing.copy(
                    title = widget.title,
                    enabled = widget.enabled,
                    rootInstance = widget.rootInstance,
                  )
                } else {
                  val idx = state.pluginDockWidgets.size
                  PluginDockWidgetUiState(
                    widgetId = widget.widgetId,
                    pluginId = widget.pluginId,
                    pluginName = widget.pluginName,
                    title = widget.title,
                    enabled = widget.enabled,
                    rootInstance = widget.rootInstance,
                    floatX = 56f + (idx * 24f),
                    floatY = 72f + (idx * 24f),
                    floatWidthDp = widget.floatWidthDp,
                    floatHeightDp = widget.floatHeightDp,
                  )
                }
              val remaining = state.pluginDockWidgets.filterNot { it.widgetId == widget.widgetId }
              state.copy(pluginDockWidgets = remaining + nextUi)
            }
          }
        },
      coroutineScope = viewModelScope,
    )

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
        _uiState.update { it.copy(loadingMessage = "Loading ${entry.title}...") }
        val (doc, result) = repository.readPlaceFromFile(entry.filePath, entry.title)
        _uiState.update { it.copy(loadingMessage = null) }
        when (result) {
          is RbxFileCodec.LoadResult.Success -> {
            enterEditorWithDocument(doc, "Loaded ${entry.title} (${result.formatLabel})")
            result.notes.forEach { logOutput(it, OutputLogLevel.Warning) }
          }
          is RbxFileCodec.LoadResult.Error -> {
            logOutput("Failed to open recent place ${entry.title}: ${result.message}", OutputLogLevel.Error)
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
        _uiState.update { it.copy(loadingMessage = "Loading ${item.name}...") }
        val (doc, result) = repository.readPlaceFromFile(item.localFilePath, item.name)
        _uiState.update { it.copy(loadingMessage = null) }
        val linked =
          doc.copy(
            universeId = item.universeId ?: doc.universeId,
            placeId = item.rootPlaceId ?: doc.placeId,
          )
        val note =
          when (result) {
            is RbxFileCodec.LoadResult.Success -> "Loaded ${item.name} (${result.formatLabel})"
            is RbxFileCodec.LoadResult.Error -> "Opened ${item.name} (${result.message})"
          }
        enterEditorWithDocument(linked, note)
      }
      return
    }

    val placeId = item.rootPlaceId
    if (placeId == null || placeId <= 0L) {
      openTemplate(item.templateType, item.name)
      return
    }

    viewModelScope.launch {
      _uiState.update { it.copy(loadingMessage = "Downloading ${item.name} from Roblox...") }
      val account = _uiState.value.activeAccount
      val apiKey = _uiState.value.settings.openCloudApiKey.ifBlank { null }
      val resolvedAvatar =
        item.universeId?.let { accountApi.fetchUniverseAvatarType(it, account?.accessToken) }
          ?: item.avatarType
      val downloadRes =
        accountApi.downloadPlaceBytes(
          placeId = placeId,
          versionNumber = null,
          accessToken = account?.accessToken,
          openCloudKey = apiKey,
        )
      downloadRes
        .onSuccess { bytes ->
          val (doc, loadRes) =
            repository.readPlaceFromBytes(
              bytes = bytes,
              title = item.name,
              universeId = item.universeId,
              placeId = placeId,
              avatarType = resolvedAvatar,
            )
          _uiState.update { it.copy(loadingMessage = null) }
          when (loadRes) {
            is RbxFileCodec.LoadResult.Success -> {
              enterEditorWithDocument(doc, "Downloaded ${item.name} (${loadRes.formatLabel})")
              loadRes.notes.forEach { logOutput(it, OutputLogLevel.Warning) }
            }
            is RbxFileCodec.LoadResult.Error -> {
              logOutput(loadRes.message, OutputLogLevel.Warning)
              showToast("Downloaded bytes could not be parsed — opened editable workspace")
              enterEditorWithDocument(doc, "Opened cloud-linked workspace for ${item.name}")
            }
          }
        }
        .onFailure { err ->
          val services =
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
              PlaceTemplates.create(item.templateType)
            }
          val fallbackDoc =
            PlaceDocument(
              title = item.name,
              templateType = item.templateType,
              avatarType = resolvedAvatar,
              universeId = item.universeId,
              placeId = placeId,
              rootServices = services,
            )
          _uiState.update { it.copy(loadingMessage = null) }
          logOutput(err.message ?: "Unable to download place $placeId", OutputLogLevel.Warning)
          showToast("Place is private/protected — opened linked workspace for ${item.name}")
          enterEditorWithDocument(
            fallbackDoc,
            "Linked ${item.name} (Universe=${item.universeId ?: "?"}, Place=$placeId, Avatar=${resolvedAvatar.displayName})",
          )
        }
    }
  }

  fun openExternalPlaceUri(uri: Uri, displayName: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(loadingMessage = "Loading $displayName...") }
      val (doc, result) = repository.readPlaceFromUri(uri, displayName)
      _uiState.update { it.copy(loadingMessage = null) }
      when (result) {
        is RbxFileCodec.LoadResult.Success -> {
          if (result.isModelFile && _uiState.value.isInEditor) {
            val state = _uiState.value
            val root = state.document.rootServices
            val targetParent = state.selectedInstanceId ?: "SVC_Workspace"
            val modelRoots =
              result.rawRoots
                .filter { !it.isService && it.className != "Camera" && it.className != "Terrain" }
                .ifEmpty { result.rawRoots }
            val updatedTree = DataModelTreeOps.addChildren(root, targetParent, modelRoots)
            commitTreeChange(
              updatedTree,
              "Inserted $displayName (${result.formatLabel}, ${result.instanceCount} instances)",
            )
            _uiState.update {
              it.copy(
                selectedInstanceId = modelRoots.firstOrNull()?.id ?: targetParent,
                selectedInstanceIds = modelRoots.map { m -> m.id }.toSet(),
                expandedNodeIds = it.expandedNodeIds + targetParent,
              )
            }
            showToast("Inserted $displayName")
          } else {
            enterEditorWithDocument(
              doc,
              "Loaded $displayName (${result.formatLabel}, ${result.instanceCount} instances)",
            )
          }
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
      val state = _uiState.value
      val currentDoc = state.document
      val savedFile = repository.savePlaceToInternalStorage(currentDoc)
      val updatedDoc =
        currentDoc.copy(
          filePath = savedFile.absolutePath,
          lastModifiedEpochMs = System.currentTimeMillis(),
        )
      _uiState.update { it.copy(document = updatedDoc, isDirty = false) }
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
      val extLabel = if (savedFile.extension.equals("rbxl", true)) ".rbxl" else ".rbxlx"
      logOutput("Saved place to ${savedFile.name} ($extLabel)", OutputLogLevel.Info)

      val uId = updatedDoc.universeId
      val pId = updatedDoc.placeId
      val account = state.activeAccount
      val apiKey = state.settings.openCloudApiKey.ifBlank { null }
      if (uId != null && pId != null && (account?.isOAuthAuthenticated == true || apiKey != null)) {
        val rbxlBytes = RbxFileCodec.serializePlaceToBinary(updatedDoc)
        val uploadRes =
          accountApi.uploadPlaceVersion(
            universeId = uId,
            placeId = pId,
            versionType = "Saved",
            rbxlBytes = rbxlBytes,
            accessToken = account?.accessToken,
            openCloudKey = apiKey,
          )
        uploadRes.onSuccess { ver ->
          logOutput("Open Cloud Saved Place $pId as Version $ver", OutputLogLevel.Print)
          showToast("Saved locally & to Roblox (v$ver)")
        }.onFailure { err ->
          logOutput("Saved locally; cloud save skipped: ${err.message}", OutputLogLevel.Warning)
          showToast("Saved ${updatedDoc.title} locally")
        }
      } else {
        showToast("Saved ${updatedDoc.title} to device")
      }
    }
  }

  fun openSaveFormatDialog(isSelection: Boolean) {
    if (isSelection) {
      val sel = DataModelTreeOps.findById(_uiState.value.document.rootServices, _uiState.value.selectedInstanceId)
      if (sel == null || sel.isService) {
        showToast("Select a non-service object to export")
        return
      }
    }
    _uiState.update { it.copy(showSaveFormatDialog = true, saveFormatIsSelection = isSelection) }
  }

  fun dismissSaveFormatDialog() =
    _uiState.update { it.copy(showSaveFormatDialog = false) }

  fun exportPlaceToUri(uri: Uri, exportBinary: Boolean) {
    viewModelScope.launch {
      _uiState.update { it.copy(loadingMessage = "Exporting ${_uiState.value.document.title}...") }
      val res = repository.exportPlaceToUri(uri, _uiState.value.document, exportBinary)
      _uiState.update { it.copy(loadingMessage = null) }
      res.onSuccess { ext ->
        _uiState.update { it.copy(isDirty = false) }
        logOutput("Exported ${_uiState.value.document.title}$ext", OutputLogLevel.Info)
        showToast("Exported Roblox place ($ext)")
      }.onFailure { err ->
        showToast("Export failed: ${err.message}")
      }
    }
  }

  private fun enterEditorWithDocument(doc: PlaceDocument, logMessage: String) {
    if (_uiState.value.isPlaytesting) {
      stopPlaytest()
    }
    playtestLoopJob?.cancel()
    playtestLoopJob = null
    characterRuntimeState = null
    luauEngine.resetPlaytestRuntime()
    prePlaySnapshot = null
    prePlaySelectionId = null
    prePlayCamera = null
    preGizmoSnapshot = null
    preLuauWaypointSnapshot = null
    undoStack.clear()
    redoStack.clear()
    val firstSelectable =
      DataModelTreeOps.collectAllParts(doc.rootServices).lastOrNull()?.id ?: "SVC_Workspace"
    _uiState.update {
      it.copy(
        isInEditor = true,
        isPlaytesting = false,
        isDirty = false,
        pendingUnsavedAction = null,
        loadingMessage = null,
        editingScriptId = null,
        renameTargetId = null,
        colorPickerTargetId = null,
        showMaterialPicker = false,
        insertObjectTargetParentId = null,
        surfacePickerTargetId = null,
        showGameSettingsModal = false,
        showRigBuilderDialog = false,
        showVersionHistoryDialog = false,
        showPublishDialog = false,
        showOpenFromRobloxDialog = false,
        document = doc,
        selectedInstanceId = firstSelectable,
        selectedInstanceIds = setOf(firstSelectable),
        isMultiSelectMode = false,
        expandedNodeIds = setOf("SVC_Workspace", "OBJ_Baseplate", "OBJ_SpawnLocation"),
        canUndo = false,
        canRedo = false,
        camera = CameraState(),
        activeRibbonTab = StudioRibbonTab.Home,
        placeVersions =
          listOf(
            PlaceVersionEntry(
              versionNumber = 1,
              timestampLabel = timeFmt.format(Date()),
              note = "Opened ${doc.title}",
              snapshot = doc.rootServices,
            )
          ),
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

  fun requestNavigateHome() {
    val state = _uiState.value
    if (state.isInEditor && state.isDirty) {
      _uiState.update { it.copy(pendingUnsavedAction = "HOME") }
    } else {
      navigateToHomeStartPage()
    }
  }

  fun requestNewPlace() {
    val state = _uiState.value
    if (state.isInEditor && state.isDirty) {
      _uiState.update { it.copy(pendingUnsavedAction = "NEW_PLACE") }
    } else {
      openTemplate(PlaceTemplateType.Baseplate)
    }
  }

  fun dismissUnsavedAction() =
    _uiState.update { it.copy(pendingUnsavedAction = null) }

  fun discardUnsavedAction() {
    val action = _uiState.value.pendingUnsavedAction
    _uiState.update { it.copy(pendingUnsavedAction = null, isDirty = false) }
    when (action) {
      "HOME" -> navigateToHomeStartPage()
      "NEW_PLACE" -> openTemplate(PlaceTemplateType.Baseplate)
    }
  }

  fun confirmSaveBeforeUnsavedAction() {
    val action = _uiState.value.pendingUnsavedAction ?: return
    _uiState.update { it.copy(pendingUnsavedAction = null) }
    viewModelScope.launch {
      val currentDoc = _uiState.value.document
      val savedFile = repository.savePlaceToInternalStorage(currentDoc)
      val updatedDoc =
        currentDoc.copy(
          filePath = savedFile.absolutePath,
          lastModifiedEpochMs = System.currentTimeMillis(),
        )
      _uiState.update { it.copy(document = updatedDoc, isDirty = false) }
      repository.recordRecentPlace(
        RecentPlaceEntry(
          id = updatedDoc.id,
          title = updatedDoc.title,
          subtitle = "Saved • ${savedFile.name}",
          templateType = updatedDoc.templateType,
          filePath = savedFile.absolutePath,
        )
      )
      when (action) {
        "HOME" -> navigateToHomeStartPage()
        "NEW_PLACE" -> openTemplate(PlaceTemplateType.Baseplate)
      }
    }
  }

  fun navigateToHomeStartPage() {
    if (_uiState.value.isPlaytesting) stopPlaytest()
    playtestLoopJob?.cancel()
    playtestLoopJob = null
    luauEngine.resetPlaytestRuntime()
    preGizmoSnapshot = null
    preLuauWaypointSnapshot = null
    _uiState.update {
      it.copy(
        isInEditor = false,
        isViewportFullscreen = false,
        pendingUnsavedAction = null,
        editingScriptId = null,
        isDirty = false,
      )
    }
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

  fun setOpenFromRobloxDialogVisible(visible: Boolean) =
    _uiState.update { it.copy(showOpenFromRobloxDialog = visible) }

  fun openPublishDialog(publishAs: Boolean) =
    _uiState.update { it.copy(showPublishDialog = true, publishAsMode = publishAs) }

  fun closePublishDialog() =
    _uiState.update { it.copy(showPublishDialog = false) }

  fun setVersionHistoryDialogVisible(visible: Boolean) =
    _uiState.update { it.copy(showVersionHistoryDialog = visible) }

  fun setPluginManagerDialogVisible(visible: Boolean) =
    _uiState.update { it.copy(showPluginManagerDialog = visible) }

  fun setInstallPluginRobloxDialogVisible(visible: Boolean) =
    _uiState.update { it.copy(showInstallPluginRobloxDialog = visible) }

  fun setRigBuilderDialogVisible(visible: Boolean) =
    _uiState.update { it.copy(showRigBuilderDialog = visible) }

  fun setAnimationEditorDialogVisible(visible: Boolean) =
    _uiState.update { it.copy(showAnimationEditorDialog = visible) }

  fun setAccessoryFittingDialogVisible(visible: Boolean) =
    _uiState.update { it.copy(showAccessoryFittingDialog = visible) }

  fun openColorPicker(instanceId: String?) {
    val root = _uiState.value.document.rootServices
    val candidateIds = _uiState.value.selectedInstanceIds + listOfNotNull(instanceId)
    val partTarget =
      candidateIds
        .mapNotNull { DataModelTreeOps.findById(root, it) }
        .firstOrNull { it.isBasePart }
    if (partTarget == null) {
      showToast("Select a part first")
      return
    }
    _uiState.update { it.copy(colorPickerTargetId = partTarget.id) }
  }

  fun closeColorPicker() = _uiState.update { it.copy(colorPickerTargetId = null) }

  fun openMaterialPicker() {
    val root = _uiState.value.document.rootServices
    val candidateIds = _uiState.value.selectedInstanceIds + listOfNotNull(_uiState.value.selectedInstanceId)
    val hasPart = candidateIds.any { DataModelTreeOps.findById(root, it)?.isBasePart == true }
    if (!hasPart) {
      showToast("Select a part first")
      return
    }
    _uiState.update { it.copy(showMaterialPicker = true) }
  }

  fun closeMaterialPicker() = _uiState.update { it.copy(showMaterialPicker = false) }

  fun openInsertObjectModal(parentId: String?) {
    val resolved = parentId ?: "SVC_Workspace"
    _uiState.update { it.copy(insertObjectTargetParentId = resolved) }
  }

  fun closeInsertObjectModal() = _uiState.update { it.copy(insertObjectTargetParentId = null) }

  fun openSurfacePicker(instanceId: String?) {
    val root = _uiState.value.document.rootServices
    val candidateIds = _uiState.value.selectedInstanceIds + listOfNotNull(instanceId)
    val partTarget =
      candidateIds
        .mapNotNull { DataModelTreeOps.findById(root, it) }
        .firstOrNull { it.isBasePart }
    if (partTarget == null) {
      showToast("Select a part first")
      return
    }
    _uiState.update { it.copy(surfacePickerTargetId = partTarget.id) }
  }

  fun closeSurfacePicker() = _uiState.update { it.copy(surfacePickerTargetId = null) }

  fun updateSettings(transform: (StudioSettingsState) -> StudioSettingsState) {
    viewModelScope.launch { repository.updateSettings(transform) }
    val nextSettings = transform(_uiState.value.settings)
    if (_uiState.value.isPlaytesting && !nextSettings.shiftLockEnabled && _uiState.value.isShiftLockActive) {
      _uiState.update {
        it.copy(
          isShiftLockActive = false,
          camera = it.camera.copy(shoulderOffset = Vector3.Zero),
        )
      }
    }
  }

  fun updateAvatarType(type: GameAvatarType) {
    _uiState.update { state ->
      state.copy(
        document = state.document.copy(avatarType = type),
        settings = state.settings.copy(playtestAvatarRig = type),
        isDirty = true,
      )
    }
    viewModelScope.launch { repository.updateSettings { it.copy(playtestAvatarRig = type) } }
    logOutput("Game Settings: Avatar type set to ${type.displayName}", OutputLogLevel.Info)
  }

  fun renamePlace(newTitle: String) {
    val clean = newTitle.trim()
    if (clean.isEmpty()) return
    _uiState.update { it.copy(document = it.document.copy(title = clean), isDirty = true) }
  }

  fun updateGameSettings(
    title: String,
    avatarType: GameAvatarType,
    gravity: Float,
    walkSpeed: Float,
    jumpPower: Float,
  ) {
    val cleanTitle = title.trim().ifEmpty { _uiState.value.document.title }
    var services = _uiState.value.document.rootServices
    val ws = DataModelTreeOps.findService(services, "Workspace")
    if (ws != null) {
      services =
        DataModelTreeOps.updateNode(services, ws.id) { node ->
          node.copy(attributes = node.attributes + ("Gravity" to gravity.toString()))
        }
    }
    val sp = DataModelTreeOps.findService(services, "StarterPlayer")
    if (sp != null) {
      services =
        DataModelTreeOps.updateNode(services, sp.id) { node ->
          node.copy(
            attributes =
              node.attributes +
                mapOf(
                  "CharacterWalkSpeed" to walkSpeed.toString(),
                  "CharacterJumpPower" to jumpPower.toString(),
                )
          )
        }
    }
    _uiState.update { state ->
      state.copy(
        isDirty = true,
        settings = state.settings.copy(playtestAvatarRig = avatarType),
        document =
          state.document.copy(
            title = cleanTitle,
            avatarType = avatarType,
            gravity = gravity,
            walkSpeed = walkSpeed,
            jumpPower = jumpPower,
            rootServices = services,
          ),
      )
    }
    viewModelScope.launch { repository.updateSettings { it.copy(playtestAvatarRig = avatarType) } }
    logOutput(
      "Game Settings updated: \"$cleanTitle\", Avatar=${avatarType.displayName}, Gravity=$gravity, WalkSpeed=$walkSpeed, JumpPower=$jumpPower",
      OutputLogLevel.Info,
    )
    showToast("Saved Game Settings")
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
    var openedToolboxCreatorStore = false
    _uiState.update { state ->
      val current = state.panelStates[panelId] ?: return@update state
      val nextZone =
        if (current.zone == DockZone.Hidden) {
          if (panelId == StudioPanelId.Toolbox &&
            state.toolboxTab == ToolboxTab.CreatorStore &&
            state.toolboxCatalogItems.isEmpty() &&
            !state.isLoadingToolboxCatalog
          ) {
            openedToolboxCreatorStore = true
          }
          current.lastDockedZone.takeIf { it != DockZone.Hidden && it != DockZone.Floating }
            ?: when (panelId) {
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
    if (openedToolboxCreatorStore) searchCreatorStore()
  }

  fun togglePanelFloatDock(panelId: StudioPanelId) {
    _uiState.update { state ->
      val current = state.panelStates[panelId] ?: return@update state
      val next =
        if (current.zone == DockZone.Floating) {
          val restore =
            current.lastDockedZone.takeIf { it != DockZone.Floating && it != DockZone.Hidden }
              ?: DockZone.Right
          current.copy(zone = restore)
        } else {
          val remembered =
            if (current.zone != DockZone.Hidden) current.zone else current.lastDockedZone
          current.copy(zone = DockZone.Floating, lastDockedZone = remembered)
        }
      state.copy(panelStates = state.panelStates + (panelId to next))
    }
  }

  fun adjustDockPaneSize(zone: DockZone, deltaDp: Float) {
    _uiState.update { state ->
      val m = state.dockMetrics
      val next =
        when (zone) {
          DockZone.Left -> m.copy(leftWidthDp = (m.leftWidthDp + deltaDp).coerceIn(150f, 380f))
          DockZone.Right -> m.copy(rightWidthDp = (m.rightWidthDp - deltaDp).coerceIn(150f, 380f))
          DockZone.Top -> m.copy(topHeightDp = (m.topHeightDp + deltaDp).coerceIn(110f, 300f))
          DockZone.Bottom -> m.copy(bottomHeightDp = (m.bottomHeightDp - deltaDp).coerceIn(110f, 320f))
          else -> m
        }
      state.copy(dockMetrics = next)
    }
  }

  fun adjustStackSplitRatio(zone: DockZone, deltaRatio: Float) {
    _uiState.update { state ->
      val m = state.dockMetrics
      val next =
        when (zone) {
          DockZone.Left -> m.copy(leftStackRatio = (m.leftStackRatio + deltaRatio).coerceIn(0.22f, 0.78f))
          DockZone.Right -> m.copy(rightStackRatio = (m.rightStackRatio + deltaRatio).coerceIn(0.22f, 0.78f))
          DockZone.Top -> m.copy(topStackRatio = (m.topStackRatio + deltaRatio).coerceIn(0.22f, 0.78f))
          DockZone.Bottom -> m.copy(bottomStackRatio = (m.bottomStackRatio + deltaRatio).coerceIn(0.22f, 0.78f))
          else -> m
        }
      state.copy(dockMetrics = next)
    }
  }

  fun hideAllPanels() {
    _uiState.update { state ->
      val updated = state.panelStates.mapValues { (_, v) -> v.copy(zone = DockZone.Hidden) }
      state.copy(panelStates = updated)
    }
  }

  fun resetPanelLayout() {
    _uiState.update {
      it.copy(
        panelStates = defaultPanelLayout(),
        dockMetrics = DockLayoutMetrics(),
      )
    }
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
          val remembered =
            if (existing.zone != DockZone.Floating && existing.zone != DockZone.Hidden) existing.zone
            else existing.lastDockedZone
          existing.copy(
            zone = DockZone.Floating,
            lastDockedZone = remembered,
            floatX = floatX.coerceAtLeast(8f),
            floatY = floatY.coerceAtLeast(8f),
          )
        } else {
          existing.copy(zone = zone, lastDockedZone = zone)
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

  // Playtest RunService + ChangeHistoryService Boundary
  fun togglePlaytest(atCamera: Boolean = false) {
    if (_uiState.value.isPlaytesting) stopPlaytest() else startPlaytest(atCamera)
  }

  fun startPlaytest(atCamera: Boolean = false) {
    val state = _uiState.value
    if (state.isPlaytesting || isStartingPlaytest) return
    isStartingPlaytest = true

    preGizmoSnapshot = null
    preLuauWaypointSnapshot = null
    prePlaySnapshot = state.document.rootServices
    prePlaySelectionId = state.selectedInstanceId
    prePlayCamera = state.camera

    viewModelScope.launch {
      try {
        val currentState = _uiState.value
        val baseRoot = currentState.document.rootServices
        val account = currentState.activeAccount
        val useRobloxAvatar =
          currentState.settings.playtestAvatarMode != "Default Avatar" &&
            account != null &&
            account.isVerifiedOnline &&
            account.userId > 0L

        val appearance: RobloxAvatarAppearance? =
          if (useRobloxAvatar && account != null) {
            avatarAppearanceCache[account.userId] ?: withTimeoutOrNull(1500L) {
              accountApi.fetchUserAvatarAppearance(account.userId)
            }?.also { fetched -> avatarAppearanceCache[account.userId] = fetched }
          } else {
            null
          }

        val resolvedRig = currentState.document.avatarType

        val starterPlayer = DataModelTreeOps.findService(baseRoot, "StarterPlayer")
        val walkSpeed = starterPlayer?.attributes?.get("CharacterWalkSpeed")?.toFloatOrNull() ?: 16f
        val jumpPower = starterPlayer?.attributes?.get("CharacterJumpPower")?.toFloatOrNull() ?: 50f

        val spawnPos =
          PlaytestPhysicsController.findSpawnFeetPosition(
            services = baseRoot,
            atCameraTarget = if (atCamera) currentState.camera.target else null,
          )
        val playerName = account?.username ?: "Player1"
        val displayName = account?.displayName ?: playerName
        val userId = account?.userId ?: 0L

        val rawRig =
          PlaceTemplates.createCharacterRig(
            rigType = resolvedRig,
            origin = spawnPos,
            rigName = playerName,
            appearance = appearance,
            walkSpeed = walkSpeed,
            jumpPower = jumpPower,
          )

        // Clone StarterCharacterScripts -> Character Model
        val starterCharScripts =
          starterPlayer?.children?.firstOrNull { it.className == "StarterCharacterScripts" || it.name == "StarterCharacterScripts" }
        val charScriptClones = starterCharScripts?.children?.map { it.deepCopyWithNewIds() }.orEmpty()
        val rig = rawRig.copy(children = rawRig.children + charScriptClones)
        val humanoid = rig.children.firstOrNull { it.className == "Humanoid" }

        // Clone StarterGui -> PlayerGui, StarterPack -> Backpack, StarterPlayerScripts -> PlayerScripts
        val starterGui = DataModelTreeOps.findService(baseRoot, "StarterGui")
        val starterPack = DataModelTreeOps.findService(baseRoot, "StarterPack")
        val starterPlayerScripts =
          starterPlayer?.children?.firstOrNull { it.className == "StarterPlayerScripts" || it.name == "StarterPlayerScripts" }

        val playerGui =
          RobloxInstance(
            className = "PlayerGui",
            name = "PlayerGui",
            children = starterGui?.children?.map { it.deepCopyWithNewIds() }.orEmpty(),
          )
        val backpack =
          RobloxInstance(
            className = "Backpack",
            name = "Backpack",
            children = starterPack?.children?.map { it.deepCopyWithNewIds() }.orEmpty(),
          )
        val playerScripts =
          RobloxInstance(
            className = "PlayerScripts",
            name = "PlayerScripts",
            children = starterPlayerScripts?.children?.map { it.deepCopyWithNewIds() }.orEmpty(),
          )

        val localPlayer =
          RobloxInstance(
            className = "Player",
            name = playerName,
            attributes =
              mapOf(
                "UserId" to userId.toString(),
                "DisplayName" to displayName,
                "CharacterId" to rig.id,
              ),
            children = listOf(playerGui, backpack, playerScripts),
          )

        // Ensure Players service exists in rootServices and add LocalPlayer + Rig to Workspace
        var runtimeRoot =
          if (DataModelTreeOps.findService(baseRoot, "Players") != null) baseRoot
          else baseRoot + RobloxInstance(id = "SVC_Players", className = "Players", name = "Players", isService = true)

        val playersSvcId = DataModelTreeOps.findService(runtimeRoot, "Players")?.id ?: "SVC_Players"
        runtimeRoot = DataModelTreeOps.addChild(runtimeRoot, playersSvcId, localPlayer)
        runtimeRoot = DataModelTreeOps.addChild(runtimeRoot, "SVC_Workspace", rig)

        luauEngine.resetPlaytestRuntime()
        playMoveRight = 0f
        playMoveForward = 0f
        playJumpQueued = false

        characterRuntimeState =
          CharacterRuntimeState(
            characterModelId = rig.id,
            humanoidId = humanoid?.id ?: "",
            rigType = resolvedRig,
            feetPosition = spawnPos,
            spawnFeetPosition = spawnPos,
            yawDeg = currentState.camera.yawDeg,
            health = 100f,
            maxHealth = 100f,
          )

        val initialCamDist =
          if (currentState.settings.playtestCameraMode == "LockFirstPerson") 0.5f else 14f
        val initialShiftLock = currentState.settings.playtestCameraMode == "LockFirstPerson"
        val playCam =
          CameraState(
            target = spawnPos + Vector3(0f, 3.8f, 0f),
            yawDeg = currentState.camera.yawDeg,
            pitchDeg = 18f,
            distance = initialCamDist,
            shoulderOffset = Vector3.Zero,
          )

        val partCount = DataModelTreeOps.collectAllParts(runtimeRoot).size
        val welcomeMsg =
          InGameChatMessage(
            id = nextChatMsgId++,
            senderDisplayName = "System",
            senderUsername = "System",
            text = "Playtest started. Type /help or /e dance in chat.",
            isSystem = true,
          )

        _uiState.update {
          it.copy(
            isPlaytesting = true,
            isShiftLockActive = initialShiftLock,
            isEscapeMenuOpen = false,
            activeEscapeMenuTab = PlaytestMenuTab.People,
            isPlayerListVisible = true,
            isChatOpen = false,
            chatMessages = listOf(welcomeMsg),
            activeBubbleChat = null,
            playtestCharacterModelId = rig.id,
            playtestLocalPlayerId = localPlayer.id,
            playtestStats =
              PlaytestRuntimeStats(
                fps = 60,
                frameTimeMs = 16.6f,
                partCount = partCount,
                playerPosition = spawnPos,
                speed = 0f,
                health = 100f,
                maxHealth = 100f,
                rigType = resolvedRig,
                isGrounded = true,
              ),
            document = it.document.copy(rootServices = runtimeRoot),
            camera = playCam,
            selectedInstanceId = rig.id,
            selectedInstanceIds = setOf(rig.id),
            expandedNodeIds = it.expandedNodeIds + "SVC_Workspace" + playersSvcId + rig.id,
            canUndo = false,
            canRedo = false,
          )
        }

        luauEngine.syncFromHost()
        luauEngine.setPlaytestLocalPlayer(localPlayer.id)

        logOutput(
          "RunService: Playtest started (${if (atCamera) "Play Here" else "Play"}) • Avatar: ${resolvedRig.displayName} (@$playerName)",
          OutputLogLevel.Print,
        )
        logOutput(
          "Character animations using Roblox's default ${resolvedRig.displayName} animations",
          OutputLogLevel.Info,
        )
        runPlaytestScripts()
        startPlaytestLoop()
        showToast("Playtest started (${resolvedRig.displayName})")
      } finally {
        isStartingPlaytest = false
      }
    }
  }

  private fun runPlaytestScripts() {
    val root = _uiState.value.document.rootServices
    val scripts = mutableListOf<RobloxInstance>()
    fun collectScripts(nodes: List<RobloxInstance>) {
      for (node in nodes) {
        val disabled = node.attributes["Disabled"]?.toBooleanStrictOrNull() ?: false
        if ((node.className == "Script" || node.className == "LocalScript") && !disabled) {
          val src = node.attributes["Source"].orEmpty()
          if (src.isNotBlank()) scripts.add(node)
        }
        collectScripts(node.children)
      }
    }
    val orderedServiceNames = listOf("ReplicatedFirst", "ServerScriptService", "Workspace", "Players")
    for (svcName in orderedServiceNames) {
      root.firstOrNull { it.name == svcName || it.className == svcName }?.let { svc ->
        collectScripts(svc.children)
      }
    }
    for (scr in scripts) {
      luauEngine.executeScript(
        source = scr.attributes["Source"].orEmpty(),
        scriptInstanceId = scr.id,
        chunkName = scr.name,
      )
    }
  }

  private fun startPlaytestLoop() {
    playtestLoopJob?.cancel()
    playtestLoopJob =
      viewModelScope.launch {
        var lastNs = System.nanoTime()
        while (isActive) {
          delay(16L)
          val curState = _uiState.value
          if (!curState.isPlaytesting) break
          val charState = characterRuntimeState ?: break

          val nowNs = System.nanoTime()
          val rawDtMs = ((nowNs - lastNs) / 1_000_000f).coerceIn(4f, 50f)
          lastNs = nowNs
          val dtSec = rawDtMs / 1000f

          val paused = curState.isEscapeMenuOpen
          val moveR = if (paused) 0f else playMoveRight
          val moveF = if (paused) 0f else playMoveForward
          val jumpReq =
            if (paused) {
              playJumpQueued = false
              false
            } else {
              val q = playJumpQueued
              playJumpQueued = false
              q
            }

          val isFirstPersonLocked = curState.settings.playtestCameraMode == "LockFirstPerson"
          val effectiveShiftLock =
            isFirstPersonLocked || (curState.settings.shiftLockEnabled && curState.isShiftLockActive)

          val stepOut =
            PlaytestPhysicsController.step(
              services = curState.document.rootServices,
              state = charState,
              dtSec = dtSec,
              moveInputRight = moveR,
              moveInputForward = moveF,
              jumpRequested = jumpReq,
              cameraYawDeg = curState.camera.yawDeg,
              isShiftLock = effectiveShiftLock,
            )

          val yawRad = Math.toRadians(curState.camera.yawDeg.toDouble())
          val inFirstPerson = isFirstPersonLocked || curState.camera.distance <= 2.0f
          val shoulderOffset =
            if (effectiveShiftLock && !inFirstPerson) {
              Vector3((cos(yawRad) * 1.75).toFloat(), 0.25f, (-sin(yawRad) * 1.75).toFloat())
            } else {
              Vector3.Zero
            }
          val nextCamTarget = charState.feetPosition + Vector3(0f, 3.8f, 0f)
          val nextCam =
            curState.camera.copy(
              target = nextCamTarget,
              distance = if (isFirstPersonLocked) 0.5f else curState.camera.distance,
              shoulderOffset = shoulderOffset,
            )

          val nowMs = System.currentTimeMillis()
          val nextBubble =
            curState.activeBubbleChat?.takeIf { nowMs - it.createdAtMs < it.durationMs }
          val horizSpeed = hypot(charState.velocity.x.toDouble(), charState.velocity.z.toDouble()).toFloat()
          val nextStats =
            PlaytestRuntimeStats(
              fps = (1000f / rawDtMs).toInt().coerceIn(1, 120),
              frameTimeMs = rawDtMs,
              partCount = DataModelTreeOps.collectAllParts(stepOut.updatedServices).size,
              playerPosition = charState.feetPosition,
              speed = horizSpeed,
              health = charState.health,
              maxHealth = charState.maxHealth,
              rigType = charState.rigType,
              isGrounded = charState.isGrounded,
            )

          _uiState.update { stateNow ->
            if (!stateNow.isPlaytesting) stateNow
            else stateNow.copy(
              document = stateNow.document.copy(rootServices = stepOut.updatedServices),
              camera = nextCam,
              playtestStats = nextStats,
              activeBubbleChat = nextBubble,
              isShiftLockActive = effectiveShiftLock,
            )
          }

          if (stepOut.diedTriggered) {
            val pname = curState.activeAccount?.username ?: "Player1"
            logOutput("Humanoid.Died (@$pname)", OutputLogLevel.Info)
            if (charState.humanoidId.isNotEmpty()) {
              luauEngine.fireHumanoidDied(charState.humanoidId)
            }
          }

          if (stepOut.newlyTouchedWorldPartIds.isNotEmpty()) {
            for ((worldId, charPartId) in stepOut.newlyTouchedWorldPartIds) {
              if (luauEngine.hasSignalConnections(worldId, "Touched") || luauEngine.hasSignalConnections(charPartId, "Touched")) {
                luauEngine.firePartTouched(worldId, charPartId)
              }
            }
          }

          if (luauEngine.hasRunServiceListeners()) {
            luauEngine.fireRunServiceStep(dtSec)
          }
        }
      }
  }

  fun setPlaytestMovementInput(right: Float, forward: Float) {
    playMoveRight = right.coerceIn(-1f, 1f)
    playMoveForward = forward.coerceIn(-1f, 1f)
  }

  fun triggerPlaytestJump() {
    if (_uiState.value.isPlaytesting && !_uiState.value.isEscapeMenuOpen) {
      playJumpQueued = true
    }
  }

  fun toggleShiftLock() {
    val state = _uiState.value
    if (!state.isPlaytesting || !state.settings.shiftLockEnabled) return
    val nextLock = !state.isShiftLockActive
    _uiState.update {
      it.copy(
        isShiftLockActive = nextLock,
        camera = if (!nextLock) it.camera.copy(shoulderOffset = Vector3.Zero) else it.camera,
      )
    }
  }

  fun setEscapeMenuOpen(open: Boolean) {
    if (open) {
      playMoveRight = 0f
      playMoveForward = 0f
      playJumpQueued = false
    }
    _uiState.update { it.copy(isEscapeMenuOpen = open) }
  }

  fun selectEscapeMenuTab(tab: PlaytestMenuTab) {
    _uiState.update { it.copy(activeEscapeMenuTab = tab) }
  }

  fun togglePlaytestPlayerList() {
    _uiState.update { it.copy(isPlayerListVisible = !it.isPlayerListVisible) }
  }

  fun togglePlaytestChat() {
    _uiState.update { it.copy(isChatOpen = !it.isChatOpen) }
  }

  fun sendPlaytestChatMessage(rawText: String) {
    val trimmed = rawText.trim()
    if (trimmed.isEmpty()) return
    val state = _uiState.value
    val account = state.activeAccount
    val displayName = account?.displayName ?: "Player1"
    val username = account?.username ?: "Player1"

    when {
      trimmed.equals("/help", ignoreCase = true) || trimmed == "/?" -> {
        val helpMsg =
          InGameChatMessage(
            id = nextChatMsgId++,
            senderDisplayName = "System",
            senderUsername = "System",
            text = "Chat commands: /help, /?, /e dance, /e wave",
            isSystem = true,
          )
        _uiState.update { it.copy(chatMessages = (it.chatMessages + helpMsg).takeLast(60)) }
      }
      trimmed.equals("/e dance", ignoreCase = true) -> {
        characterRuntimeState?.let { charState ->
          charState.emoteKind = CharacterAnimState.Dance
          charState.emoteRemainingSec = 4.5f
        }
        val sysMsg =
          InGameChatMessage(
            id = nextChatMsgId++,
            senderDisplayName = "System",
            senderUsername = "System",
            text = "$displayName started dancing.",
            isSystem = true,
          )
        _uiState.update { it.copy(chatMessages = (it.chatMessages + sysMsg).takeLast(60)) }
        state.playtestLocalPlayerId?.let { luauEngine.firePlayerChatted(it, trimmed) }
      }
      trimmed.equals("/e wave", ignoreCase = true) -> {
        characterRuntimeState?.let { charState ->
          charState.emoteKind = CharacterAnimState.Wave
          charState.emoteRemainingSec = 2.8f
        }
        val sysMsg =
          InGameChatMessage(
            id = nextChatMsgId++,
            senderDisplayName = "System",
            senderUsername = "System",
            text = "$displayName waved.",
            isSystem = true,
          )
        _uiState.update { it.copy(chatMessages = (it.chatMessages + sysMsg).takeLast(60)) }
        state.playtestLocalPlayerId?.let { luauEngine.firePlayerChatted(it, trimmed) }
      }
      else -> {
        val userMsg =
          InGameChatMessage(
            id = nextChatMsgId++,
            senderDisplayName = displayName,
            senderUsername = username,
            text = trimmed,
            isSystem = false,
          )
        val bubble =
          BubbleChatEntry(
            id = nextBubbleId++,
            text = trimmed,
            createdAtMs = System.currentTimeMillis(),
            durationMs = 8000L,
          )
        _uiState.update {
          it.copy(
            chatMessages = (it.chatMessages + userMsg).takeLast(60),
            activeBubbleChat = bubble,
          )
        }
        logOutput("[Chat] @$username: $trimmed", OutputLogLevel.Print)
        state.playtestLocalPlayerId?.let { luauEngine.firePlayerChatted(it, trimmed) }
      }
    }
  }

  fun resetPlaytestCharacter() {
    val state = _uiState.value
    if (!state.isPlaytesting) return
    val charState = characterRuntimeState ?: return
    charState.health = 0f
    val humId = charState.humanoidId
    if (humId.isNotEmpty()) {
      val updatedTree =
        DataModelTreeOps.updateNode(state.document.rootServices, humId) { hum ->
          hum.copy(attributes = hum.attributes + ("Health" to "0"))
        }
      _uiState.update {
        it.copy(
          isEscapeMenuOpen = false,
          document = it.document.copy(rootServices = updatedTree),
        )
      }
    } else {
      _uiState.update { it.copy(isEscapeMenuOpen = false) }
    }
  }

  fun stopPlaytest() {
    val state = _uiState.value
    if (!state.isPlaytesting) return
    playtestLoopJob?.cancel()
    playtestLoopJob = null
    characterRuntimeState = null
    playMoveRight = 0f
    playMoveForward = 0f
    playJumpQueued = false
    luauEngine.resetPlaytestRuntime()

    val restored = prePlaySnapshot ?: state.document.rootServices
    val restoredSel = prePlaySelectionId ?: "SVC_Workspace"
    val restoredCam = prePlayCamera ?: CameraState()
    prePlaySnapshot = null
    prePlaySelectionId = null
    prePlayCamera = null

    _uiState.update {
      it.copy(
        isPlaytesting = false,
        isShiftLockActive = false,
        isEscapeMenuOpen = false,
        isChatOpen = false,
        chatMessages = emptyList(),
        activeBubbleChat = null,
        playtestCharacterModelId = null,
        playtestLocalPlayerId = null,
        document = it.document.copy(rootServices = restored),
        camera = restoredCam.copy(shoulderOffset = Vector3.Zero),
        selectedInstanceId = restoredSel,
        selectedInstanceIds = setOf(restoredSel),
        canUndo = undoStack.isNotEmpty(),
        canRedo = redoStack.isNotEmpty(),
      )
    }
    logOutput("RunService: Playtest stopped — runtime DataModel changes discarded.", OutputLogLevel.Info)
    showToast("Playtest stopped")
  }

  override fun onCleared() {
    playtestLoopJob?.cancel()
    super.onCleared()
  }

  // DataModel Manipulation + Undo / Redo (ChangeHistoryService)
  private fun commitTreeChange(newServices: List<RobloxInstance>, logMsg: String? = null) {
    if (_uiState.value.isPlaytesting) {
      _uiState.update { state ->
        state.copy(document = state.document.copy(rootServices = newServices))
      }
      if (logMsg != null) logOutput("[Playtest] $logMsg", OutputLogLevel.Info)
      return
    }
    undoStack.addLast(_uiState.value.document.rootServices)
    if (undoStack.size > 40) undoStack.removeFirst()
    redoStack.clear()
    _uiState.update { state ->
      state.copy(
        document = state.document.copy(rootServices = newServices),
        isDirty = true,
        canUndo = undoStack.isNotEmpty(),
        canRedo = false,
      )
    }
    if (logMsg != null) logOutput(logMsg, OutputLogLevel.Info)
  }

  fun undo() {
    if (_uiState.value.isPlaytesting) {
      showToast("Undo is disabled during Playtest")
      return
    }
    val prev = undoStack.removeLastOrNull() ?: return
    redoStack.addLast(_uiState.value.document.rootServices)
    _uiState.update { state ->
      state.copy(
        document = state.document.copy(rootServices = prev),
        canUndo = undoStack.isNotEmpty(),
        canRedo = redoStack.isNotEmpty(),
      )
    }
    logOutput("ChangeHistoryService: Undo", OutputLogLevel.Info)
  }

  fun redo() {
    if (_uiState.value.isPlaytesting) {
      showToast("Redo is disabled during Playtest")
      return
    }
    val next = redoStack.removeLastOrNull() ?: return
    undoStack.addLast(_uiState.value.document.rootServices)
    _uiState.update { state ->
      state.copy(
        document = state.document.copy(rootServices = next),
        canUndo = undoStack.isNotEmpty(),
        canRedo = redoStack.isNotEmpty(),
      )
    }
    logOutput("ChangeHistoryService: Redo", OutputLogLevel.Info)
  }

  // SelectionService (Get / Set / Multi-Select / Select Children)
  fun toggleMultiSelectMode() {
    _uiState.update { state ->
      val nextMode = !state.isMultiSelectMode
      state.copy(isMultiSelectMode = nextMode)
    }
  }

  fun selectInstance(id: String?) {
    _uiState.update { state ->
      if (id == null) {
        state.copy(selectedInstanceId = null, selectedInstanceIds = emptySet())
      } else if (state.isMultiSelectMode) {
        val nextSet =
          if (id in state.selectedInstanceIds) {
            val removed = state.selectedInstanceIds - id
            removed.ifEmpty { setOf(id) }
          } else {
            state.selectedInstanceIds + id
          }
        val primary = if (id in nextSet) id else nextSet.lastOrNull()
        state.copy(selectedInstanceId = primary, selectedInstanceIds = nextSet)
      } else {
        state.copy(selectedInstanceId = id, selectedInstanceIds = setOf(id))
      }
    }
  }

  fun selectInstances(ids: List<String>) {
    val set = ids.toSet()
    _uiState.update {
      it.copy(
        selectedInstanceIds = set,
        selectedInstanceId = ids.firstOrNull(),
      )
    }
  }

  fun toggleModelSelectionMode() {
    val nextWhole = !_uiState.value.settings.selectModelsWhole
    updateSettings { it.copy(selectModelsWhole = nextWhole) }
    showToast(if (nextWhole) "Taps select whole models again" else "Taps select individual parts directly")
  }

  fun pickInstanceFromViewport(pickedPartId: String?) {
    val state = _uiState.value
    if (pickedPartId == null) {
      selectInstance("SVC_Workspace")
      return
    }
    val root = state.document.rootServices
    val picked = DataModelTreeOps.findById(root, pickedPartId)
    if (picked == null || picked.locked) {
      selectInstance("SVC_Workspace")
      return
    }
    val resolvedId =
      if (state.settings.selectModelsWhole) {
        DataModelTreeOps.findTopModelAncestorId(root, pickedPartId) ?: pickedPartId
      } else {
        pickedPartId
      }
    selectInstance(resolvedId)
  }

  fun beginGizmoTransform() {
    if (preGizmoSnapshot == null) {
      preGizmoSnapshot = _uiState.value.document.rootServices
    }
  }

  fun applyGizmoTransformFrame(updatedById: Map<String, RobloxInstance>) {
    if (updatedById.isEmpty()) return
    _uiState.update { state ->
      val nextTree =
        DataModelTreeOps.updateNodes(state.document.rootServices, updatedById.keys) { existing ->
          updatedById[existing.id] ?: existing
        }
      state.copy(document = state.document.copy(rootServices = nextTree))
    }
  }

  fun commitGizmoTransform(description: String) {
    val before = preGizmoSnapshot ?: return
    preGizmoSnapshot = null
    val current = _uiState.value.document.rootServices
    if (before == current) return
    if (_uiState.value.isPlaytesting) {
      logOutput("[Playtest] $description", OutputLogLevel.Info)
      return
    }
    undoStack.addLast(before)
    if (undoStack.size > 40) undoStack.removeFirst()
    redoStack.clear()
    _uiState.update {
      it.copy(
        isDirty = true,
        canUndo = undoStack.isNotEmpty(),
        canRedo = false,
      )
    }
    logOutput(description, OutputLogLevel.Info)
  }

  fun selectChildren(parentId: String) {
    val parent = DataModelTreeOps.findById(_uiState.value.document.rootServices, parentId) ?: return
    if (parent.children.isEmpty()) {
      showToast("${parent.name} has no children")
      return
    }
    val childIds = parent.children.map { it.id }
    _uiState.update {
      it.copy(
        selectedInstanceIds = childIds.toSet(),
        selectedInstanceId = childIds.firstOrNull(),
        expandedNodeIds = it.expandedNodeIds + parentId,
      )
    }
    logOutput("Selection:Set(${childIds.size} children of ${parent.name})", OutputLogLevel.Info)
  }

  fun toggleExpandNode(id: String) {
    _uiState.update { state ->
      val next =
        if (id in state.expandedNodeIds) state.expandedNodeIds - id
        else state.expandedNodeIds + id
      state.copy(expandedNodeIds = next)
    }
  }

  fun expandAllNodes(rootNodeId: String? = null) {
    val root = _uiState.value.document.rootServices
    if (rootNodeId == null) {
      val all = DataModelTreeOps.collectExpandableIds(root)
      _uiState.update { it.copy(expandedNodeIds = all) }
    } else {
      val target = DataModelTreeOps.findById(root, rootNodeId) ?: return
      val subIds = DataModelTreeOps.collectSubtreeExpandableIds(target)
      _uiState.update { it.copy(expandedNodeIds = it.expandedNodeIds + subIds) }
    }
  }

  fun collapseAllNodes() {
    _uiState.update { it.copy(expandedNodeIds = emptySet()) }
  }

  fun updateExplorerSearch(q: String) = _uiState.update { it.copy(explorerSearchQuery = q) }

  fun updatePropertiesSearch(q: String) = _uiState.update { it.copy(propertiesSearchQuery = q) }

  fun openRenameDialog(instanceId: String) {
    val inst = DataModelTreeOps.findById(_uiState.value.document.rootServices, instanceId) ?: return
    if (inst.isService) {
      showToast("Cannot rename Roblox service ${inst.name}")
      return
    }
    _uiState.update { it.copy(renameTargetId = instanceId) }
  }

  fun closeRenameDialog() = _uiState.update { it.copy(renameTargetId = null) }

  fun renameInstance(instanceId: String, newName: String) {
    val clean = newName.trim()
    if (clean.isEmpty()) return
    val updated = DataModelTreeOps.updateNode(_uiState.value.document.rootServices, instanceId) { it.copy(name = clean) }
    commitTreeChange(updated, "Renamed object to \"$clean\"")
    _uiState.update { it.copy(renameTargetId = null) }
  }

  fun insertObject(
    className: String,
    parentId: String? = null,
    partShape: PartType? = null,
  ) {
    val state = _uiState.value
    var root = state.document.rootServices
    val guiObjectClasses =
      setOf(
        "Frame",
        "ScrollingFrame",
        "CanvasGroup",
        "TextLabel",
        "TextButton",
        "TextBox",
        "ImageLabel",
        "ImageButton",
      )
    val uiModifierClasses =
      setOf("UICorner", "UIStroke", "UIGradient", "UIPadding", "UIListLayout", "UIGridLayout")

    val selectedInst = DataModelTreeOps.findById(root, state.selectedInstanceId)
    var extraExpandedIds = emptySet<String>()

    val targetParent: String =
      if (parentId != null) {
        parentId
      } else {
        when {
          className == "ScreenGui" -> "SVC_StarterGui"
          className in uiModifierClasses -> {
            if (selectedInst == null || selectedInst.className !in guiObjectClasses) {
              showToast("Select a GuiObject (Frame, Button, Label) first")
              return
            }
            selectedInst.id
          }
          className in guiObjectClasses -> {
            if (selectedInst != null &&
              (selectedInst.className in setOf("ScreenGui", "BillboardGui", "SurfaceGui") ||
                selectedInst.className in guiObjectClasses)
            ) {
              selectedInst.id
            } else {
              val starterGui = DataModelTreeOps.findService(root, "StarterGui")
              val existingScreen = starterGui?.children?.firstOrNull { it.className == "ScreenGui" }
              if (existingScreen != null) {
                existingScreen.id
              } else {
                val createdScreen = PlaceTemplates.createDefaultInstance("ScreenGui")
                root = DataModelTreeOps.addChild(root, "SVC_StarterGui", createdScreen)
                extraExpandedIds = setOf("SVC_StarterGui", createdScreen.id)
                createdScreen.id
              }
            }
          }
          className == "Team" -> "SVC_Teams"
          className in listOf("Sky", "Atmosphere") -> "SVC_Lighting"
          else -> "SVC_Workspace"
        }
      }

    val base = PlaceTemplates.createDefaultInstance(className)
    var instance =
      if (partShape != null) {
        val label = if (partShape == PartType.Ball) "Sphere" else partShape.displayName
        base.copy(
          shape = partShape,
          name = label,
          size = if (partShape == PartType.Ball) Vector3(4f, 4f, 4f) else base.size,
        )
      } else {
        base
      }

    if (instance.isBasePart && targetParent == "SVC_Workspace") {
      val camTarget = state.camera.target
      val snapStep = state.settings.gridSnapMoveStuds
      val snapEnabled = state.settings.gridSnapMoveEnabled
      val px =
        if (snapEnabled) com.example.engine.ViewportMath3D.snapValue(camTarget.x, snapStep)
        else camTarget.x
      val pz =
        if (snapEnabled) com.example.engine.ViewportMath3D.snapValue(camTarget.z, snapStep)
        else camTarget.z
      val surfaceTopY = computeSurfaceTopAt(root, px, pz)
      val py = surfaceTopY + instance.size.y * 0.5f
      instance = instance.copy(position = Vector3(px, py, pz))
    }

    val parentName = DataModelTreeOps.findById(root, targetParent)?.name ?: "Workspace"
    val updated = DataModelTreeOps.addChild(root, targetParent, instance)
    commitTreeChange(updated, "Inserted ${instance.className} into $parentName")
    _uiState.update {
      it.copy(
        selectedInstanceId = instance.id,
        selectedInstanceIds = setOf(instance.id),
        expandedNodeIds = it.expandedNodeIds + targetParent + extraExpandedIds,
        insertObjectTargetParentId = null,
      )
    }
  }

  private fun computeSurfaceTopAt(
    root: List<RobloxInstance>,
    x: Float,
    z: Float,
  ): Float {
    val workspaceParts =
      DataModelTreeOps.findService(root, "Workspace")
        ?.let { DataModelTreeOps.collectAllParts(listOf(it)) }
        .orEmpty()
    var maxTop = 0f
    var foundAny = false
    for (p in workspaceParts) {
      if (p.className == "NegateOperation" || p.transparency >= 0.99f) continue
      val hx = p.size.x * 0.5f
      val hz = p.size.z * 0.5f
      if (x >= p.position.x - hx && x <= p.position.x + hx &&
        z >= p.position.z - hz && z <= p.position.z + hz
      ) {
        val top = p.position.y + p.size.y * 0.5f
        if (!foundAny || top > maxTop) {
          maxTop = top
          foundAny = true
        }
      }
    }
    return if (foundAny) maxTop else 0f
  }

  fun applyDirectGuiUpdate(updatedInstance: RobloxInstance) {
    _uiState.update { state ->
      val nextTree =
        DataModelTreeOps.updateNode(state.document.rootServices, updatedInstance.id) { updatedInstance }
      state.copy(
        document = state.document.copy(rootServices = nextTree),
        isDirty = if (state.isPlaytesting) state.isDirty else true,
      )
    }
  }

  fun logPlaytestUiClick(buttonInst: RobloxInstance) {
    val label = buttonInst.attributes["Text"]?.ifBlank { buttonInst.name } ?: buttonInst.name
    logOutput("[UI] ${buttonInst.className} \"${buttonInst.name}\" Activated (\"$label\")", OutputLogLevel.Print)
    if (_uiState.value.isPlaytesting) {
      luauEngine.fireGuiButtonClick(buttonInst.id)
    }
  }

  fun updateSelectedInstance(transform: (RobloxInstance) -> RobloxInstance) {
    val targets = _uiState.value.selectedInstanceIds.ifEmpty {
      listOfNotNull(_uiState.value.selectedInstanceId).toSet()
    }
    if (targets.isEmpty()) return
    val updated = DataModelTreeOps.updateNodes(_uiState.value.document.rootServices, targets, transform)
    commitTreeChange(updated)
  }

  fun applyColorToInstance(instanceId: String, color: Color3, brickColorName: String) {
    val targets =
      if (instanceId in _uiState.value.selectedInstanceIds && _uiState.value.selectedInstanceIds.size > 1) {
        _uiState.value.selectedInstanceIds
      } else {
        setOf(instanceId)
      }
    val updated =
      DataModelTreeOps.updateNodes(_uiState.value.document.rootServices, targets) { inst ->
        val nextAttrs =
          if (inst.className == "Team" || inst.className == "SpawnLocation") {
            inst.attributes + ("TeamColor" to brickColorName)
          } else {
            inst.attributes
          }
        inst.copy(color = color, brickColorName = brickColorName, attributes = nextAttrs)
      }
    commitTreeChange(updated, "Set Color to $brickColorName (${color.toHex()})")
  }

  fun applyMaterialToSelected(material: RobloxMaterial) {
    val selIds = _uiState.value.selectedInstanceIds.ifEmpty {
      listOfNotNull(_uiState.value.selectedInstanceId).toSet()
    }
    val hasPart = selIds.any { DataModelTreeOps.findById(_uiState.value.document.rootServices, it)?.isBasePart == true }
    if (!hasPart) {
      showToast("Select a part first")
      return
    }
    updateSelectedInstance { inst -> if (inst.isBasePart) inst.copy(material = material) else inst }
    logOutput("Material set to Enum.Material.${material.name}", OutputLogLevel.Info)
  }

  fun applySurfaceToInstance(instanceId: String, face: NormalId?, surface: SurfaceType) {
    val targets =
      if (instanceId in _uiState.value.selectedInstanceIds && _uiState.value.selectedInstanceIds.size > 1) {
        _uiState.value.selectedInstanceIds
      } else {
        setOf(instanceId)
      }
    val updated =
      DataModelTreeOps.updateNodes(_uiState.value.document.rootServices, targets) { part ->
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
    val root = _uiState.value.document.rootServices
    val rawTargets =
      _uiState.value.selectedInstanceIds
        .ifEmpty { listOfNotNull(_uiState.value.selectedInstanceId).toSet() }
        .filter { id -> DataModelTreeOps.findById(root, id)?.isService == false }
        .toSet()
    val targets = filterOutNestedSelections(root, rawTargets)
    if (targets.isEmpty()) {
      showToast("Cannot delete Roblox services")
      return
    }
    val updated = DataModelTreeOps.removeNodes(root, targets)
    val label =
      if (targets.size == 1) DataModelTreeOps.findById(root, targets.first())?.name ?: "object"
      else "${targets.size} objects"
    commitTreeChange(updated, "Deleted $label")
    _uiState.update { it.copy(selectedInstanceId = "SVC_Workspace", selectedInstanceIds = setOf("SVC_Workspace")) }
  }

  fun copySelectedInstance() {
    val root = _uiState.value.document.rootServices
    val rawIds =
      _uiState.value.selectedInstanceIds
        .ifEmpty { listOfNotNull(_uiState.value.selectedInstanceId).toSet() }
    val topIds = filterOutNestedSelections(root, rawIds)
    val targets =
      topIds
        .mapNotNull { DataModelTreeOps.findById(root, it) }
        .filter { !it.isService }
    if (targets.isEmpty()) {
      showToast("Select one or more objects to copy")
      return
    }
    _uiState.update { it.copy(clipboardInstances = targets) }
    val msg = if (targets.size == 1) "Copied ${targets.first().name}" else "Copied ${targets.size} objects"
    showToast(msg)
  }

  fun cutSelectedInstance() {
    val root = _uiState.value.document.rootServices
    val rawIds =
      _uiState.value.selectedInstanceIds
        .ifEmpty { listOfNotNull(_uiState.value.selectedInstanceId).toSet() }
    val topIds = filterOutNestedSelections(root, rawIds)
    val targets =
      topIds
        .mapNotNull { DataModelTreeOps.findById(root, it) }
        .filter { !it.isService }
    if (targets.isEmpty()) {
      showToast("Select non-service objects to cut")
      return
    }
    val ids = targets.map { it.id }.toSet()
    val updated = DataModelTreeOps.removeNodes(root, ids)
    _uiState.update {
      it.copy(
        clipboardInstances = targets,
        selectedInstanceId = "SVC_Workspace",
        selectedInstanceIds = setOf("SVC_Workspace"),
      )
    }
    val label = if (targets.size == 1) targets.first().name else "${targets.size} objects"
    commitTreeChange(updated, "Cut $label")
    showToast("Cut $label")
  }

  fun pasteIntoSelectedOrWorkspace(explicitParentId: String? = null) {
    val clip = _uiState.value.clipboardInstances
    if (clip.isEmpty()) {
      showToast("Clipboard is empty")
      return
    }
    val parentId = explicitParentId ?: _uiState.value.selectedInstanceId ?: "SVC_Workspace"
    val clones =
      clip.map { item ->
        item.deepCopyWithNewIds().let {
          if (it.isBasePart) it.copy(position = it.position + Vector3(2f, 0f, 0f)) else it
        }
      }
    val updated = DataModelTreeOps.addChildren(_uiState.value.document.rootServices, parentId, clones)
    val label = if (clones.size == 1) clones.first().name else "${clones.size} objects"
    commitTreeChange(updated, "Pasted $label")
    _uiState.update {
      it.copy(
        selectedInstanceId = clones.first().id,
        selectedInstanceIds = clones.map { c -> c.id }.toSet(),
        expandedNodeIds = it.expandedNodeIds + parentId,
      )
    }
  }

  fun duplicateSelectedInstance() {
    val root = _uiState.value.document.rootServices
    val targets =
      _uiState.value.selectedInstanceIds
        .ifEmpty { listOfNotNull(_uiState.value.selectedInstanceId).toSet() }
        .mapNotNull { DataModelTreeOps.findById(root, it) }
        .filter { !it.isService }
    if (targets.isEmpty()) return
    var nextTree = root
    val clonedIds = mutableListOf<String>()
    for (inst in targets) {
      val parentId = DataModelTreeOps.findParentId(nextTree, inst.id) ?: "SVC_Workspace"
      val clone =
        inst.deepCopyWithNewIds().let {
          if (it.isBasePart) it.copy(position = it.position + Vector3(4f, 0f, 0f)) else it
        }
      nextTree = DataModelTreeOps.addChild(nextTree, parentId, clone)
      clonedIds.add(clone.id)
    }
    val label = if (targets.size == 1) targets.first().name else "${targets.size} objects"
    commitTreeChange(nextTree, "Duplicated $label")
    _uiState.update {
      it.copy(
        selectedInstanceId = clonedIds.firstOrNull(),
        selectedInstanceIds = clonedIds.toSet(),
      )
    }
  }

  fun groupSelectedIntoModel() {
    val root = _uiState.value.document.rootServices
    val targets =
      _uiState.value.selectedInstanceIds
        .ifEmpty { listOfNotNull(_uiState.value.selectedInstanceId).toSet() }
        .mapNotNull { DataModelTreeOps.findById(root, it) }
        .filter { !it.isService }
    if (targets.isEmpty()) return
    val parentId = DataModelTreeOps.findParentId(root, targets.first().id) ?: "SVC_Workspace"
    val targetIdSet = targets.map { it.id }.toSet()
    val without = DataModelTreeOps.removeNodes(root, targetIdSet)
    val model = RobloxInstance(className = "Model", name = "Model", children = targets)
    val updated = DataModelTreeOps.addChild(without, parentId, model)
    commitTreeChange(updated, "Grouped ${targets.size} object(s) into Model")
    _uiState.update {
      it.copy(
        selectedInstanceId = model.id,
        selectedInstanceIds = setOf(model.id),
        expandedNodeIds = it.expandedNodeIds + parentId + model.id,
      )
    }
  }

  fun ungroupSelectedContainer() {
    val root = _uiState.value.document.rootServices
    val candidateIds =
      _uiState.value.selectedInstanceIds
        .ifEmpty { listOfNotNull(_uiState.value.selectedInstanceId).toSet() }
    val topIds = filterOutNestedSelections(root, candidateIds)
    val containers =
      topIds
        .mapNotNull { DataModelTreeOps.findById(root, it) }
        .filter { !it.isService && (it.className == "Model" || it.className == "Folder") }
    if (containers.isEmpty()) {
      showToast("Select a Model or Folder to Ungroup")
      return
    }

    var nextTree = root
    val promotedIds = mutableListOf<String>()
    val expandedParents = mutableSetOf<String>()
    for (container in containers) {
      val parentId = DataModelTreeOps.findParentId(nextTree, container.id) ?: "SVC_Workspace"
      expandedParents.add(parentId)
      val promoted = container.children
      nextTree = DataModelTreeOps.removeNode(nextTree, container.id)
      if (promoted.isNotEmpty()) {
        nextTree = DataModelTreeOps.addChildren(nextTree, parentId, promoted)
        promotedIds.addAll(promoted.map { it.id })
      }
    }
    val desc =
      if (containers.size == 1) "Ungrouped ${containers.first().name} (${promotedIds.size} children)"
      else "Ungrouped ${containers.size} containers (${promotedIds.size} children)"
    commitTreeChange(nextTree, desc)
    val fallbackParent = expandedParents.firstOrNull() ?: "SVC_Workspace"
    _uiState.update {
      it.copy(
        selectedInstanceId = promotedIds.firstOrNull() ?: fallbackParent,
        selectedInstanceIds = if (promotedIds.isNotEmpty()) promotedIds.toSet() else setOf(fallbackParent),
        expandedNodeIds = it.expandedNodeIds + expandedParents,
      )
    }
  }

  private fun filterOutNestedSelections(root: List<RobloxInstance>, rawIds: Set<String>): Set<String> {
    if (rawIds.size <= 1) return rawIds
    val kept = linkedSetOf<String>()
    for (id in rawIds) {
      var cursor = DataModelTreeOps.findParentId(root, id)
      var hasSelectedAncestor = false
      while (cursor != null) {
        if (cursor in rawIds) {
          hasSelectedAncestor = true
          break
        }
        cursor = DataModelTreeOps.findParentId(root, cursor)
      }
      if (!hasSelectedAncestor) kept.add(id)
    }
    return kept
  }

  // Solid Modeling (CSG: Union / Intersect / Negate / Separate)
  fun applyCsgOperation(operation: String) {
    val root = _uiState.value.document.rootServices
    val selIds =
      _uiState.value.selectedInstanceIds
        .ifEmpty { listOfNotNull(_uiState.value.selectedInstanceId).toSet() }
    val selected = DataModelTreeOps.findById(root, _uiState.value.selectedInstanceId ?: selIds.firstOrNull())
    if (selected == null || selected.isService) {
      showToast("Select a Part or Model for $operation")
      return
    }
    val parentId = DataModelTreeOps.findParentId(root, selected.id) ?: "SVC_Workspace"
    when (operation) {
      "Negate" -> {
        val partIds =
          selIds.filter { id ->
            val inst = DataModelTreeOps.findById(root, id)
            inst != null && inst.isBasePart && !inst.locked
          }.toSet()
        if (partIds.isEmpty()) {
          showToast("Select an unlocked BasePart to Negate")
          return
        }
        val updated =
          DataModelTreeOps.updateNodes(root, partIds) { part ->
            if (part.className == "NegateOperation") {
              val restoredClass = part.attributes["OriginalClassName"] ?: "Part"
              part.copy(
                className = restoredClass,
                name = restoredClass,
                transparency = part.attributes["OriginalTransparency"]?.toFloatOrNull() ?: 0f,
                color = Color3.fromHex(part.attributes["OriginalColor"] ?: "") ?: part.color,
                canCollide = true,
                attributes = part.attributes - listOf("OriginalClassName", "OriginalTransparency", "OriginalColor"),
              )
            } else {
              part.copy(
                className = "NegateOperation",
                name = "Negate",
                color = Color3.fromRgb(236, 109, 126),
                brickColorName = "Carnation pink",
                transparency = 0.45f,
                canCollide = false,
                attributes =
                  part.attributes +
                    mapOf(
                      "OriginalClassName" to part.className,
                      "OriginalTransparency" to part.transparency.toString(),
                      "OriginalColor" to part.color.toHex(),
                    ),
              )
            }
          }
        commitTreeChange(updated, "CSG Negate toggled on ${partIds.size} part(s)")
      }

      "Union", "Intersect" -> {
        val multiSelectedParts =
          selIds
            .mapNotNull { DataModelTreeOps.findById(root, it) }
            .filter { it.isBasePart && !it.locked }
        val partsToCombine: List<RobloxInstance> =
          if (multiSelectedParts.size >= 2) {
            multiSelectedParts
          } else if (selected.className == "Model") {
            selected.children.filter { it.isBasePart && !it.locked }
          } else if (selected.isBasePart && !selected.locked) {
            val parent = DataModelTreeOps.findById(root, parentId)
            val overlappingSiblings =
              parent?.children?.filter {
                it.id != selected.id && it.isBasePart && !it.locked && partsOverlapOrTouch(selected, it)
              }.orEmpty()
            listOf(selected) + overlappingSiblings
          } else {
            emptyList()
          }

        if (partsToCombine.isEmpty()) {
          showToast("Select unlocked BaseParts or a Model to $operation")
          return
        }

        val isIntersect = operation == "Intersect"
        val (csgBounds, fragments) = CsgGeometryOps.computeCsg(partsToCombine, isIntersect = isIntersect)
        val resultClass = if (isIntersect) "IntersectOperation" else "UnionOperation"
        val primary = partsToCombine.firstOrNull { it.className != "NegateOperation" } ?: partsToCombine.first()
        val combined =
          RobloxInstance(
            className = resultClass,
            name = if (isIntersect) "Intersect" else "Union",
            position = csgBounds.first,
            size = csgBounds.second,
            color = primary.color,
            brickColorName = primary.brickColorName,
            material = primary.material,
            anchored = primary.anchored,
            canCollide = primary.canCollide,
            children = partsToCombine,
            attributes =
              mapOf(
                "CSGSourceCount" to partsToCombine.size.toString(),
                "UsePartColor" to "false",
                "CsgFragments" to CsgGeometryOps.encodeFragments(fragments),
              ),
          )

        var nextTree = root
        if (selected.className == "Model" && multiSelectedParts.size < 2) {
          nextTree = DataModelTreeOps.removeNode(nextTree, selected.id)
        } else {
          for (p in partsToCombine) {
            nextTree = DataModelTreeOps.removeNode(nextTree, p.id)
          }
        }
        nextTree = DataModelTreeOps.addChild(nextTree, parentId, combined)
        commitTreeChange(
          nextTree,
          "CSG $operation created $resultClass (${partsToCombine.size} sources, ${fragments.size} solid fragments)",
        )
        _uiState.update { it.copy(selectedInstanceId = combined.id, selectedInstanceIds = setOf(combined.id)) }
      }

      "Separate" -> {
        if (selected.className !in listOf("UnionOperation", "IntersectOperation", "NegateOperation")) {
          showToast("Select a UnionOperation, IntersectOperation, or NegateOperation to Separate")
          return
        }
        if (selected.className == "NegateOperation") {
          applyCsgOperation("Negate")
          return
        }
        val restoredChildren =
          selected.children.ifEmpty {
            listOf(
              selected.copy(
                className = "Part",
                name = "Part",
                children = emptyList(),
                attributes = selected.attributes - listOf("CSGSourceCount", "UsePartColor", "CsgFragments"),
              )
            )
          }
        var nextTree = DataModelTreeOps.removeNode(root, selected.id)
        val restoredIds = mutableListOf<String>()
        for (child in restoredChildren) {
          val cleanChild =
            if (child.className == "NegateOperation") {
              val origClass = child.attributes["OriginalClassName"] ?: "Part"
              child.copy(
                className = origClass,
                name = origClass,
                transparency = child.attributes["OriginalTransparency"]?.toFloatOrNull() ?: 0f,
                color = Color3.fromHex(child.attributes["OriginalColor"] ?: "") ?: child.color,
                canCollide = true,
                attributes = child.attributes - listOf("OriginalClassName", "OriginalTransparency", "OriginalColor"),
              )
            } else {
              child
            }
          nextTree = DataModelTreeOps.addChild(nextTree, parentId, cleanChild)
          restoredIds.add(cleanChild.id)
        }
        commitTreeChange(nextTree, "CSG Separate restored ${restoredChildren.size} part(s)")
        _uiState.update {
          it.copy(
            selectedInstanceId = restoredIds.firstOrNull() ?: parentId,
            selectedInstanceIds = if (restoredIds.isNotEmpty()) restoredIds.toSet() else setOf(parentId),
          )
        }
      }
    }
  }

  // Constraints (WeldConstraint / NoCollisionConstraint), Attachments & ParticleEmitters
  fun createPartConstraint(className: String) {
    val root = _uiState.value.document.rootServices
    val selIds =
      _uiState.value.selectedInstanceIds
        .ifEmpty { listOfNotNull(_uiState.value.selectedInstanceId).toSet() }
    val selectedParts =
      selIds
        .mapNotNull { DataModelTreeOps.findById(root, it) }
        .filter { it.isBasePart }

    if (selectedParts.isEmpty()) {
      showToast("Select a part first")
      return
    }

    val p0 = selectedParts.first()
    val p1: RobloxInstance? =
      if (selectedParts.size >= 2) {
        selectedParts[1]
      } else {
        val workspaceParts =
          DataModelTreeOps.findService(root, "Workspace")
            ?.let { DataModelTreeOps.collectAllParts(listOf(it)) }
            ?.filter { it.id != p0.id }
            .orEmpty()
        val unlockedCandidates = workspaceParts.filter { !it.locked }
        val pool = unlockedCandidates.ifEmpty { workspaceParts }
        pool.minByOrNull { (it.position - p0.position).magnitude() }
      }

    val base = PlaceTemplates.createDefaultInstance(className)
    val constraint =
      base.copy(
        attributes =
          base.attributes +
            mapOf(
              "Enabled" to "true",
              "Part0" to p0.name,
              "Part1" to (p1?.name ?: ""),
              "Part0Id" to p0.id,
              "Part1Id" to (p1?.id ?: ""),
            ),
      )

    val updated = DataModelTreeOps.addChild(root, p0.id, constraint)
    val linkSummary =
      if (p1 != null) "${p0.name} <-> ${p1.name}"
      else "${p0.name} (set Part1 in Properties)"
    commitTreeChange(updated, "Created $className linking $linkSummary")
    _uiState.update {
      it.copy(
        selectedInstanceId = constraint.id,
        selectedInstanceIds = setOf(constraint.id),
        expandedNodeIds = it.expandedNodeIds + p0.id,
      )
    }
  }

  fun insertAttachmentOrParticle(className: String) {
    val root = _uiState.value.document.rootServices
    val selected = DataModelTreeOps.findById(root, _uiState.value.selectedInstanceId)
    val parentInst: RobloxInstance? =
      when {
        className == "Attachment" -> {
          when {
            selected == null || selected.id == "SVC_Workspace" -> null
            selected.isBasePart -> selected
            selected.className == "Model" -> DataModelTreeOps.collectAllParts(listOf(selected)).firstOrNull()
            else -> null
          }
        }
        className == "ParticleEmitter" -> {
          when {
            selected != null && (selected.isBasePart || selected.className == "Attachment") -> selected
            selected?.className == "Model" -> DataModelTreeOps.collectAllParts(listOf(selected)).firstOrNull()
            else -> {
              showToast("Select a part or attachment first")
              return
            }
          }
        }
        else -> null
      }

    val targetParentId = parentInst?.id ?: "SVC_Workspace"
    val camTarget = _uiState.value.camera.target
    var instance = PlaceTemplates.createDefaultInstance(className)
    if (className == "Attachment" && parentInst == null) {
      instance = instance.copy(position = Vector3(camTarget.x, 1.5f, camTarget.z))
    }

    val parentName = DataModelTreeOps.findById(root, targetParentId)?.name ?: "Workspace"
    val updated = DataModelTreeOps.addChild(root, targetParentId, instance)
    commitTreeChange(updated, "Inserted $className into $parentName")
    _uiState.update {
      it.copy(
        selectedInstanceId = instance.id,
        selectedInstanceIds = setOf(instance.id),
        expandedNodeIds = it.expandedNodeIds + targetParentId,
      )
    }
  }

  private fun partsOverlapOrTouch(a: RobloxInstance, b: RobloxInstance): Boolean {
    val dx = kotlin.math.abs(a.position.x - b.position.x)
    val dy = kotlin.math.abs(a.position.y - b.position.y)
    val dz = kotlin.math.abs(a.position.z - b.position.z)
    val rx = (a.size.x + b.size.x) * 0.5f + 0.5f
    val ry = (a.size.y + b.size.y) * 0.5f + 0.5f
    val rz = (a.size.z + b.size.z) * 0.5f + 0.5f
    return dx <= rx && dy <= ry && dz <= rz
  }

  private fun computeCombinedBounds(parts: List<RobloxInstance>, intersectOnly: Boolean): Pair<Vector3, Vector3> {
    if (parts.isEmpty()) return Vector3.Zero to Vector3(4f, 1f, 2f)
    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var minZ = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    var maxZ = Float.NEGATIVE_INFINITY
    if (intersectOnly && parts.size >= 2) {
      minX = parts.maxOf { it.position.x - it.size.x * 0.5f }
      minY = parts.maxOf { it.position.y - it.size.y * 0.5f }
      minZ = parts.maxOf { it.position.z - it.size.z * 0.5f }
      maxX = parts.minOf { it.position.x + it.size.x * 0.5f }
      maxY = parts.minOf { it.position.y + it.size.y * 0.5f }
      maxZ = parts.minOf { it.position.z + it.size.z * 0.5f }
      if (maxX <= minX || maxY <= minY || maxZ <= minZ) {
        return computeCombinedBounds(parts, intersectOnly = false)
      }
    } else {
      for (p in parts) {
        minX = kotlin.math.min(minX, p.position.x - p.size.x * 0.5f)
        minY = kotlin.math.min(minY, p.position.y - p.size.y * 0.5f)
        minZ = kotlin.math.min(minZ, p.position.z - p.size.z * 0.5f)
        maxX = kotlin.math.max(maxX, p.position.x + p.size.x * 0.5f)
        maxY = kotlin.math.max(maxY, p.position.y + p.size.y * 0.5f)
        maxZ = kotlin.math.max(maxZ, p.position.z + p.size.z * 0.5f)
      }
    }
    val center = Vector3((minX + maxX) * 0.5f, (minY + maxY) * 0.5f, (minZ + maxZ) * 0.5f)
    val sz = Vector3((maxX - minX).coerceAtLeast(0.5f), (maxY - minY).coerceAtLeast(0.5f), (maxZ - minZ).coerceAtLeast(0.5f))
    return center to sz
  }

  // Rig Builder & Avatar Tools
  fun insertCharacterRig(rigType: GameAvatarType, rigName: String = "${rigType.displayName}Rig") {
    val target = _uiState.value.camera.target
    val origin = Vector3(target.x, 0f, target.z)
    val rig = PlaceTemplates.createCharacterRig(rigType = rigType, origin = origin, rigName = rigName)
    val updated = DataModelTreeOps.addChild(_uiState.value.document.rootServices, "SVC_Workspace", rig)
    commitTreeChange(updated, "Rig Builder: Inserted ${rigType.displayName} rig \"$rigName\" into Workspace")
    _uiState.update {
      it.copy(
        selectedInstanceId = rig.id,
        selectedInstanceIds = setOf(rig.id),
        expandedNodeIds = it.expandedNodeIds + "SVC_Workspace" + rig.id,
        showRigBuilderDialog = false,
      )
    }
    showToast("Inserted ${rigType.displayName} Rig ($rigName)")
  }

  // Camera controls
  fun orbitCamera(deltaYaw: Float, deltaPitch: Float) {
    _uiState.update { state ->
      val sens = if (state.isPlaytesting) state.settings.cameraSensitivity.coerceIn(0.2f, 3.0f) else 1f
      state.copy(
        camera =
          state.camera.copy(
            yawDeg = (state.camera.yawDeg + deltaYaw * sens) % 360f,
            pitchDeg = (state.camera.pitchDeg + deltaPitch * sens).coerceIn(-80f, 85f),
          )
      )
    }
  }

  fun zoomCamera(scaleFactor: Float) {
    _uiState.update { state ->
      val minDist = if (state.isPlaytesting) 0.5f else 6f
      val nextDist =
        if (state.isPlaytesting && state.settings.playtestCameraMode == "LockFirstPerson") 0.5f
        else (state.camera.distance / scaleFactor).coerceIn(minDist, 260f)
      state.copy(
        camera = state.camera.copy(distance = nextDist)
      )
    }
  }

  fun moveCameraLocal(rightInput: Float, forwardInput: Float, upInput: Float) {
    val cam = _uiState.value.camera
    val speed = 0.75f * _uiState.value.settings.flySpeedMultiplier
    val yawRad = Math.toRadians(cam.yawDeg.toDouble())
    val pitchRad = Math.toRadians(cam.pitchDeg.toDouble())
    val cosP = kotlin.math.cos(pitchRad).toFloat()
    val fwdX = (-kotlin.math.sin(yawRad) * cosP).toFloat()
    val fwdY = (-kotlin.math.sin(pitchRad)).toFloat()
    val fwdZ = (-kotlin.math.cos(yawRad) * cosP).toFloat()
    val rightX = kotlin.math.cos(yawRad).toFloat()
    val rightZ = (-kotlin.math.sin(yawRad)).toFloat()
    val dx = (rightX * rightInput + fwdX * forwardInput) * speed
    val dy = (fwdY * forwardInput + upInput) * speed
    val dz = (rightZ * rightInput + fwdZ * forwardInput) * speed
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
    } else {
      val nestedParts = DataModelTreeOps.collectAllParts(listOf(inst))
      if (nestedParts.isNotEmpty()) {
        val (center, sz) = computeCombinedBounds(nestedParts, intersectOnly = false)
        val dist = (sz.magnitude() * 1.4f).coerceIn(12f, 140f)
        _uiState.update {
          it.copy(camera = it.camera.copy(target = center, distance = dist))
        }
      }
    }
  }

  // Output, Luau Script Editor & Command Bar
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

  fun selectOutputFilter(filter: OutputLogFilter) =
    _uiState.update { it.copy(outputFilter = filter) }

  fun clearOutput() = _uiState.update { it.copy(outputLogs = emptyList()) }

  fun openScriptEditor(scriptId: String) =
    _uiState.update { it.copy(editingScriptId = scriptId) }

  fun closeScriptEditor() =
    _uiState.update { it.copy(editingScriptId = null) }

  fun saveScriptSource(scriptId: String, source: String) {
    val updated =
      DataModelTreeOps.updateNode(_uiState.value.document.rootServices, scriptId) { node ->
        node.copy(attributes = node.attributes + ("Source" to source))
      }
    commitTreeChange(updated, "Saved Luau Source on ${DataModelTreeOps.findById(updated, scriptId)?.name ?: "Script"}")
    showToast("Saved script source")
  }

  fun runScriptInstance(scriptId: String, sourceOverride: String? = null) {
    val root = _uiState.value.document.rootServices
    val target = DataModelTreeOps.findById(root, scriptId) ?: return
    val src = sourceOverride ?: target.attributes["Source"].orEmpty()
    if (sourceOverride != null && sourceOverride != target.attributes["Source"]) {
      val updated =
        DataModelTreeOps.updateNode(root, scriptId) { node ->
          node.copy(attributes = node.attributes + ("Source" to sourceOverride))
        }
      commitTreeChange(updated)
    }
    preLuauWaypointSnapshot = _uiState.value.document.rootServices
    luauEngine.executeScript(
      source = src,
      scriptInstanceId = scriptId,
      chunkName = target.name,
    )
    finalizeLuauUndoIfNeeded("Executed ${target.name}")
  }

  private fun finalizeLuauUndoIfNeeded(waypointLabel: String) {
    val before = preLuauWaypointSnapshot
    preLuauWaypointSnapshot = null
    if (before == null || _uiState.value.isPlaytesting) return
    val current = _uiState.value.document.rootServices
    if (before != current) {
      undoStack.addLast(before)
      if (undoStack.size > 40) undoStack.removeFirst()
      redoStack.clear()
      _uiState.update {
        it.copy(
          isDirty = true,
          canUndo = undoStack.isNotEmpty(),
          canRedo = false,
        )
      }
    }
  }

  fun runLuaCommand(rawCommand: String) {
    val cmd = rawCommand.trim()
    if (cmd.isEmpty()) return
    logOutput("> $cmd", OutputLogLevel.Info)
    _uiState.update { state ->
      val nextHistory = (state.commandHistory.filterNot { it == cmd } + cmd).takeLast(30)
      state.copy(commandHistory = nextHistory)
    }
    if (cmd == "clear") {
      clearOutput()
      return
    }
    preLuauWaypointSnapshot = _uiState.value.document.rootServices
    val result = luauEngine.executeCommand(cmd)
    result.onSuccess { ret ->
      if (ret.isNotEmpty()) {
        logOutput("-> $ret", OutputLogLevel.Print)
      }
    }
    finalizeLuauUndoIfNeeded("Command Bar")
  }

  fun focusCommandBar() {
    _uiState.update { state ->
      val outState = state.panelStates[StudioPanelId.Output]
      val nextPanels =
        if (outState != null && outState.zone == DockZone.Hidden) {
          state.panelStates + (StudioPanelId.Output to outState.copy(zone = DockZone.Bottom))
        } else {
          state.panelStates
        }
      state.copy(
        panelStates = nextPanels,
        commandBarFocusTick = state.commandBarFocusTick + 1,
      )
    }
  }

  // File Menu Extensions: Export Selection, Import Model, Publish, Version History, Plugins
  fun exportSelectionToUri(uri: Uri, exportBinary: Boolean) {
    val target = DataModelTreeOps.findById(_uiState.value.document.rootServices, _uiState.value.selectedInstanceId)
    if (target == null || target.isService) {
      showToast("Select a non-service object to export")
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(loadingMessage = "Exporting ${target.name}...") }
      val res = repository.exportSelectionToUri(uri, target, exportBinary)
      _uiState.update { it.copy(loadingMessage = null) }
      res
        .onSuccess { ext ->
          logOutput("Exported selection \"${target.name}\" (${target.className}) as $ext.", OutputLogLevel.Info)
          showToast("Exported ${target.name} ($ext)")
        }
        .onFailure { err ->
          showToast("Export selection failed: ${err.message}")
        }
    }
  }

  fun importModelIntoToolbox(uri: Uri, displayName: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(loadingMessage = "Importing $displayName...") }
      val res = repository.readModelFromUri(uri, displayName)
      _uiState.update { it.copy(loadingMessage = null) }
      res
        .onSuccess { model ->
          val tbState = _uiState.value.panelStates[StudioPanelId.Toolbox]
          val updatedPanels =
            if (tbState != null && tbState.zone == DockZone.Hidden) {
              _uiState.value.panelStates + (StudioPanelId.Toolbox to tbState.copy(zone = DockZone.Left))
            } else {
              _uiState.value.panelStates
            }
          _uiState.update {
            it.copy(
              toolboxUserModels = listOf(model) + it.toolboxUserModels,
              panelStates = updatedPanels,
            )
          }
          logOutput("Imported \"${model.name}\" into Toolbox.", OutputLogLevel.Info)
          showToast("Added \"${model.name}\" to Toolbox")
        }
        .onFailure { err ->
          showToast(err.message ?: "Failed to import model")
        }
    }
  }

  fun insertToolboxModel(model: RobloxInstance) {
    val clone = model.deepCopyWithNewIds()
    val updated = DataModelTreeOps.addChild(_uiState.value.document.rootServices, "SVC_Workspace", clone)
    commitTreeChange(updated, "Inserted Toolbox model \"${clone.name}\" into Workspace")
    _uiState.update {
      it.copy(
        selectedInstanceId = clone.id,
        expandedNodeIds = it.expandedNodeIds + "SVC_Workspace",
      )
    }
  }

  fun publishPlaceToRoblox(
    placeTitle: String,
    description: String,
    publishAsNew: Boolean,
    universeId: Long?,
    placeId: Long?,
    openCloudKey: String,
  ) {
    val state = _uiState.value
    val cleanTitle = placeTitle.trim().ifEmpty { state.document.title }
    val resolvedUniverseId = universeId ?: state.document.universeId
    val resolvedPlaceId = placeId ?: state.document.placeId
    val effectiveKey = openCloudKey.trim().ifBlank { state.settings.openCloudApiKey }

    val updatedDoc =
      state.document.copy(
        title = cleanTitle,
        universeId = resolvedUniverseId,
        placeId = resolvedPlaceId,
      )
    _uiState.update { it.copy(document = updatedDoc, showPublishDialog = false) }

    viewModelScope.launch {
      if (openCloudKey.trim().isNotBlank() && openCloudKey.trim() != state.settings.openCloudApiKey) {
        repository.updateSettings { it.copy(openCloudApiKey = openCloudKey.trim()) }
      }
      val savedFile = repository.savePlaceToInternalStorage(updatedDoc)
      val account = _uiState.value.activeAccount
      val canUploadCloud =
        resolvedUniverseId != null &&
          resolvedPlaceId != null &&
          (account?.isOAuthAuthenticated == true || effectiveKey.isNotBlank())

      var uploadedVerNum: Int? = null
      var cloudError: String? = null
      if (canUploadCloud) {
        _uiState.update { it.copy(loadingMessage = "Publishing $cleanTitle (.rbxl)...") }
        val rbxlBytes = RbxFileCodec.serializePlaceToBinary(updatedDoc)
        accountApi
          .uploadPlaceVersion(
            universeId = resolvedUniverseId!!,
            placeId = resolvedPlaceId!!,
            versionType = "Published",
            rbxlBytes = rbxlBytes,
            accessToken = account?.accessToken,
            openCloudKey = effectiveKey.ifBlank { null },
          )
          .onSuccess { ver -> uploadedVerNum = ver }
          .onFailure { err -> cloudError = err.message }
        _uiState.update { it.copy(loadingMessage = null) }
      }

      val nextVerNum =
        uploadedVerNum ?: ((_uiState.value.placeVersions.maxOfOrNull { it.versionNumber } ?: 0) + 1)
      val note =
        buildString {
          append(if (publishAsNew) "Published new place" else "Published update")
          if (uploadedVerNum != null) append(" (Roblox Cloud v$uploadedVerNum)")
          if (description.isNotBlank()) append(": ${description.trim()}")
        }
      val entry =
        PlaceVersionEntry(
          versionNumber = nextVerNum,
          timestampLabel = timeFmt.format(Date()),
          note = note,
          snapshot = updatedDoc.rootServices,
        )
      _uiState.update {
        it.copy(
          document =
            updatedDoc.copy(
              filePath = savedFile.absolutePath,
              lastModifiedEpochMs = System.currentTimeMillis(),
            ),
          isDirty = false,
          placeVersions = listOf(entry) + it.placeVersions,
        )
      }
      refreshLocalGames()

      when {
        uploadedVerNum != null -> {
          logOutput(
            "Open Cloud Published \"$cleanTitle\" (Universe=$resolvedUniverseId, Place=$resolvedPlaceId) -> Version $uploadedVerNum",
            OutputLogLevel.Print,
          )
          showToast("Published \"$cleanTitle\" Cloud v$uploadedVerNum")
        }
        cloudError != null -> {
          logOutput("Open Cloud publish failed ($cloudError); saved local snapshot v$nextVerNum.", OutputLogLevel.Warning)
          showToast("Cloud upload failed; saved v$nextVerNum locally")
        }
        else -> {
          logOutput(
            "Saved local snapshot v$nextVerNum for \"$cleanTitle\" (Set Universe/Place ID + OAuth/API Key for Open Cloud upload).",
            OutputLogLevel.Info,
          )
          showToast("Saved version v$nextVerNum of \"$cleanTitle\"")
        }
      }
    }
  }

  fun downloadCloudVersion(placeId: Long, versionNumber: Int) {
    viewModelScope.launch {
      val state = _uiState.value
      _uiState.update { it.copy(loadingMessage = "Downloading Place $placeId v$versionNumber...") }
      val res =
        accountApi.downloadPlaceBytes(
          placeId = placeId,
          versionNumber = versionNumber,
          accessToken = state.activeAccount?.accessToken,
          openCloudKey = state.settings.openCloudApiKey.ifBlank { null },
        )
      res
        .onSuccess { bytes ->
          val title = "${state.document.title}_v$versionNumber"
          val (doc, loadRes) =
            repository.readPlaceFromBytes(
              bytes = bytes,
              title = title,
              universeId = state.document.universeId,
              placeId = placeId,
              avatarType = state.document.avatarType,
            )
          _uiState.update { it.copy(loadingMessage = null) }
          when (loadRes) {
            is RbxFileCodec.LoadResult.Success -> {
              enterEditorWithDocument(doc, "Loaded Cloud Place $placeId v$versionNumber (${loadRes.formatLabel})")
              loadRes.notes.forEach { logOutput(it, OutputLogLevel.Warning) }
            }
            is RbxFileCodec.LoadResult.Error -> {
              logOutput(loadRes.message, OutputLogLevel.Error)
              showToast(loadRes.message)
            }
          }
        }
        .onFailure { err ->
          _uiState.update { it.copy(loadingMessage = null) }
          val msg = err.message ?: "Unable to fetch Place $placeId v$versionNumber"
          logOutput(msg, OutputLogLevel.Warning)
          showToast(msg)
        }
    }
  }

  fun restorePlaceVersion(entry: PlaceVersionEntry) {
    commitTreeChange(entry.snapshot, "Restored place to Version ${entry.versionNumber} (${entry.timestampLabel})")
    _uiState.update { it.copy(showVersionHistoryDialog = false) }
    showToast("Restored Version ${entry.versionNumber}")
  }

  // Toolbox / Creator Store
  fun openToolboxToPlugins() {
    _uiState.update { state ->
      val tb = state.panelStates[StudioPanelId.Toolbox]
      val targetZone =
        if (tb != null && tb.zone == DockZone.Hidden) {
          tb.lastDockedZone.takeIf { it != DockZone.Hidden && it != DockZone.Floating } ?: DockZone.Left
        } else {
          tb?.zone ?: DockZone.Left
        }
      val nextPanels =
        if (tb != null) state.panelStates + (StudioPanelId.Toolbox to tb.copy(zone = targetZone))
        else state.panelStates
      state.copy(
        panelStates = nextPanels,
        toolboxTab = ToolboxTab.CreatorStore,
        toolboxCategory = ToolboxCategory.Plugins,
      )
    }
    searchCreatorStore()
  }

  fun selectToolboxTab(tab: ToolboxTab) {
    _uiState.update { it.copy(toolboxTab = tab) }
    if (tab == ToolboxTab.CreatorStore && _uiState.value.toolboxCatalogItems.isEmpty()) {
      searchCreatorStore()
    }
  }

  fun selectToolboxCategory(category: ToolboxCategory) {
    _uiState.update { it.copy(toolboxCategory = category) }
    if (_uiState.value.toolboxTab == ToolboxTab.CreatorStore) {
      searchCreatorStore()
    }
  }

  fun selectToolboxPriceFilter(filter: ToolboxPriceFilter) {
    _uiState.update { it.copy(toolboxPriceFilter = filter) }
    if (_uiState.value.toolboxTab == ToolboxTab.CreatorStore) {
      searchCreatorStore()
    }
  }

  fun updateToolboxSearchQuery(query: String) {
    _uiState.update { it.copy(toolboxSearchQuery = query) }
  }

  fun searchCreatorStore() {
    val state = _uiState.value
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isLoadingToolboxCatalog = true,
          toolboxStatusMessage = null,
          toolboxStatusIsError = false,
        )
      }
      val res =
        toolboxApi.searchMarketplace(
          query = state.toolboxSearchQuery,
          category = state.toolboxCategory,
          priceFilter = state.toolboxPriceFilter,
          accessToken = state.activeAccount?.accessToken,
          openCloudApiKey = state.settings.openCloudApiKey.ifBlank { null },
        )
      _uiState.update {
        it.copy(
          toolboxCatalogItems = res.items,
          isLoadingToolboxCatalog = false,
          toolboxStatusMessage = res.statusMessage,
          toolboxStatusIsError = res.isError,
        )
      }
    }
  }

  fun selectToolboxCatalogItem(item: ToolboxCatalogItem) {
    val state = _uiState.value
    val account = state.activeAccount
    val apiKey = state.settings.openCloudApiKey.ifBlank { null }

    when (item.category) {
      ToolboxCategory.Images -> {
        val texUrl = "rbxassetid://${item.assetId}"
        val root = state.document.rootServices
        val sel = DataModelTreeOps.findById(root, state.selectedInstanceId)
        val decal =
          RobloxInstance(
            className = "Decal",
            name = item.name,
            attributes = mapOf("Face" to "Top", "Texture" to texUrl),
          )
        if (sel != null && sel.isBasePart) {
          val updated = DataModelTreeOps.addChild(root, sel.id, decal)
          commitTreeChange(updated, "Applied Decal ${item.name} ($texUrl) to ${sel.name}")
          _uiState.update {
            it.copy(
              selectedInstanceId = decal.id,
              selectedInstanceIds = setOf(decal.id),
              expandedNodeIds = it.expandedNodeIds + sel.id,
            )
          }
        } else {
          val target = state.camera.target
          val part =
            PlaceTemplates.createDefaultInstance("Part").copy(
              name = item.name,
              position = Vector3(target.x, 0.5f, target.z),
              children = listOf(decal),
            )
          val updated = DataModelTreeOps.addChild(root, "SVC_Workspace", part)
          commitTreeChange(updated, "Inserted Image Decal \"${item.name}\" ($texUrl)")
          _uiState.update {
            it.copy(
              selectedInstanceId = part.id,
              selectedInstanceIds = setOf(part.id),
              expandedNodeIds = it.expandedNodeIds + "SVC_Workspace" + part.id,
            )
          }
        }
        showToast("Inserted ${item.name}")
        return
      }

      ToolboxCategory.Audio -> {
        val sndUrl = "rbxassetid://${item.assetId}"
        val root = state.document.rootServices
        val sel = DataModelTreeOps.findById(root, state.selectedInstanceId)
        val parentId = if (sel != null && !sel.isService) sel.id else "SVC_SoundService"
        val sound =
          PlaceTemplates.createDefaultInstance("Sound").copy(
            name = item.name,
            attributes = mapOf("SoundId" to sndUrl, "Volume" to "0.5", "Looped" to "false"),
          )
        val updated = DataModelTreeOps.addChild(root, parentId, sound)
        commitTreeChange(updated, "Inserted Audio \"${item.name}\" ($sndUrl)")
        _uiState.update {
          it.copy(
            selectedInstanceId = sound.id,
            selectedInstanceIds = setOf(sound.id),
            expandedNodeIds = it.expandedNodeIds + parentId,
          )
        }
        showToast("Inserted Audio: ${item.name}")
        return
      }

      ToolboxCategory.Plugins -> {
        viewModelScope.launch {
          _uiState.update { it.copy(loadingMessage = "Downloading plugin ${item.name}...") }
          val dlRes = toolboxApi.downloadAssetBytes(item.assetId, account?.accessToken, apiKey)
          dlRes
            .onSuccess { bytes ->
              val parsedRes = repository.parseModelFromBytes(bytes, "${item.name}.rbxm")
              _uiState.update { it.copy(loadingMessage = null) }
              parsedRes
                .onSuccess { parsedRoot ->
                  val src = parsedRoot.attributes["Source"].orEmpty()
                  val plugin =
                    InstalledPlugin(
                      id = "PLG_${item.assetId}",
                      name = item.name,
                      sourceLabel = "rbxassetid://${item.assetId}",
                      enabled = true,
                      ribbonLabel = item.name.take(12),
                      assetId = item.assetId,
                      sourceCode = src,
                      rootInstances = listOf(parsedRoot),
                    )
                  installAndMountPlugin(plugin)
                  showToast("Installed plugin: ${plugin.name}")
                }
                .onFailure { err ->
                  logOutput("Failed to parse plugin ${item.name}: ${err.message}", OutputLogLevel.Error)
                  showToast(err.message ?: "Unable to parse plugin package")
                }
            }
            .onFailure { err ->
              _uiState.update { it.copy(loadingMessage = null) }
              logOutput("Plugin download failed (${item.name}): ${err.message}", OutputLogLevel.Warning)
              showToast(err.message ?: "Unable to download plugin")
            }
        }
        return
      }

      ToolboxCategory.Models, ToolboxCategory.Meshes -> {
        viewModelScope.launch {
          _uiState.update { it.copy(loadingMessage = "Downloading ${item.name}...") }
          val dlRes = toolboxApi.downloadAssetBytes(item.assetId, account?.accessToken, apiKey)
          dlRes
            .onSuccess { bytes ->
              val parsedRes = repository.parseModelFromBytes(bytes, "${item.name}.rbxm")
              _uiState.update { it.copy(loadingMessage = null) }
              parsedRes
                .onSuccess { parsed ->
                  val target = _uiState.value.camera.target
                  val positioned =
                    if (parsed.isBasePart) {
                      parsed.copy(position = Vector3(target.x, parsed.size.y * 0.5f, target.z))
                    } else {
                      parsed
                    }
                  val updated =
                    DataModelTreeOps.addChild(_uiState.value.document.rootServices, "SVC_Workspace", positioned)
                  commitTreeChange(updated, "Inserted Creator Store asset \"${positioned.name}\" (rbxassetid://${item.assetId})")
                  _uiState.update {
                    it.copy(
                      selectedInstanceId = positioned.id,
                      selectedInstanceIds = setOf(positioned.id),
                      expandedNodeIds = it.expandedNodeIds + "SVC_Workspace" + positioned.id,
                    )
                  }
                  showToast("Inserted ${positioned.name}")
                }
                .onFailure { err ->
                  if (item.category == ToolboxCategory.Meshes) {
                    val target = _uiState.value.camera.target
                    val meshPart =
                      PlaceTemplates.createDefaultInstance("MeshPart").copy(
                        name = item.name,
                        position = Vector3(target.x, 2f, target.z),
                        attributes = mapOf("MeshId" to "rbxassetid://${item.assetId}"),
                      )
                    val updated =
                      DataModelTreeOps.addChild(_uiState.value.document.rootServices, "SVC_Workspace", meshPart)
                    commitTreeChange(updated, "Inserted MeshPart \"${item.name}\" (rbxassetid://${item.assetId})")
                    _uiState.update {
                      it.copy(
                        selectedInstanceId = meshPart.id,
                        selectedInstanceIds = setOf(meshPart.id),
                        expandedNodeIds = it.expandedNodeIds + "SVC_Workspace",
                      )
                    }
                    showToast("Inserted MeshPart ${item.name}")
                  } else {
                    logOutput("Failed to parse ${item.name}: ${err.message}", OutputLogLevel.Warning)
                    showToast(err.message ?: "Unable to parse Creator Store asset")
                  }
                }
            }
            .onFailure { err ->
              _uiState.update { it.copy(loadingMessage = null) }
              logOutput("AssetDelivery failed (${item.name}): ${err.message}", OutputLogLevel.Warning)
              showToast(err.message ?: "Unable to download asset")
            }
        }
      }
    }
  }

  // Plugins & DockWidgetPluginGui Execution
  private fun installAndMountPlugin(plugin: InstalledPlugin) {
    _uiState.update { state ->
      val deduped = state.installedPlugins.filterNot { it.id == plugin.id }
      state.copy(
        installedPlugins = deduped + plugin,
        showInstallPluginRobloxDialog = false,
      )
    }
    if (plugin.enabled) {
      luauEngine.mountPluginInstanceTree(
        pluginId = plugin.id,
        pluginName = plugin.name,
        roots = plugin.rootInstances,
        fallbackSource = plugin.sourceCode.ifBlank { null },
      )
    }
    logOutput("Installed plugin \"${plugin.name}\" (${plugin.sourceLabel})", OutputLogLevel.Info)
  }

  fun installPluginFromRoblox(idOrUrl: String) {
    val clean = idOrUrl.trim()
    val numericId = RobloxToolboxApi.extractAssetId(clean)
    if (numericId == null) {
      showToast("Enter a numeric Roblox Plugin ID or Creator Store URL")
      return
    }
    val state = _uiState.value
    viewModelScope.launch {
      _uiState.update { it.copy(loadingMessage = "Fetching plugin $numericId...") }
      val info = toolboxApi.fetchSingleAssetById(numericId).getOrNull()
      val pluginName = info?.name ?: "Plugin_$numericId"
      val dlRes =
        toolboxApi.downloadAssetBytes(
          assetId = numericId,
          accessToken = state.activeAccount?.accessToken,
          openCloudKey = state.settings.openCloudApiKey.ifBlank { null },
        )
      dlRes
        .onSuccess { bytes ->
          val parsed = repository.parseModelFromBytes(bytes, "$pluginName.rbxm")
          _uiState.update { it.copy(loadingMessage = null) }
          parsed
            .onSuccess { inst ->
              val plugin =
                InstalledPlugin(
                  id = "PLG_$numericId",
                  name = pluginName,
                  sourceLabel = "rbxassetid://$numericId",
                  enabled = true,
                  ribbonLabel = pluginName.take(12),
                  assetId = numericId,
                  sourceCode = inst.attributes["Source"].orEmpty(),
                  rootInstances = listOf(inst),
                )
              installAndMountPlugin(plugin)
              showToast("Installed plugin: $pluginName")
            }
            .onFailure { err ->
              logOutput("Plugin $numericId parse failed: ${err.message}", OutputLogLevel.Warning)
              showToast(err.message ?: "Unable to parse plugin $numericId")
            }
        }
        .onFailure { err ->
          _uiState.update { it.copy(loadingMessage = null) }
          logOutput("Plugin $numericId download failed: ${err.message}", OutputLogLevel.Warning)
          showToast(err.message ?: "Unable to download plugin $numericId")
        }
    }
  }

  fun installPluginFromFile(uri: Uri, displayName: String) {
    viewModelScope.launch {
      repository.readModelFromUri(uri, displayName)
        .onSuccess { inst ->
          val plugin =
            InstalledPlugin(
              id = "PLG_FILE_${inst.id}",
              name = inst.name,
              sourceLabel = displayName,
              enabled = true,
              ribbonLabel = inst.name.take(12),
              sourceCode = inst.attributes["Source"].orEmpty(),
              rootInstances = listOf(inst),
            )
          installAndMountPlugin(plugin)
          showToast("Installed plugin: ${plugin.name}")
        }
        .onFailure { err ->
          showToast(err.message ?: "Unable to load plugin file")
        }
    }
  }

  fun togglePluginEnabled(pluginId: String) {
    var toggledTarget: InstalledPlugin? = null
    _uiState.update { state ->
      val updatedPlugins =
        state.installedPlugins.map { p ->
          if (p.id == pluginId) {
            val next = p.copy(enabled = !p.enabled)
            toggledTarget = next
            next
          } else {
            p
          }
        }
      val nextButtons =
        if (toggledTarget?.enabled == false) state.pluginToolbarButtons.filterNot { it.pluginId == pluginId }
        else state.pluginToolbarButtons
      val nextWidgets =
        if (toggledTarget?.enabled == false) state.pluginDockWidgets.filterNot { it.pluginId == pluginId }
        else state.pluginDockWidgets
      state.copy(
        installedPlugins = updatedPlugins,
        pluginToolbarButtons = nextButtons,
        pluginDockWidgets = nextWidgets,
      )
    }
    val plugin = toggledTarget ?: return
    if (plugin.enabled) {
      luauEngine.mountPluginInstanceTree(
        pluginId = plugin.id,
        pluginName = plugin.name,
        roots = plugin.rootInstances,
        fallbackSource = plugin.sourceCode.ifBlank { null },
      )
      logOutput("Enabled plugin \"${plugin.name}\"", OutputLogLevel.Info)
    } else {
      luauEngine.unmountPlugin(pluginId)
      logOutput("Disabled plugin \"${plugin.name}\"", OutputLogLevel.Info)
    }
  }

  fun removePlugin(pluginId: String) {
    luauEngine.unmountPlugin(pluginId)
    _uiState.update { state ->
      state.copy(
        installedPlugins = state.installedPlugins.filterNot { it.id == pluginId },
        pluginToolbarButtons = state.pluginToolbarButtons.filterNot { it.pluginId == pluginId },
        pluginDockWidgets = state.pluginDockWidgets.filterNot { it.pluginId == pluginId },
      )
    }
    showToast("Plugin uninstalled")
  }

  fun reloadPlugins() {
    val active = _uiState.value.installedPlugins.filter { it.enabled }
    _uiState.update { it.copy(pluginToolbarButtons = emptyList(), pluginDockWidgets = emptyList()) }
    for (p in _uiState.value.installedPlugins) {
      luauEngine.unmountPlugin(p.id)
    }
    for (p in active) {
      luauEngine.mountPluginInstanceTree(
        pluginId = p.id,
        pluginName = p.name,
        roots = p.rootInstances,
        fallbackSource = p.sourceCode.ifBlank { null },
      )
    }
    logOutput("PluginService: Reloaded ${active.size} active plugin(s).", OutputLogLevel.Info)
    showToast("Reloaded ${active.size} plugin(s)")
  }

  fun runInstalledPlugin(plugin: InstalledPlugin) {
    val firstBtn = _uiState.value.pluginToolbarButtons.firstOrNull { it.pluginId == plugin.id }
    if (firstBtn != null) {
      clickPluginToolbarButton(plugin.id, firstBtn.buttonId)
      return
    }
    preLuauWaypointSnapshot = _uiState.value.document.rootServices
    luauEngine.mountPluginInstanceTree(
      pluginId = plugin.id,
      pluginName = plugin.name,
      roots = plugin.rootInstances,
      fallbackSource = plugin.sourceCode.ifBlank { null },
    )
    finalizeLuauUndoIfNeeded("Ran plugin ${plugin.name}")
    _uiState.update { state ->
      state.copy(
        installedPlugins =
          state.installedPlugins.map {
            if (it.id == plugin.id) it.copy(actionCount = it.actionCount + 1) else it
          }
      )
    }
  }

  fun clickPluginToolbarButton(pluginId: String, buttonId: String) {
    preLuauWaypointSnapshot = _uiState.value.document.rootServices
    luauEngine.fireToolbarButtonClick(pluginId, buttonId)
    finalizeLuauUndoIfNeeded("Plugin $buttonId")
    _uiState.update { state ->
      state.copy(
        installedPlugins =
          state.installedPlugins.map {
            if (it.id == pluginId) it.copy(actionCount = it.actionCount + 1) else it
          }
      )
    }
  }

  fun movePluginWidget(widgetId: String, dx: Float, dy: Float) {
    _uiState.update { state ->
      state.copy(
        pluginDockWidgets =
          state.pluginDockWidgets.map { w ->
            if (w.widgetId == widgetId) {
              w.copy(
                floatX = (w.floatX + dx).coerceAtLeast(0f),
                floatY = (w.floatY + dy).coerceAtLeast(0f),
              )
            } else {
              w
            }
          }
      )
    }
  }

  fun resizePluginWidget(widgetId: String, dwDp: Float, dhDp: Float) {
    _uiState.update { state ->
      state.copy(
        pluginDockWidgets =
          state.pluginDockWidgets.map { w ->
            if (w.widgetId == widgetId) {
              w.copy(
                floatWidthDp = (w.floatWidthDp + dwDp).coerceIn(180f, 480f),
                floatHeightDp = (w.floatHeightDp + dhDp).coerceIn(160f, 520f),
              )
            } else {
              w
            }
          }
      )
    }
  }

  fun setPluginWidgetEnabled(widgetId: String, enabled: Boolean) {
    luauEngine.setWidgetEnabled(widgetId, enabled)
    _uiState.update { state ->
      state.copy(
        pluginDockWidgets =
          state.pluginDockWidgets.map { w ->
            if (w.widgetId == widgetId) w.copy(enabled = enabled) else w
          }
      )
    }
  }

  fun invokePluginWidgetButton(instanceId: String) {
    preLuauWaypointSnapshot = _uiState.value.document.rootServices
    luauEngine.fireGuiButtonClick(instanceId)
    finalizeLuauUndoIfNeeded("Plugin UI Action")
  }

  fun updatePluginWidgetText(instanceId: String, newText: String) {
    luauEngine.updateWidgetGuiText(instanceId, newText)
  }

  fun showToast(message: String) = _uiState.update { it.copy(toastMessage = message) }

  fun dismissToast() = _uiState.update { it.copy(toastMessage = null) }

  private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
