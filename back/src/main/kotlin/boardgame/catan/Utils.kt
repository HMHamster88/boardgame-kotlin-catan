package boardgame.catan

import boardgame.api.removeElement

val loaclityTypes = listOf(CatanIntersectionObjectType.CITY, CatanIntersectionObjectType.SETTLEMENT)

val developmentCardsCount: Map<CatanDevelopmentCardType, Int> = mapOf(
    CatanDevelopmentCardType.KNIGNT to 14,
    CatanDevelopmentCardType.BUILD_ROADS to 2,
    CatanDevelopmentCardType.MONOPOLY to 2,
    CatanDevelopmentCardType.YEAR_OF_PLENTY to 2,
    CatanDevelopmentCardType.CHAPEL to 1,
    CatanDevelopmentCardType.GREAT_HALL to 1,
    CatanDevelopmentCardType.LIBRARY to 1,
    CatanDevelopmentCardType.MARKET to 1,
    CatanDevelopmentCardType.UNIVERSITY to 1
)

val developmentCardPoints: Map<CatanDevelopmentCardType, Int> = mapOf(
    CatanDevelopmentCardType.KNIGNT to 0,
    CatanDevelopmentCardType.BUILD_ROADS to 0,
    CatanDevelopmentCardType.MONOPOLY to 0,
    CatanDevelopmentCardType.YEAR_OF_PLENTY to 0,
    CatanDevelopmentCardType.CHAPEL to 1,
    CatanDevelopmentCardType.GREAT_HALL to 1,
    CatanDevelopmentCardType.LIBRARY to 1,
    CatanDevelopmentCardType.MARKET to 1,
    CatanDevelopmentCardType.UNIVERSITY to 1
)

val developmentCardSaves: Map<CatanDevelopmentCardType, Boolean> = mapOf(
    CatanDevelopmentCardType.KNIGNT to true,
    CatanDevelopmentCardType.BUILD_ROADS to false,
    CatanDevelopmentCardType.MONOPOLY to false,
    CatanDevelopmentCardType.YEAR_OF_PLENTY to false,
    CatanDevelopmentCardType.CHAPEL to false,
    CatanDevelopmentCardType.GREAT_HALL to false,
    CatanDevelopmentCardType.LIBRARY to false,
    CatanDevelopmentCardType.MARKET to false,
    CatanDevelopmentCardType.UNIVERSITY to false
)

val catanHarbourResourceType: Map<CatanHarbourType, CatanResourceType?> = mapOf(
    CatanHarbourType.THREE_TO_ONE to null,
    CatanHarbourType.CLAY to CatanResourceType.CLAY,
    CatanHarbourType.ORE to CatanResourceType.ORE,
    CatanHarbourType.GRAIN to CatanResourceType.GRAIN,
    CatanHarbourType.WOOL to CatanResourceType.WOOL,
    CatanHarbourType.WOOD to CatanResourceType.WOOD
)

data class CatanBuyItem(val type: CatanBuyItemType, val resources: CatanResources)

fun initResources(values: Map<CatanResourceType, Int> = emptyMap()): CatanResources =
    mutableMapOf<CatanResourceType, Int>().apply {
        CatanResourceType.entries.forEach { put(it, values[it] ?: 0) }
    }

fun initResourcePrices(defaultValue: Int): CatanResourcePrices =
    CatanResourceType.entries.associateWith { defaultValue }

fun resourcesByTypes(vararg types: CatanResourceType): CatanResources {
    val result = initResources()
    types.forEach { result[it] = (result[it] ?: 0) + 1 }
    return result
}

