package com.example.data

import com.example.engine.BrickColor
import com.example.engine.Color3
import com.example.engine.GameAvatarType
import com.example.engine.PlaceTemplateType
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class RobloxAvatarAppearance(
  val headColor: Color3 = BrickColor.BrightYellow.color3,
  val torsoColor: Color3 = BrickColor.BrightBlue.color3,
  val leftArmColor: Color3 = BrickColor.BrightYellow.color3,
  val rightArmColor: Color3 = BrickColor.BrightYellow.color3,
  val leftLegColor: Color3 = BrickColor.BrightGreen.color3,
  val rightLegColor: Color3 = BrickColor.BrightGreen.color3,
  val preferredRigType: GameAvatarType? = null,
  val accessoryNames: List<String> = emptyList(),
  val hasShirtOrPants: Boolean = false,
)

/**
 * Integrates with real Roblox APIs:
 * - Users v1 (username lookup)
 * - Avatar v1 (real user avatar body colors, rig type & accessories)
 * - Thumbnails v1 (avatar headshots + universe game icons)
 * - Games v2 & Groups v2 (user games & group games)
 * - Develop v2 / Open Cloud v1 (universe avatar config, place AssetDelivery download & upload)
 */
class RobloxAccountApi {

  private val client = OkHttpClient()
  private val jsonMedia = "application/json; charset=utf-8".toMediaType()
  private val binaryMedia = "application/octet-stream".toMediaType()

  suspend fun lookupUserByUsername(username: String): Result<RobloxAccountProfile> =
    withContext(Dispatchers.IO) {
      val clean = username.trim().removePrefix("@")
      if (clean.isEmpty()) {
        return@withContext Result.failure(IllegalArgumentException("Enter a Roblox username."))
      }

      try {
        val bodyJson =
          JSONObject()
            .put("usernames", JSONArray().put(clean))
            .put("excludeBannedUsers", true)
            .toString()

        val req =
          Request.Builder()
            .url("https://users.roblox.com/v1/usernames/users")
            .post(bodyJson.toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) {
            return@withContext Result.failure(IOException("Roblox API returned HTTP ${resp.code}"))
          }
          val raw = resp.body?.string().orEmpty()
          val data = JSONObject(raw).optJSONArray("data")
          if (data == null || data.length() == 0) {
            return@withContext Result.failure(
              IllegalArgumentException("Roblox user @$clean not found.")
            )
          }
          val userObj = data.getJSONObject(0)
          val id = userObj.getLong("id")
          val resolvedName = userObj.getString("name")
          val displayName = userObj.optString("displayName", resolvedName)
          val avatarUrl = fetchAvatarHeadshotPublic(id)
          Result.success(
            RobloxAccountProfile(
              userId = id,
              username = resolvedName,
              displayName = displayName,
              avatarUrl = avatarUrl,
              isVerifiedOnline = true,
            )
          )
        }
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  fun fetchAvatarHeadshotPublic(userId: Long): String? {
    return try {
      val url =
        "https://thumbnails.roblox.com/v1/users/avatar-headshot?userIds=$userId&size=150x150&format=Png&isCircular=false"
      val req = Request.Builder().url(url).get().build()
      client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return null
        val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data")
        if (arr != null && arr.length() > 0) {
          arr.getJSONObject(0).optString("imageUrl").takeIf { it.isNotBlank() }
        } else {
          null
        }
      }
    } catch (_: Exception) {
      null
    }
  }

