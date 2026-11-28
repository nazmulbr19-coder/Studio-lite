package com.example.data

import java.io.IOException
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

enum class ToolboxTab(val label: String) {
  CreatorStore("Creator Store"),
  Inventory("Inventory"),
  Parts("Parts"),
  Objects("Objects"),
}

enum class ToolboxCategory(
  val label: String,
  val assetTypeId: Int,
  val v2Category: String,
) {
  Models("Models", 10, "Models"),
  Plugins("Plugins", 38, "Plugins"),
  Images("Images", 13, "Decals"),
  Audio("Audio", 3, "Audio"),
  Meshes("Meshes", 40, "Meshes"),
}

enum class ToolboxPriceFilter(val label: String) {
  Any("Any price"),
  Free("Free"),
  Paid("Paid"),
}

data class ToolboxCatalogItem(
  val assetId: Long,
  val name: String,
  val creatorName: String,
  val category: ToolboxCategory,
  val assetTypeId: Int = category.assetTypeId,
  val priceRobux: Int? = 0, // null or 0 = Free
  val isFree: Boolean = (priceRobux == null || priceRobux == 0),
  val thumbnailUrl: String? = null,
  val description: String = "",
)

data class ToolboxSearchResult(
  val items: List<ToolboxCatalogItem>,
  val statusMessage: String? = null,
  val isError: Boolean = false,
)

/**
 * Real Roblox Creator Store / Toolbox v1 & v2, Economy v2, Thumbnails v1,
 * and AssetDelivery v1 API client.
 */
class RobloxToolboxApi {

  private val client = OkHttpClient()

  suspend fun searchMarketplace(
    query: String,
    category: ToolboxCategory,
    priceFilter: ToolboxPriceFilter,
    accessToken: String? = null,
    openCloudApiKey: String? = null,
  ): ToolboxSearchResult =
    withContext(Dispatchers.IO) {
      val trimmed = query.trim()
      val directId = extractAssetId(trimmed)
      if (directId != null && (trimmed.all { it.isDigit() } || trimmed.contains("roblox.com", true) || trimmed.contains("rbxassetid://", true))) {
        val single = fetchSingleAssetById(directId)
        return@withContext single.fold(
          onSuccess = { item -> ToolboxSearchResult(items = listOf(item)) },
          onFailure = { err ->
            ToolboxSearchResult(
              items = emptyList(),
              statusMessage = err.message ?: "Unable to fetch asset $directId",
              isError = true,
            )
          },
        )
      }

      val encoded = URLEncoder.encode(trimmed, "UTF-8")

      // Attempt Toolbox v2 Creator Store search first (supports Open Cloud key / OAuth or public)
      val v2Attempt = trySearchV2(encoded, category, accessToken, openCloudApiKey)
      if (v2Attempt != null) {
        val filtered = applyPriceFilter(v2Attempt, priceFilter)
        return@withContext ToolboxSearchResult(
          items = filtered,
          statusMessage = if (filtered.isEmpty()) "No Creator Store ${category.label.lowercase()} matched \"$trimmed\"." else null,
        )
      }

      // Fallback to Toolbox v1 marketplace search + items/details + thumbnails
      try {
        val v1Url = buildString {
          append("https://apis.roblox.com/toolbox-service/v1/marketplace/${category.assetTypeId}")
          append("?limit=24&sortType=Relevance")
          if (encoded.isNotEmpty()) append("&keyword=$encoded")
          if (priceFilter == ToolboxPriceFilter.Free) append("&includeOnlyVerifiedCreators=false")
        }
        val reqBuilder = Request.Builder().url(v1Url).get()
        if (!accessToken.isNullOrBlank()) reqBuilder.header("Authorization", "Bearer $accessToken")
        client.newCall(reqBuilder.build()).execute().use { resp ->
          val body = resp.body?.string().orEmpty()
          if (!resp.isSuccessful) {
            val hint =
              when (resp.code) {
                401, 403 ->
                  "Creator Store search requires Roblox authorization (HTTP ${resp.code}). Sign in under Account or enter an Open Cloud key / numeric rbxassetid://."
                429 -> "Creator Store rate-limited (HTTP 429). Try again in a moment."
                else -> "Creator Store returned HTTP ${resp.code}."
              }
            return@withContext ToolboxSearchResult(items = emptyList(), statusMessage = hint, isError = true)
          }

          val dataArr = JSONObject(body).optJSONArray("data") ?: JSONArray()
          val ids = buildList {
            for (i in 0 until dataArr.length()) {
              val id = dataArr.getJSONObject(i).optLong("id")
              if (id > 0L) add(id)
            }
          }
          if (ids.isEmpty()) {
            return@withContext ToolboxSearchResult(
              items = emptyList(),
              statusMessage = "No ${category.label.lowercase()} found in Creator Store.",
            )
          }

          val details = fetchAssetDetailsBatch(ids, category, accessToken)
          val thumbs = fetchThumbnailsBatch(ids)
          val combined =
            ids.mapNotNull { id ->
              details[id]?.copy(thumbnailUrl = thumbs[id])
            }
          val filtered = applyPriceFilter(combined, priceFilter)
          ToolboxSearchResult(
            items = filtered,
            statusMessage = if (filtered.isEmpty()) "No items match the current price filter." else null,
          )
        }
      } catch (e: Exception) {
        ToolboxSearchResult(
          items = emptyList(),
          statusMessage = "Creator Store offline or unreachable: ${e.message ?: "Network error"}",
          isError = true,
        )
      }
    }

