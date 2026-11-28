package com.example.data

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.engine.GameAvatarType
import com.example.engine.PlaceDocument
import com.example.engine.PlaceTemplateType
import com.example.engine.PlaceTemplates
import com.example.engine.RbxFileCodec
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val Context.studioDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "mobile_studio_prefs")

/**
 * Persists recent places, saved local .rbxlx projects, active Roblox account,
 * and Studio settings using Jetpack DataStore and app internal storage.
 */
class StudioRepository(private val context: Context) {

  private object Keys {
    val RECENT_PLACES_JSON = stringPreferencesKey("recent_places_json")
    val ACCOUNTS_JSON = stringPreferencesKey("accounts_json")
    val ACTIVE_USER_ID = longPreferencesKey("active_user_id")
    val SHOW_SHADOWS = booleanPreferencesKey("show_shadows")
    val SNAP_MOVE_ENABLED = booleanPreferencesKey("snap_move_enabled")
    val SNAP_MOVE_STUDS = floatPreferencesKey("snap_move_studs")
    val SNAP_ROTATE_ENABLED = booleanPreferencesKey("snap_rotate_enabled")
    val SNAP_ROTATE_DEG = floatPreferencesKey("snap_rotate_deg")
    val COLLISIONS_ENABLED = booleanPreferencesKey("collisions_enabled")
    val SELECT_MODELS_WHOLE = booleanPreferencesKey("select_models_whole")
    val FLY_SPEED = floatPreferencesKey("fly_speed")
    val AUTO_SAVE = booleanPreferencesKey("auto_save")
    val PLAYTEST_AVATAR_MODE = stringPreferencesKey("playtest_avatar_mode")
    val PLAYTEST_AVATAR_RIG = stringPreferencesKey("playtest_avatar_rig")
    val OAUTH_CLIENT_ID = stringPreferencesKey("oauth_client_id")
  }

  private val placesDir: File
    get() = File(context.filesDir, "places").apply { if (!exists()) mkdirs() }

  val recentPlacesFlow: Flow<List<RecentPlaceEntry>> =
    context.studioDataStore.data.map { prefs ->
      parseRecents(prefs[Keys.RECENT_PLACES_JSON])
    }

  val accountsFlow: Flow<List<RobloxAccountProfile>> =
    context.studioDataStore.data.map { prefs ->
      parseAccounts(prefs[Keys.ACCOUNTS_JSON])
    }

  val activeUserIdFlow: Flow<Long?> =
    context.studioDataStore.data.map { prefs ->
      prefs[Keys.ACTIVE_USER_ID]?.takeIf { it > 0L }
    }

  val settingsFlow: Flow<StudioSettingsState> =
    context.studioDataStore.data.map { prefs ->
      StudioSettingsState(
        showShadows = prefs[Keys.SHOW_SHADOWS] ?: true,
        gridSnapMoveEnabled = prefs[Keys.SNAP_MOVE_ENABLED] ?: true,
        gridSnapMoveStuds = prefs[Keys.SNAP_MOVE_STUDS] ?: 1.0f,
        gridSnapRotateEnabled = prefs[Keys.SNAP_ROTATE_ENABLED] ?: true,
        gridSnapRotateDegrees = prefs[Keys.SNAP_ROTATE_DEG] ?: 15.0f,
        collisionsEnabled = prefs[Keys.COLLISIONS_ENABLED] ?: true,
        selectModelsWhole = prefs[Keys.SELECT_MODELS_WHOLE] ?: true,
        flySpeedMultiplier = prefs[Keys.FLY_SPEED] ?: 1.0f,
        autoSaveEnabled = prefs[Keys.AUTO_SAVE] ?: true,
        playtestAvatarMode = prefs[Keys.PLAYTEST_AVATAR_MODE] ?: "My avatar",
        playtestAvatarRig =
          runCatching {
            GameAvatarType.valueOf(prefs[Keys.PLAYTEST_AVATAR_RIG] ?: "R15")
          }.getOrDefault(GameAvatarType.R15),
        oauthClientId = prefs[Keys.OAUTH_CLIENT_ID] ?: "",
      )
    }

