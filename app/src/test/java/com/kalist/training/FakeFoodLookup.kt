package com.kalist.training

import com.kalist.training.data.food.FoodLookup
import com.kalist.training.data.food.LookupResult
import com.kalist.training.data.food.RemoteFood
import com.kalist.training.data.food.SearchResult

/** Open Food Facts stand-in: products by barcode, one search result list, and an offline switch. */
class FakeFoodLookup : FoodLookup {
    val products = mutableMapOf<String, RemoteFood>()
    var searchResults: List<RemoteFood> = emptyList()
    var offline = false
    val barcodeCalls = mutableListOf<String>()
    val searchCalls = mutableListOf<String>()

    override suspend fun byBarcode(barcode: String): LookupResult {
        barcodeCalls += barcode
        if (offline) return LookupResult.Offline
        return products[barcode]?.let { LookupResult.Found(it) } ?: LookupResult.NotFound
    }

    override suspend fun search(query: String): SearchResult {
        searchCalls += query
        if (offline) return SearchResult.Offline
        return SearchResult.Success(searchResults.filter { it.name.contains(query, ignoreCase = true) })
    }

    companion object {
        val SKYR = RemoteFood("3033490004743", "Skyr nature", "Siggi's", 63.0, 11.0, 4.0, 0.2, servingGrams = 150.0, servingLabel = "1 pot (150 g)")
        val OATS = RemoteFood("3168930010265", "Flocons d'avoine", "Quaker", 372.0, 13.5, 58.7, 7.0, fiber = 10.0)
        val NO_MACROS = RemoteFood("5000000000001", "Mystery bar", null, null, null, null, null)
    }
}