fun getBuyItems(): List<CatanBuyItem> = listOf(
    CatanBuyItem(
        CatanBuyItemType.ROAD,
        initResources(mapOf(CatanResourceType.WOOD to 1, CatanResourceType.CLAY to 1))
    ),
    CatanBuyItem(
        CatanBuyItemType.SETTLEMENT,
        initResources(
            mapOf(
                CatanResourceType.WOOD to 1,
                CatanResourceType.CLAY to 1,
                CatanResourceType.GRAIN to 1,
                CatanResourceType.WOOL to 1
            )
        )
    ),
    CatanBuyItem(
        CatanBuyItemType.CITY,
        initResources(mapOf(CatanResourceType.GRAIN to 2, CatanResourceType.ORE to 3))
    ),
    CatanBuyItem(
        CatanBuyItemType.DEVELOPMENT_CARD,
        initResources(
            mapOf(
                CatanResourceType.GRAIN to 1,
                CatanResourceType.WOOL to 1,
                CatanResourceType.ORE to 1
            )
        )
    )
)

fun getPlayerLocalities(field: CatanField, playerId: String): List<CatanIntersection> =
    field.intersections.filter { intersection ->
        intersection.intersectionObjects.any { it.playerId == playerId && it.type in loaclityTypes }
    }

fun getPlayerPrices(field: CatanField, playerId: String): CatanResourcePrices {
    val result = initResourcePrices(4).toMutableMap()
    getPlayerLocalities(field, playerId).forEach { locality ->
        val harbourPositions = vertexEdges(locality.position)
        val harbours = findByCoords(harbourPositions, field.harbours) { it.position }
        harbours.forEach { harbour ->
            val resourceType = catanHarbourResourceType[harbour.type]
            if (resourceType == null) {
                result.keys.forEach { key -> result[key] = minOf(result[key] ?: 4, 3) }
            } else {
                result[resourceType] = minOf(result[resourceType] ?: 4, 2)
            }
        }
    }
    return result
}

fun getNonNullResourceTypes(resources: CatanResources): List<CatanResourceType> =
    resources.filterValues { it != 0 }.keys.toList()

fun addResources(destination: CatanResources, source: CatanResources) {
    source.forEach { (type, count) -> destination[type] = (destination[type] ?: 0) + count }
}

fun getAllResourcesCount(resources: CatanResources): Int = resources.values.sum()

fun moveAllResourcesByType(destination: CatanResources, source: CatanResources, type: CatanResourceType) {
    destination[type] = (destination[type] ?: 0) + (source[type] ?: 0)
    source[type] = 0
}

fun checkDeal(deal: CatanTradeDeal, resourcePrices: CatanResourcePrices, available: CatanResources): Boolean {
    if (getAllResourcesCount(deal.offered) == 0 || getAllResourcesCount(deal.required) == 0) return false
    if (deal.offered.any { (type, count) -> count < 0 || count > (available[type] ?: 0) }) return false
    if (deal.required.any { (_, count) -> count < 0 }) return false
    if (deal.type != CatanTradeType.BANK) return true

    var allOfferCount = 0
    for ((type, offerCount) in deal.offered) {
        if (offerCount == 0) continue
        val price = resourcePrices[type] ?: 4
        if (price <= 0 || offerCount % price != 0) return false
        allOfferCount += offerCount / price
    }
    return allOfferCount == getAllResourcesCount(deal.required)
}

fun getPlayerIntObjects(playerId: String, field: CatanField): List<CatanIntersectionObject> =
    field.intersections.flatMap { it.intersectionObjects }.filter { it.playerId == playerId }

// ---------------------------------------------------------------- longest road

private class LongestRoadEdge(
    val index: Int,
    val road: CatanRoad,
    val first: Vector2D,
    val second: Vector2D
)

/**
 * Searches for the longest continuous trail of one player's roads.
 *
 * Rules implemented:
 * - a road segment can be used only once, but a trail may pass through the same intersection
 *   again (so a closed loop around a hex counts in full);
 * - a vertex with an opponent's settlement/city may only be an endpoint of the trail:
 *   the trail can start there or reach it, but cannot pass through it;
 * - the player's own buildings do not interrupt the trail.
 */