  suspend fun updateSettings(transform: (StudioSettingsState) -> StudioSettingsState) {
    context.studioDataStore.edit { prefs ->
      val current =
        StudioSettingsState(
          showShadows = prefs[Keys.SHOW_SHADOWS] ?: true,
          gridSnapMoveEnabled = prefs[Keys.SNAP_MOVE_ENABLED] ?: true,
          gridSnapMoveStuds = prefs[Keys.SNAP_MOVE_STUDS] ?: 1.0f,
          gridSnapRotateEnabled = prefs[Keys.SNAP_ROTATE_ENABLED] ?: true,
          gridSnapRotateDegrees = prefs[Keys.SNAP_ROTATE_DEG] ?: 15.0f,
          collisionsEnabled = prefs[Keys.COLLISIONS_ENABLED] ?: true,
          selectModelsWhole = prefs[Keys.SELECT_MODELS_WHOLE] ?: true,
          flySpeedMultiplier = prefs[Keys.FLY_SPEED] ?: 1.0f,
          autoSaveEnabled = prefs[Keys.AUTO_SAVE] ?: true,
          playtestAvatarMode = prefs[Keys.PLAYTEST_AVATAR_MODE] ?: "My avatar",
          playtestAvatarRig =
            runCatching {
              GameAvatarType.valueOf(prefs[Keys.PLAYTEST_AVATAR_RIG] ?: "R15")
            }.getOrDefault(GameAvatarType.R15),
          oauthClientId = prefs[Keys.OAUTH_CLIENT_ID] ?: "",
        )
      val next = transform(current)
      prefs[Keys.SHOW_SHADOWS] = next.showShadows
      prefs[Keys.SNAP_MOVE_ENABLED] = next.gridSnapMoveEnabled
      prefs[Keys.SNAP_MOVE_STUDS] = next.gridSnapMoveStuds
      prefs[Keys.SNAP_ROTATE_ENABLED] = next.gridSnapRotateEnabled
      prefs[Keys.SNAP_ROTATE_DEG] = next.gridSnapRotateDegrees
      prefs[Keys.COLLISIONS_ENABLED] = next.collisionsEnabled
      prefs[Keys.SELECT_MODELS_WHOLE] = next.selectModelsWhole
      prefs[Keys.FLY_SPEED] = next.flySpeedMultiplier
      prefs[Keys.AUTO_SAVE] = next.autoSaveEnabled
      prefs[Keys.PLAYTEST_AVATAR_MODE] = next.playtestAvatarMode
      prefs[Keys.PLAYTEST_AVATAR_RIG] = next.playtestAvatarRig.name
      prefs[Keys.OAUTH_CLIENT_ID] = next.oauthClientId
    }
  }

  suspend fun addOrSelectAccount(account: RobloxAccountProfile) {
    context.studioDataStore.edit { prefs ->
      val existing = parseAccounts(prefs[Keys.ACCOUNTS_JSON]).toMutableList()
      existing.removeAll { it.userId == account.userId || it.username.equals(account.username, true) }
      existing.add(0, account)
      prefs[Keys.ACCOUNTS_JSON] = encodeAccounts(existing)
      prefs[Keys.ACTIVE_USER_ID] = account.userId
    }
  }

  suspend fun setActiveGuest() {
    context.studioDataStore.edit { prefs ->
      prefs.remove(Keys.ACTIVE_USER_ID)
    }
  }

  suspend fun selectAccount(userId: Long) {
    context.studioDataStore.edit { prefs ->
      prefs[Keys.ACTIVE_USER_ID] = userId
    }
  }

  suspend fun recordRecentPlace(entry: RecentPlaceEntry) {
    context.studioDataStore.edit { prefs ->
      val current = parseRecents(prefs[Keys.RECENT_PLACES_JSON]).toMutableList()
      current.removeAll { it.id == entry.id || (entry.filePath != null && it.filePath == entry.filePath) }
      current.add(0, entry)
      prefs[Keys.RECENT_PLACES_JSON] = encodeRecents(current.take(25))
    }
  }

  suspend fun removeRecentPlace(id: String) {
    context.studioDataStore.edit { prefs ->
      val current = parseRecents(prefs[Keys.RECENT_PLACES_JSON]).filterNot { it.id == id }
      prefs[Keys.RECENT_PLACES_JSON] = encodeRecents(current)
    }
  }

