package com.kalist.training.data.food

import com.kalist.training.data.db.Food
import com.kalist.training.data.db.FoodSource
import com.kalist.training.domain.Nutrition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/** A product from Open Food Facts, nutrition per 100 g / 100 ml. */
data class RemoteFood(
    val barcode: String,
    val name: String,
    val brand: String?,
    val kcal: Double?,
    val protein: Double?,
    val carbs: Double?,
    val fat: Double?,
    val fiber: Double? = null,
    val sugars: Double? = null,
    val salt: Double? = null,
    val servingGrams: Double? = null,
    val servingLabel: String? = null,
) {
    /** Calories and the three macros are all known. */
    val complete: Boolean get() = kcal != null && protein != null && carbs != null && fat != null

    fun toFood() = Food(
        name = name,
        brand = brand,
        barcode = barcode,
        kcal = kcal ?: 0.0,
        protein = protein ?: 0.0,
        carbs = carbs ?: 0.0,
        fat = fat ?: 0.0,
        fiber = fiber,
        sugars = sugars,
        salt = salt,
        servingGrams = servingGrams,
        servingLabel = servingLabel,
        source = FoodSource.OPEN_FOOD_FACTS,
    )
}

sealed interface LookupResult {
    data class Found(val food: RemoteFood) : LookupResult
    data object NotFound : LookupResult
    data object Offline : LookupResult
    data object Failed : LookupResult
}

sealed interface SearchResult {
    data class Success(val foods: List<RemoteFood>) : SearchResult
    data object Offline : SearchResult
    data object Failed : SearchResult
}

/** Product lookups on Open Food Facts (replaced by a fake in tests). */
interface FoodLookup {
    suspend fun byBarcode(barcode: String): LookupResult
    suspend fun search(query: String): SearchResult
}

/** Parses Open Food Facts API responses (product v2 and cgi/search.pl). */
object OffParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Fields requested from the API (keeps responses small). */
    val FIELDS = listOf(
        "code", "product_name", "product_name_fr", "product_name_en", "generic_name", "abbreviated_product_name",
        "brands", "nutriments", "serving_size", "serving_quantity",
    ).joinToString(",")

    fun parseProduct(body: String, language: String = Locale.getDefault().language): LookupResult {
        val root = json.parseToJsonElement(body).jsonObject
        val status = root["status"].number()?.toInt()
        val product = root["product"] as? JsonObject
        if (status != 1 || product == null) return LookupResult.NotFound
        val food = parse(product, language, root["code"].text()) ?: return LookupResult.NotFound
        return LookupResult.Found(food)
    }

    fun parseSearch(body: String, language: String = Locale.getDefault().language): List<RemoteFood> {
        val root = json.parseToJsonElement(body).jsonObject
        val products = root["products"] as? JsonArray ?: return emptyList()
        return products.mapNotNull { (it as? JsonObject)?.let { p -> parse(p, language, null) } }
            .filter { it.barcode.isNotBlank() }
            .distinctBy { it.barcode }
    }

    /** Null when the product has no usable name. */
    fun parse(product: JsonObject, language: String, fallbackCode: String?): RemoteFood? {
        val code = product["code"].text() ?: fallbackCode ?: return null
        val name = listOf("product_name_$language", "product_name", "product_name_en", "product_name_fr", "abbreviated_product_name", "generic_name")
            .firstNotNullOfOrNull { product[it].text()?.trim()?.takeIf(String::isNotEmpty) } ?: return null
        val brand = product["brands"].text()?.split(',')?.map { it.trim() }?.firstOrNull { it.isNotEmpty() }
        val n = product["nutriments"] as? JsonObject ?: JsonObject(emptyMap())
        fun nutrient(key: String) = n["${key}_100g"].number()?.takeIf { it >= 0 }
        val kcal = nutrient("energy-kcal")
            ?: nutrient("energy-kj")?.let { it / Nutrition.KJ_PER_KCAL }
            ?: nutrient("energy")?.let { it / Nutrition.KJ_PER_KCAL } // "energy" is in kJ
        val serving = product["serving_quantity"].number()?.takeIf { it > 0 && it < 5000 }
        return RemoteFood(
            barcode = code,
            name = name,
            brand = brand,
            kcal = kcal?.round1(),
            protein = nutrient("proteins")?.round1(),
            carbs = nutrient("carbohydrates")?.round1(),
            fat = nutrient("fat")?.round1(),
            fiber = nutrient("fiber")?.round1(),
            sugars = nutrient("sugars")?.round1(),
            salt = nutrient("salt")?.let { Math.round(it * 100) / 100.0 },
            servingGrams = serving,
            servingLabel = product["serving_size"].text()?.trim()?.takeIf { it.isNotEmpty() && serving != null },
        )
    }

    private fun Double.round1() = Math.round(this * 10) / 10.0

    private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.contentOrNull

    /** Numbers are sometimes sent as strings ("12.5"). */
    private fun JsonElement?.number(): Double? {
        val p = this as? JsonPrimitive ?: return null
        return p.doubleOrNull ?: p.intOrNull?.toDouble() ?: p.contentOrNull?.replace(',', '.')?.toDoubleOrNull()
    }
}

/** Barcodes are digits only; EAN-13, EAN-8, UPC-A and UPC-E are accepted. */
object Barcodes {
    fun normalize(raw: String): String? = raw.filter(Char::isDigit).takeIf { it.length in 8..14 }

    /** UPC-A codes are stored as EAN-13 (leading zero) on Open Food Facts. */
    fun variants(code: String): List<String> = if (code.length == 12) listOf(code, "0$code") else listOf(code)
}

/**
 * Calls the public Open Food Facts API (https://openfoodfacts.github.io/documentation/docs/Product-Opener/api/).
 * Only the barcode or the search words leave the device; nothing is written to Open Food Facts.
 */
class HttpFoodLookup(private val userAgent: String, private val baseUrl: String = BASE_URL) : FoodLookup {

    override suspend fun byBarcode(barcode: String): LookupResult = withContext(Dispatchers.IO) {
        try {
            for (code in Barcodes.variants(barcode)) {
                val (status, body) = get("$baseUrl/api/v2/product/$code?fields=${OffParser.FIELDS}")
                // v2 answers 404 with a JSON body when the product does not exist.
                if (status == 404) continue
                if (status !in 200..299) return@withContext LookupResult.Failed
                val result = OffParser.parseProduct(body)
                if (result is LookupResult.Found) return@withContext result
            }
            LookupResult.NotFound
        } catch (e: IOException) {
            LookupResult.Offline
        } catch (e: Exception) {
            LookupResult.Failed
        }
    }

    override suspend fun search(query: String): SearchResult = withContext(Dispatchers.IO) {
        try {
            val q = URLEncoder.encode(query.trim(), "UTF-8")
            val url = "$baseUrl/cgi/search.pl?search_terms=$q&search_simple=1&action=process&json=1" +
                "&page_size=$PAGE_SIZE&sort_by=unique_scans_n&fields=${OffParser.FIELDS}"
            val (status, body) = get(url)
            if (status !in 200..299) return@withContext SearchResult.Failed
            SearchResult.Success(OffParser.parseSearch(body))
        } catch (e: IOException) {
            SearchResult.Offline
        } catch (e: Exception) {
            SearchResult.Failed
        }
    }

    private fun get(url: String): Pair<Int, String> {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", userAgent)
            connection.setRequestProperty("Accept", "application/json")
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            return status to body
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val BASE_URL = "https://world.openfoodfacts.org"
        const val TIMEOUT_MS = 12_000
        const val PAGE_SIZE = 25
    }
}