private class LongestRoadSearch(
    private val adjacency: Map<Vector2D, List<LongestRoadEdge>>,
    private val blockedVertices: Set<Vector2D>,
    private val edgeCount: Int
) {
    private val usedEdges = BooleanArray(edgeCount)
    private val currentPath = mutableListOf<LongestRoadEdge>()
    private var bestPath: List<LongestRoadEdge> = emptyList()

    fun run(): List<CatanRoad> {
        adjacency.keys.forEach { start ->
            search(start, 0)
        }
        return bestPath.map { it.road }
    }

    private fun search(vertex: Vector2D, usedCount: Int) {
        if (currentPath.size > bestPath.size) {
            bestPath = currentPath.toList()
        }
        // Opponent buildings split a road: they are allowed as an endpoint (usedCount > 0),
        // never as an intermediate vertex.
        if (usedCount > 0 && vertex in blockedVertices) return
        // Even using every remaining edge cannot beat the current best trail.
        if (currentPath.size + (edgeCount - usedCount) <= bestPath.size) return

        for (edge in adjacency[vertex].orEmpty()) {
            if (usedEdges[edge.index]) continue
            val next = if (edge.first == vertex) edge.second else edge.first
            usedEdges[edge.index] = true
            currentPath += edge
            search(next, usedCount + 1)
            currentPath.removeAt(currentPath.lastIndex)
            usedEdges[edge.index] = false
        }
    }
}

private fun findLongestRoadForPlayer(
    roads: List<CatanRoad>,
    blockedVertices: Set<Vector2D>
): List<CatanRoad> {
    if (roads.isEmpty()) return emptyList()
    val adjacency = mutableMapOf<Vector2D, MutableList<LongestRoadEdge>>()
    roads.forEachIndexed { index, road ->
        val vertices = edgeVertices(road.position)
        if (vertices.size < 2) return@forEachIndexed
        val edge = LongestRoadEdge(index, road, vertices[0], vertices[1])
        adjacency.getOrPut(edge.first) { mutableListOf() } += edge
        adjacency.getOrPut(edge.second) { mutableListOf() } += edge
    }
    if (adjacency.isEmpty()) return emptyList()
    return LongestRoadSearch(adjacency, blockedVertices, roads.size).run()
}

/**
 * Returns the longest road trail for every player (possibly empty), regardless of the minimum
 * length. Keeping results per player lets the caller resolve ties and ownership changes properly.
 */
fun findLongestRoads(
    players: List<boardgame.api.Player>,
    field: CatanField
): Map<String, List<CatanRoad>> {
    val buildingOwners = mutableMapOf<Vector2D, MutableSet<String>>()
    field.intersections.forEach { intersection ->
        intersection.intersectionObjects.forEach { obj ->
            buildingOwners.getOrPut(intersection.position) { mutableSetOf() } += obj.playerId
        }
    }
    return players.associate { player ->
        val playerRoads = field.roads.filter { it.playerId == player.userId }
        val blockedVertices = buildingOwners.entries
            .filter { (_, owners) -> owners.any { it != player.userId } }
            .mapTo(mutableSetOf()) { it.key }
        player.userId to findLongestRoadForPlayer(playerRoads, blockedVertices)
    }
}

/** Legacy single-result helper: returns the longest path among players that reaches [minLength]. */
fun findLongestRoad(
    players: List<boardgame.api.Player>,
    field: CatanField,
    minLength: Int
): List<CatanRoad> {
    val longestByPlayer = findLongestRoads(players, field)
    return players
        .mapNotNull { player ->
            longestByPlayer[player.userId]?.takeIf { it.size >= minLength }
        }
        .maxByOrNull { it.size }
        .orEmpty()
}

fun getAvailableBuyItems(playerId: String, field: CatanField): Map<CatanBuyItemType, Int?> {
    val result = mutableMapOf<CatanBuyItemType, Int?>()
    val intObjects = getPlayerIntObjects(playerId, field)
    result[CatanBuyItemType.ROAD] = 15 - field.roads.count { it.playerId == playerId }
    result[CatanBuyItemType.SETTLEMENT] =
        5 - intObjects.count { it.type == CatanIntersectionObjectType.SETTLEMENT }
    result[CatanBuyItemType.CITY] = 4 - intObjects.count { it.type == CatanIntersectionObjectType.CITY }
    result[CatanBuyItemType.DEVELOPMENT_CARD] = null
    return result
}