  suspend fun fetchUserAvatarAppearance(userId: Long): RobloxAvatarAppearance? =
    withContext(Dispatchers.IO) {
      if (userId <= 0L) return@withContext null
      try {
        val req =
          Request.Builder()
            .url("https://avatar.roblox.com/v1/users/$userId/avatar")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) return@withContext null
          val obj = JSONObject(resp.body?.string().orEmpty())
          val bodyColor3s = obj.optJSONObject("bodyColor3s")
          val bodyColors = obj.optJSONObject("bodyColors")

          fun resolveColor(hexKey: String, idKey: String, fallback: Color3): Color3 {
            val hex = bodyColor3s?.optString(hexKey)?.trim().orEmpty()
            if (hex.isNotEmpty()) {
              Color3.fromHex(if (hex.startsWith("#")) hex else "#$hex")?.let { return it }
            }
            val bcId = bodyColors?.optInt(idKey, -1) ?: -1
            if (bcId > 0) {
              return BrickColor.fromId(bcId).color3
            }
            return fallback
          }

          val rig =
            when (obj.optString("playerAvatarType")) {
              "R6" -> GameAvatarType.R6
              "R15" -> GameAvatarType.R15
              else -> null
            }

          val assets = obj.optJSONArray("assets")
          val accNames = mutableListOf<String>()
          var hasClothing = false
          if (assets != null) {
            for (i in 0 until assets.length()) {
              val a = assets.optJSONObject(i) ?: continue
              val typeName = a.optJSONObject("assetType")?.optString("name").orEmpty()
              val aName = a.optString("name").orEmpty()
              if (typeName.contains("Accessory", ignoreCase = true) || typeName.equals("Hat", ignoreCase = true) || typeName.equals("HairAccessory", ignoreCase = true)) {
                if (aName.isNotBlank()) accNames.add(aName)
              }
              if (typeName.equals("Shirt", ignoreCase = true) || typeName.equals("Pants", ignoreCase = true)) {
                hasClothing = true
              }
            }
          }

          RobloxAvatarAppearance(
            headColor = resolveColor("headColor3", "headColorId", BrickColor.BrightYellow.color3),
            torsoColor = resolveColor("torsoColor3", "torsoColorId", BrickColor.BrightBlue.color3),
            leftArmColor = resolveColor("leftArmColor3", "leftArmColorId", BrickColor.BrightYellow.color3),
            rightArmColor = resolveColor("rightArmColor3", "rightArmColorId", BrickColor.BrightYellow.color3),
            leftLegColor = resolveColor("leftLegColor3", "leftLegColorId", BrickColor.BrightGreen.color3),
            rightLegColor = resolveColor("rightLegColor3", "rightLegColorId", BrickColor.BrightGreen.color3),
            preferredRigType = rig,
            accessoryNames = accNames,
            hasShirtOrPants = hasClothing,
          )
        }
      } catch (_: Exception) {
        null
      }
    }

  private fun fetchUniverseIcons(universeIds: List<Long>): Map<Long, String> {
    if (universeIds.isEmpty()) return emptyMap()
    return try {
      val joined = universeIds.distinct().take(30).joinToString(",")
      val url =
        "https://thumbnails.roblox.com/v1/games/icons?universeIds=$joined&size=256x256&format=Png&isCircular=false"
      val req = Request.Builder().url(url).get().build()
      client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return emptyMap()
        val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data") ?: return emptyMap()
        buildMap {
          for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val targetId = obj.optLong("targetId")
            val imageUrl = obj.optString("imageUrl")
            if (targetId > 0L && imageUrl.isNotBlank()) put(targetId, imageUrl)
          }
        }
      }
    } catch (_: Exception) {
      emptyMap()
    }
  }

  suspend fun fetchUserPublicGames(userId: Long, accessToken: String? = null): List<CloudPlaceItem> =
    withContext(Dispatchers.IO) {
      if (userId <= 0L) return@withContext emptyList()
      try {
        val url = "https://games.roblox.com/v2/users/$userId/games?accessFilter=2&limit=25&sortOrder=Desc"
        val reqBuilder = Request.Builder().url(url).get()
        if (!accessToken.isNullOrBlank()) {
          reqBuilder.header("Authorization", "Bearer $accessToken")
        }
        client.newCall(reqBuilder.build()).execute().use { resp ->
          if (!resp.isSuccessful) return@withContext emptyList()
          val data = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data")
            ?: return@withContext emptyList()
          val rawItems = mutableListOf<Triple<Long, String, String>>()
          val rootPlaceIds = mutableMapOf<Long, Long>()
          for (i in 0 until data.length()) {
            val item = data.getJSONObject(i)
            val universeId = item.optLong("id")
            val name = item.optString("name", "Untitled Experience")
            val updatedIso = item.optString("updated", "")
            val rootPlaceId = item.optJSONObject("rootPlace")?.optLong("id") ?: 0L
            if (rootPlaceId > 0L) rootPlaceIds[universeId] = rootPlaceId
            rawItems.add(Triple(universeId, name, formatUpdatedDate(updatedIso)))
          }
          val icons = fetchUniverseIcons(rawItems.map { it.first })
          rawItems.map { (universeId, name, updatedLabel) ->
            CloudPlaceItem(
              id = "RBX_CLOUD_$universeId",
              name = name,
              ownerLabel = "My Experience",
              updatedLabel = updatedLabel,
              templateType = PlaceTemplateType.Baseplate,
              thumbnailUrl = icons[universeId],
              universeId = universeId,
              rootPlaceId = rootPlaceIds[universeId],
            )
          }
        }
      } catch (_: Exception) {
        emptyList()
      }
    }

  suspend fun fetchUserGroupGames(userId: Long, accessToken: String? = null): List<CloudPlaceItem> =
    withContext(Dispatchers.IO) {
      if (userId <= 0L) return@withContext emptyList()
      try {
        val groupsReq =
          Request.Builder()
            .url("https://groups.roblox.com/v2/users/$userId/groups/roles")
            .get()
            .build()
        val groups = mutableListOf<Pair<Long, String>>()
        client.newCall(groupsReq).execute().use { resp ->
          if (!resp.isSuccessful) return@withContext emptyList()
          val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data")
            ?: return@withContext emptyList()
          for (i in 0 until arr.length().coerceAtMost(6)) {
            val groupObj = arr.getJSONObject(i).optJSONObject("group") ?: continue
            val gId = groupObj.optLong("id")
            val gName = groupObj.optString("name", "Group")
            if (gId > 0L) groups.add(gId to gName)
          }
        }

        val collected = mutableListOf<CloudPlaceItem>()
        val universeIds = mutableListOf<Long>()
        for ((gId, gName) in groups) {
          val gamesReqBuilder =
            Request.Builder()
              .url("https://games.roblox.com/v2/groups/$gId/gamesV2?accessFilter=2&limit=10&sortOrder=Desc")
              .get()
          if (!accessToken.isNullOrBlank()) {
            gamesReqBuilder.header("Authorization", "Bearer $accessToken")
          }
          client.newCall(gamesReqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) return@use
            val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data") ?: return@use
            for (i in 0 until arr.length()) {
              val item = arr.getJSONObject(i)
              val uId = item.optLong("id")
              val name = item.optString("name", "Group Place")
              val updated = formatUpdatedDate(item.optString("updated", ""))
              val rootPlaceId = item.optJSONObject("rootPlace")?.optLong("id")
              universeIds.add(uId)
              collected.add(
                CloudPlaceItem(
                  id = "RBX_GROUP_${gId}_$uId",
                  name = name,
                  ownerLabel = gName,
                  updatedLabel = updated,
                  templateType = PlaceTemplateType.Baseplate,
                  universeId = uId,
                  rootPlaceId = rootPlaceId,
                  isGroupGame = true,
                )
              )
            }
          }
        }
        val icons = fetchUniverseIcons(universeIds)
        collected.map { item ->
          item.copy(thumbnailUrl = item.universeId?.let { icons[it] })
        }
      } catch (_: Exception) {
        emptyList()
      }
    }

  suspend fun fetchUniverseAvatarType(universeId: Long, accessToken: String? = null): GameAvatarType? =
    withContext(Dispatchers.IO) {
      if (universeId <= 0L) return@withContext null
      try {
        val builder =
          Request.Builder()
            .url("https://develop.roblox.com/v2/universes/$universeId/configuration")
            .get()
        if (!accessToken.isNullOrBlank()) {
          builder.header("Authorization", "Bearer $accessToken")
        }
        client.newCall(builder.build()).execute().use { resp ->
          if (!resp.isSuccessful) return@withContext null
          val raw = resp.body?.string().orEmpty()
          val obj = JSONObject(raw)
          when (obj.optString("universeAvatarType")) {
            "MorphToR6" -> GameAvatarType.R6
            "MorphToR15" -> GameAvatarType.R15
            "PlayerChoice" -> GameAvatarType.PlayerChoice
            else -> null
          }
        }
      } catch (_: Exception) {
        null
      }
    }

  suspend fun downloadPlaceBytes(
    placeId: Long,
    versionNumber: Int? = null,
    accessToken: String? = null,
    openCloudKey: String? = null,
  ): Result<ByteArray> =
    withContext(Dispatchers.IO) {
      try {
        val url =
          if (versionNumber != null && versionNumber > 0) {
            "https://assetdelivery.roblox.com/v1/assetId/$placeId/version/$versionNumber"
          } else {
            "https://assetdelivery.roblox.com/v1/assetId/$placeId"
          }
        val reqBuilder = Request.Builder().url(url).get()
        if (!openCloudKey.isNullOrBlank()) {
          reqBuilder.header("x-api-key", openCloudKey)
        } else if (!accessToken.isNullOrBlank()) {
          reqBuilder.header("Authorization", "Bearer $accessToken")
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
          val rawBytes = resp.body?.bytes() ?: ByteArray(0)
          if (!resp.isSuccessful) {
            val detail =
              when (resp.code) {
                401, 403 ->
                  "Place $placeId is private or uncopylocking is disabled (HTTP ${resp.code})."
                404 -> "Place $placeId not found on AssetDelivery."
                else -> "AssetDelivery returned HTTP ${resp.code}."
              }
            return@withContext Result.failure(IOException(detail))
          }

          // AssetDelivery v1 returns JSON { "location": "https://c0.rbxcdn.com/..." }
          val contentType = resp.header("Content-Type").orEmpty()
          if (contentType.contains("json", ignoreCase = true) || rawBytes.firstOrNull() == '{'.code.toByte()) {
            val json = JSONObject(String(rawBytes, Charsets.UTF_8))
            val location = json.optString("location")
            if (location.isBlank()) {
              val errMsg = json.optJSONArray("errors")?.optJSONObject(0)?.optString("message")
                ?: "No download URL returned for place $placeId."
              return@withContext Result.failure(IOException(errMsg))
            }
            val cdnReq = Request.Builder().url(location).get().build()
            client.newCall(cdnReq).execute().use { cdnResp ->
              if (!cdnResp.isSuccessful) {
                return@withContext Result.failure(IOException("CDN download failed (HTTP ${cdnResp.code})"))
              }
              val assetBytes = cdnResp.body?.bytes() ?: ByteArray(0)
              return@withContext Result.success(assetBytes)
            }
          }

          Result.success(rawBytes)
        }
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  suspend fun uploadPlaceVersion(
    universeId: Long,
    placeId: Long,
    versionType: String,
    rbxlBytes: ByteArray,
    accessToken: String? = null,
    openCloudKey: String? = null,
  ): Result<Int> =
    withContext(Dispatchers.IO) {
      if (universeId <= 0L || placeId <= 0L) {
        return@withContext Result.failure(IllegalArgumentException("Valid Universe ID and Place ID are required."))
      }
      if (accessToken.isNullOrBlank() && openCloudKey.isNullOrBlank()) {
        return@withContext Result.failure(
          IllegalStateException("Sign in via Roblox OAuth 2.0 (universe-places:write) or set an Open Cloud API Key.")
        )
      }
      try {
        val url =
          "https://apis.roblox.com/universes/v1/$universeId/places/$placeId/versions?versionType=$versionType"
        val reqBuilder =
          Request.Builder()
            .url(url)
            .post(rbxlBytes.toRequestBody(binaryMedia))
        if (!openCloudKey.isNullOrBlank()) {
          reqBuilder.header("x-api-key", openCloudKey)
        } else if (!accessToken.isNullOrBlank()) {
          reqBuilder.header("Authorization", "Bearer $accessToken")
        }
        client.newCall(reqBuilder.build()).execute().use { resp ->
          val raw = resp.body?.string().orEmpty()
          if (!resp.isSuccessful) {
            return@withContext Result.failure(
              IOException("Open Cloud HTTP ${resp.code}: ${raw.take(180)}")
            )
          }
          val ver = JSONObject(raw).optInt("versionNumber", 1)
          Result.success(ver)
        }
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  private fun formatUpdatedDate(iso: String): String {
    if (iso.isBlank()) return "Updated Recently"
    return try {
      val clean = iso.take(10)
      val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
      val outFmt = SimpleDateFormat("MMM d, yyyy", Locale.US)
      val parsed = inFmt.parse(clean)
      if (parsed != null) "Updated ${outFmt.format(parsed)}" else "Updated $clean"
    } catch (_: Exception) {
      "Updated ${iso.take(10)}"
    }
  }
}