  suspend fun savePlaceToInternalStorage(doc: PlaceDocument): File =
    withContext(Dispatchers.IO) {
      val safeName =
        doc.title.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "Place" }
      val target =
        doc.filePath?.let(::File)?.takeIf { it.parentFile?.absolutePath == placesDir.absolutePath }
          ?: File(placesDir, "${safeName}_${doc.id.take(6)}.rbxlx")
      val xml = RbxFileCodec.serializePlaceToXml(doc)
      target.writeText(xml, Charsets.UTF_8)
      target
    }

  suspend fun listSavedLocalPlaces(): List<CloudPlaceItem> =
    withContext(Dispatchers.IO) {
      val fmt = SimpleDateFormat("MMM d, yyyy", Locale.US)
      placesDir
        .listFiles { f -> f.isFile && (f.name.endsWith(".rbxlx") || f.name.endsWith(".rbxl")) }
        ?.sortedByDescending { it.lastModified() }
        ?.map { file ->
          val cleanTitle = file.nameWithoutExtension.substringBeforeLast("_")
          CloudPlaceItem(
            id = "LOCAL_${file.name}",
            name = cleanTitle,
            ownerLabel = "This Device",
            updatedLabel = "Updated ${fmt.format(Date(file.lastModified()))}",
            avatarType = GameAvatarType.R15,
            localFilePath = file.absolutePath,
          )
        }
        ?: emptyList()
    }

  suspend fun readPlaceFromUri(uri: Uri, displayName: String): Pair<PlaceDocument, RbxFileCodec.LoadResult> =
    withContext(Dispatchers.IO) {
      val bytes =
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
          ?: return@withContext (
            PlaceDocument(title = displayName) to
              RbxFileCodec.LoadResult.Error("Unable to open file stream.")
          )
      val result = RbxFileCodec.loadPlace(bytes, displayName)
      val cleanTitle = displayName.substringBeforeLast(".").ifBlank { "Opened Place" }
      val doc =
        when (result) {
          is RbxFileCodec.LoadResult.Success ->
            PlaceDocument(
              title = cleanTitle,
              templateType = PlaceTemplateType.EmptyPlace,
              rootServices = result.services,
            )
          is RbxFileCodec.LoadResult.Error ->
            PlaceDocument(
              title = cleanTitle,
              rootServices = PlaceTemplates.create(PlaceTemplateType.Baseplate),
            )
        }
      doc to result
    }

  suspend fun readPlaceFromFile(filePath: String, title: String): Pair<PlaceDocument, RbxFileCodec.LoadResult> =
    withContext(Dispatchers.IO) {
      val file = File(filePath)
      if (!file.exists()) {
        return@withContext PlaceDocument(title = title) to
          RbxFileCodec.LoadResult.Error("File no longer exists at $filePath")
      }
      val bytes = file.readBytes()
      val result = RbxFileCodec.loadPlace(bytes, file.name)
      val doc =
        when (result) {
          is RbxFileCodec.LoadResult.Success ->
            PlaceDocument(
              title = title,
              rootServices = result.services,
              filePath = file.absolutePath,
              lastModifiedEpochMs = file.lastModified(),
            )
          is RbxFileCodec.LoadResult.Error ->
            PlaceDocument(title = title, filePath = file.absolutePath)
        }
      doc to result
    }

  suspend fun exportPlaceToUri(uri: Uri, doc: PlaceDocument): Result<Unit> =
    withContext(Dispatchers.IO) {
      try {
        val xml = RbxFileCodec.serializePlaceToXml(doc)
        context.contentResolver.openOutputStream(uri)?.use { out ->
          out.write(xml.toByteArray(Charsets.UTF_8))
        } ?: return@withContext Result.failure(IllegalStateException("Could not open output stream"))
        Result.success(Unit)
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  suspend fun exportSelectionToUri(uri: Uri, instance: com.example.engine.RobloxInstance): Result<Unit> =
    withContext(Dispatchers.IO) {
      try {
        val xml = RbxFileCodec.serializeInstancesToXml(listOf(instance))
        context.contentResolver.openOutputStream(uri)?.use { out ->
          out.write(xml.toByteArray(Charsets.UTF_8))
        } ?: return@withContext Result.failure(IllegalStateException("Could not open output stream"))
        Result.success(Unit)
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  suspend fun readModelFromUri(uri: Uri, displayName: String): Result<com.example.engine.RobloxInstance> =
    withContext(Dispatchers.IO) {
      try {
        val bytes =
          context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return@withContext Result.failure(IllegalStateException("Unable to read file stream."))
        val cleanName = displayName.substringBeforeLast(".").ifBlank { "ImportedModel" }
        if (displayName.endsWith(".lua", true) || displayName.endsWith(".luau", true)) {
          val scriptText = String(bytes, Charsets.UTF_8)
          return@withContext Result.success(
            com.example.engine.RobloxInstance(
              className = "Script",
              name = cleanName,
              attributes = mapOf("Source" to scriptText),
            )
          )
        }
        when (val res = RbxFileCodec.loadPlace(bytes, displayName)) {
          is RbxFileCodec.LoadResult.Success -> {
            val ws = com.example.engine.DataModelTreeOps.findService(res.services, "Workspace")
            val candidate =
              ws?.children?.firstOrNull { it.className != "Camera" && it.className != "Terrain" }
                ?: com.example.engine.RobloxInstance(
                  className = "Model",
                  name = cleanName,
                  children = ws?.children?.filter { it.className != "Camera" && it.className != "Terrain" } ?: emptyList(),
                )
            Result.success(candidate.copy(name = cleanName))
          }
          is RbxFileCodec.LoadResult.Error -> Result.failure(IllegalStateException(res.message))
        }
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  private fun parseRecents(json: String?): List<RecentPlaceEntry> {
    if (json.isNullOrBlank()) return emptyList()
    return try {
      val arr = JSONArray(json)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.getJSONObject(i)
          val tpl =
            runCatching { PlaceTemplateType.valueOf(o.optString("templateType", "Baseplate")) }
              .getOrDefault(PlaceTemplateType.Baseplate)
          add(
            RecentPlaceEntry(
              id = o.getString("id"),
              title = o.getString("title"),
              subtitle = o.optString("subtitle", "Baseplate"),
              templateType = tpl,
              filePath = o.optString("filePath").takeIf { it.isNotBlank() },
              updatedEpochMs = o.optLong("updatedEpochMs", System.currentTimeMillis()),
            )
          )
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun encodeRecents(list: List<RecentPlaceEntry>): String {
    val arr = JSONArray()
    for (item in list) {
      arr.put(
        JSONObject()
          .put("id", item.id)
          .put("title", item.title)
          .put("subtitle", item.subtitle)
          .put("templateType", item.templateType.name)
          .put("filePath", item.filePath ?: "")
          .put("updatedEpochMs", item.updatedEpochMs)
      )
    }
    return arr.toString()
  }

  private fun parseAccounts(json: String?): List<RobloxAccountProfile> {
    if (json.isNullOrBlank()) return emptyList()
    return try {
      val arr = JSONArray(json)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.getJSONObject(i)
          add(
            RobloxAccountProfile(
              userId = o.getLong("userId"),
              username = o.getString("username"),
              displayName = o.getString("displayName"),
              avatarUrl = o.optString("avatarUrl").takeIf { it.isNotBlank() },
              isVerifiedOnline = o.optBoolean("isVerifiedOnline", false),
              accessToken = o.optString("accessToken").takeIf { it.isNotBlank() },
              isOAuthAuthenticated = o.optBoolean("isOAuthAuthenticated", false),
            )
          )
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun encodeAccounts(list: List<RobloxAccountProfile>): String {
    val arr = JSONArray()
    for (acc in list) {
      arr.put(
        JSONObject()
          .put("userId", acc.userId)
          .put("username", acc.username)
          .put("displayName", acc.displayName)
          .put("avatarUrl", acc.avatarUrl ?: "")
          .put("isVerifiedOnline", acc.isVerifiedOnline)
          .put("accessToken", acc.accessToken ?: "")
          .put("isOAuthAuthenticated", acc.isOAuthAuthenticated)
      )
    }
    return arr.toString()
  }
}
