package com.lolita.app.data.square

import com.google.gson.JsonObject

/** The complete public browsing directory, independent of the retained catalog records. */
internal data class SquareDirectory(
    val serverId: String,
    val cursor: Long,
    val shopIds: Set<String>,
    val events: Map<String, SquareDirectoryEvent>
) {
    fun isCoveredBy(archive: SquareCatalog?): Boolean {
        val shops = archive?.shops.orEmpty().map { it.id }.toSet()
        val records = archive?.events.orEmpty().associateBy { it.id }
        val products = archive?.products.orEmpty().associateBy { it.id }
        return shops.containsAll(shopIds) && events.all { (id, entry) ->
            val event = records[id]
            event != null && event.shopId == entry.shopId &&
                entry.productIds.all { it in event.productIds && products[it]?.shopId == entry.shopId }
        }
    }

    fun project(archive: SquareCatalog): SquareCatalog {
        val events = archive.events.mapNotNull { event ->
            val current = events[event.id]?.takeIf { it.shopId == event.shopId && it.shopId in shopIds }
                ?: return@mapNotNull null
            val productIds = event.productIds.filter { it in current.productIds }
            if (productIds.isEmpty()) null else event.copy(productIds = productIds)
        }
        val productIds = events.flatMap { it.productIds }.toSet()
        val products = archive.products.filter { it.id in productIds }
        val paths = products.flatMap { it.images }.map { it.path }.toSet()
        return archive.copy(
            shops = archive.shops.filter { it.id in shopIds },
            events = events,
            products = products,
            assets = archive.assets.filter { it.path in paths }
        )
    }

    companion object {
        private val identity = Regex("[A-Za-z0-9_-]{1,100}")

        /** feed is unpaginated and read in one SQLite transaction by the v1 service. */
        fun fromFeed(root: JsonObject, serverId: String, cursor: Long): SquareDirectory {
            fun id(row: JsonObject, field: String): String {
                val value = row[field]
                require(value?.isJsonPrimitive == true && value.asJsonPrimitive.isString)
                return value.asString.also { require(identity.matches(it)) }
            }
            fun rows(field: String, limit: Int): List<JsonObject> {
                val array = root[field]?.asJsonArray ?: error("Missing directory field")
                require(array.size() <= limit)
                return array.map { it.asJsonObject }.also { records ->
                    require(records.map { id(it, "id") }.toSet().size == records.size)
                }
            }
            require(root.keySet() == setOf("shops", "events", "products"))
            require(identity.matches(serverId) && cursor >= 0)
            val shops = rows("shops", 200).map { id(it, "id") }.toSet()
            val products = rows("products", 10000).map { id(it, "id") }.toSet()
            val events = rows("events", 10000).associate { event ->
                val shopId = id(event, "shopId")
                require(shopId in shops)
                val refs = event["productIds"].asJsonArray.map {
                    require(it.isJsonPrimitive && it.asJsonPrimitive.isString)
                    it.asString.also { value -> require(identity.matches(value)) }
                }
                require(refs.isNotEmpty() && refs.distinct().size == refs.size)
                // The feed intentionally omits archived/display-only products, while events
                // retain their original references. Intersect with the current product directory.
                id(event, "id") to SquareDirectoryEvent(shopId, refs.filter { it in products }.toSet())
            }
            return SquareDirectory(serverId, cursor, shops, events)
        }
    }
}

internal data class SquareDirectoryEvent(val shopId: String, val productIds: Set<String>)