  private fun trySearchV2(
    encodedQuery: String,
    category: ToolboxCategory,
    accessToken: String?,
    openCloudKey: String?,
  ): List<ToolboxCatalogItem>? {
    if (accessToken.isNullOrBlank() && openCloudKey.isNullOrBlank()) return null
    return try {
      val url = buildString {
        append("https://apis.roblox.com/toolbox-service/v2/assets:search")
        append("?searchCategoryType=${category.v2Category}&maxPageSize=24")
        if (encodedQuery.isNotEmpty()) append("&query=$encodedQuery")
      }
      val req = Request.Builder().url(url).get().apply {
        if (!openCloudKey.isNullOrBlank()) header("x-api-key", openCloudKey)
        else if (!accessToken.isNullOrBlank()) header("Authorization", "Bearer $accessToken")
      }.build()

      client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return null
        val json = JSONObject(resp.body?.string().orEmpty())
        val arr = json.optJSONArray("creatorStoreAssets") ?: return null
        val parsed = mutableListOf<ToolboxCatalogItem>()
        for (i in 0 until arr.length()) {
          val entry = arr.getJSONObject(i)
          val product = entry.optJSONObject("creatorStoreProduct")
          val asset = entry.optJSONObject("asset") ?: continue
          val id = asset.optLong("id")
          if (id <= 0L) continue
          val name = asset.optString("name", "Asset $id")
          val desc = asset.optString("description", "")
          val creator = entry.optJSONObject("creator")?.optString("name")?.takeIf { it.isNotBlank() } ?: "Roblox Creator"
          val units = product?.optJSONObject("purchasePrice")?.optJSONObject("quantity")?.optInt("significand", 0)
            ?: if (product?.optBoolean("purchasable", false) == true) 0 else 0
          parsed.add(
            ToolboxCatalogItem(
              assetId = id,
              name = name,
              creatorName = creator,
              category = category,
              priceRobux = units,
              isFree = units == 0,
              description = desc,
            )
          )
        }
        val thumbs = fetchThumbnailsBatch(parsed.map { it.assetId })
        parsed.map { it.copy(thumbnailUrl = thumbs[it.assetId]) }
      }
    } catch (_: Exception) {
      null
    }
  }

  suspend fun fetchSingleAssetById(assetId: Long): Result<ToolboxCatalogItem> =
    withContext(Dispatchers.IO) {
      try {
        val req = Request.Builder().url("https://economy.roblox.com/v2/assets/$assetId/details").get().build()
        client.newCall(req).execute().use { resp ->
          val raw = resp.body?.string().orEmpty()
          if (!resp.isSuccessful) {
            return@withContext Result.failure(IOException("Economy API returned HTTP ${resp.code} for Asset $assetId"))
          }
          val obj = JSONObject(raw)
          val name = obj.optString("Name", "Asset_$assetId")
          val desc = obj.optString("Description", "")
          val creator = obj.optJSONObject("Creator")?.optString("Name")?.takeIf { it.isNotBlank() } ?: "Roblox Creator"
          val typeId = obj.optInt("AssetTypeId", 10)
          val price = if (obj.isNull("PriceInRobux")) 0 else obj.optInt("PriceInRobux", 0)
          val cat = ToolboxCategory.entries.firstOrNull { it.assetTypeId == typeId } ?: ToolboxCategory.Models
          val thumb = fetchThumbnailsBatch(listOf(assetId))[assetId]
          Result.success(
            ToolboxCatalogItem(
              assetId = assetId,
              name = name,
              creatorName = creator,
              category = cat,
              assetTypeId = typeId,
              priceRobux = price,
              isFree = price == 0,
              thumbnailUrl = thumb,
              description = desc,
            )
          )
        }
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  private fun fetchAssetDetailsBatch(
    ids: List<Long>,
    fallbackCategory: ToolboxCategory,
    accessToken: String?,
  ): Map<Long, ToolboxCatalogItem> {
    if (ids.isEmpty()) return emptyMap()
    return try {
      val joined = ids.joinToString(",")
      val url = "https://apis.roblox.com/toolbox-service/v1/items/details?assetIds=$joined"
      val req = Request.Builder().url(url).get().apply {
        if (!accessToken.isNullOrBlank()) header("Authorization", "Bearer $accessToken")
      }.build()
      client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) {
          return ids.associateWith { id ->
            ToolboxCatalogItem(id, "${fallbackCategory.label.dropLast(1)}_$id", "Creator", fallbackCategory)
          }
        }
        val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data") ?: return emptyMap()
        buildMap {
          for (i in 0 until arr.length()) {
            val row = arr.getJSONObject(i)
            val asset = row.optJSONObject("asset") ?: continue
            val id = asset.optLong("id")
            if (id <= 0L) continue
            val name = asset.optString("name", "Asset_$id")
            val desc = asset.optString("description", "")
            val typeId = asset.optInt("typeId", fallbackCategory.assetTypeId)
            val creator = row.optJSONObject("creator")?.optString("name")?.takeIf { it.isNotBlank() } ?: "Roblox Creator"
            val product = row.optJSONObject("product")
            val price = product?.optInt("price", 0) ?: 0
            val cat = ToolboxCategory.entries.firstOrNull { it.assetTypeId == typeId } ?: fallbackCategory
            put(
              id,
              ToolboxCatalogItem(
                assetId = id,
                name = name,
                creatorName = creator,
                category = cat,
                assetTypeId = typeId,
                priceRobux = price,
                isFree = price == 0,
                description = desc,
              ),
            )
          }
        }
      }
    } catch (_: Exception) {
      emptyMap()
    }
  }

  private fun fetchThumbnailsBatch(ids: List<Long>): Map<Long, String> {
    if (ids.isEmpty()) return emptyMap()
    return try {
      val joined = ids.distinct().take(30).joinToString(",")
      val url = "https://thumbnails.roblox.com/v1/assets?assetIds=$joined&returnPolicy=PlaceHolder&size=150x150&format=Png&isCircular=false"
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

  suspend fun downloadAssetBytes(
    assetId: Long,
    accessToken: String? = null,
    openCloudKey: String? = null,
  ): Result<ByteArray> =
    withContext(Dispatchers.IO) {
      try {
        val reqBuilder = Request.Builder().url("https://assetdelivery.roblox.com/v1/assetId/$assetId").get()
        if (!openCloudKey.isNullOrBlank()) reqBuilder.header("x-api-key", openCloudKey)
        else if (!accessToken.isNullOrBlank()) reqBuilder.header("Authorization", "Bearer $accessToken")

        client.newCall(reqBuilder.build()).execute().use { resp ->
          val rawBytes = resp.body?.bytes() ?: ByteArray(0)
          if (!resp.isSuccessful) {
            val msg =
              when (resp.code) {
                401, 403 -> "Asset $assetId requires authorization or is not free to take (HTTP ${resp.code})."
                404 -> "Asset $assetId was not found on Roblox AssetDelivery."
                else -> "AssetDelivery returned HTTP ${resp.code} for Asset $assetId."
              }
            return@withContext Result.failure(IOException(msg))
          }
          val ct = resp.header("Content-Type").orEmpty()
          if (ct.contains("json", true) || rawBytes.firstOrNull() == '{'.code.toByte()) {
            val json = JSONObject(String(rawBytes, Charsets.UTF_8))
            val loc = json.optString("location")
            if (loc.isBlank()) {
              val errMsg = json.optJSONArray("errors")?.optJSONObject(0)?.optString("message")
                ?: "No download URL returned for asset $assetId."
              return@withContext Result.failure(IOException(errMsg))
            }
            client.newCall(Request.Builder().url(loc).get().build()).execute().use { cdnResp ->
              if (!cdnResp.isSuccessful) {
                return@withContext Result.failure(IOException("CDN download failed (HTTP ${cdnResp.code})"))
              }
              return@withContext Result.success(cdnResp.body?.bytes() ?: ByteArray(0))
            }
          }
          Result.success(rawBytes)
        }
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  private fun applyPriceFilter(items: List<ToolboxCatalogItem>, filter: ToolboxPriceFilter): List<ToolboxCatalogItem> =
    when (filter) {
      ToolboxPriceFilter.Any -> items
      ToolboxPriceFilter.Free -> items.filter { it.isFree }
      ToolboxPriceFilter.Paid -> items.filter { !it.isFree }
    }

  companion object {
    fun extractAssetId(input: String): Long? {
      val match = Regex("(\\d{4,})").find(input.trim()) ?: return null
      return match.groupValues[1].toLongOrNull()
    }
  }
}
