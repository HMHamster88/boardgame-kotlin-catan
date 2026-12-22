package boardgame.catan

import boardgame.api.Game
import boardgame.api.GameContext
import boardgame.api.Player
import boardgame.api.decodeTree
import boardgame.api.encodeTree
import boardgame.api.nowIso
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LongestRoadTest {

    private val service = CatanGameBackService(diceAnimationMs = 0)

    // Eight adjacent grid vertices: seven valid edges from left-top to right-middle.
    private val chainVertices = listOf(
        Vector2D(2, -4),
        Vector2D(4, -2),
        Vector2D(2, 2),
        Vector2D(4, 4),
        Vector2D(8, 2),
        Vector2D(10, -2),
        Vector2D(14, -4),
        Vector2D(16, -2)
    )

    private fun player(id: String) = Player(id, id, "#ff0000", online = true, isBot = false)

    private fun edgeBetween(a: Vector2D, b: Vector2D): Vector2D =
        vertexEdges(a).firstOrNull { edge -> edgeVertices(edge).toSet() == setOf(a, b) }
            ?: error("Vertices $a and $b are not connected")

    private fun chainEdges(count: Int, offsetIndex: Int = 0, startVertex: Int = 0): List<Vector2D> =
        (startVertex until startVertex + count).map { index ->
            val shiftX = offsetIndex * 12
            val a = chainVertices[index]
            val b = chainVertices[index + 1]
            edgeBetween(Vector2D(a.x + shiftX, a.y), Vector2D(b.x + shiftX, b.y))
        }

    private fun chainRoads(playerId: String, count: Int, offsetIndex: Int = 0, startVertex: Int = 0) =
        chainEdges(count, offsetIndex, startVertex).map { CatanRoad(it, playerId) }

    private fun roadsOf(playerId: String, pairs: List<Pair<Vector2D, Vector2D>>) =
        pairs.map { (a, b) -> CatanRoad(edgeBetween(a, b), playerId) }

    private fun loopRoads(playerId: String, tailLength: Int = 0): List<CatanRoad> {
        val loop = listOf(
            Vector2D(2, 2),
            Vector2D(4, -2),
            Vector2D(2, -4),
            Vector2D(-2, -2),
            Vector2D(-4, 2),
            Vector2D(-2, 4)
        )
        val pairs = mutableListOf<Pair<Vector2D, Vector2D>>()
        for (index in loop.indices) {
            pairs += loop[index] to loop[(index + 1) % loop.size]
        }
        if (tailLength >= 1) pairs += loop[0] to Vector2D(4, 4)
        if (tailLength >= 2) pairs += Vector2D(4, 4) to Vector2D(8, 2)
        return roadsOf(playerId, pairs)
    }

    private fun branchRoads(playerId: String): List<CatanRoad> {
        val center = Vector2D(2, 2)
        val arm1 = Vector2D(4, -2)
        val arm1End = Vector2D(2, -4)
        val arm2 = Vector2D(4, 4)
        val arm2End = Vector2D(8, 2)
        val arm3 = Vector2D(-2, 4)
        val arm3End = Vector2D(-4, 2)
        return roadsOf(
            playerId,
            listOf(
                center to arm1, arm1 to arm1End,
                center to arm2, arm2 to arm2End,
                center to arm3, arm3 to arm3End
            )
        )
    }

    private fun building(
        position: Vector2D,
        playerId: String,
        type: CatanIntersectionObjectType = CatanIntersectionObjectType.SETTLEMENT
    ) = CatanIntersection(
        position = position,
        intersectionObjects = mutableListOf(CatanIntersectionObject(playerId = playerId, type = type))
    )

    private fun fieldWith(
        roads: List<CatanRoad>,
        intersections: List<CatanIntersection> = emptyList()
    ) = CatanField(
        roads = roads.toMutableList(),
        intersections = intersections.toMutableList()
    )

    private fun longestFor(roads: List<CatanRoad>, intersections: List<CatanIntersection> = emptyList()) =
        findLongestRoads(listOf(player("p1")), fieldWith(roads, intersections)).getValue("p1")

    @Test
    fun `straight chain counts all roads regardless of road order`() {
        val edges = chainEdges(5)
        val orders = listOf(
            edges,
            edges.reversed(),
            listOf(edges[2], edges[4], edges[0], edges[3], edges[1])
        )
        orders.forEach { order ->
            val longest = longestFor(order.map { CatanRoad(it, "p1") })
            assertEquals(5, longest.size)
            assertEquals(edges.toSet(), longest.map { it.position }.toSet())
        }
    }

    @Test
    fun `longest route uses two arms of a branch and ignores the third`() {
        val roads = branchRoads("p1")
        val longest = longestFor(roads)
        assertEquals(4, longest.size)
        assertTrue(longest.all { it.playerId == "p1" })
        assertTrue(longest.map { it.position }.toSet().all { position -> roads.any { it.position == position } })
    }

    @Test
    fun `closed loop counts all its roads and a loop with tail counts together`() {
        assertEquals(6, longestFor(loopRoads("p1")).size)
        assertEquals(8, longestFor(loopRoads("p1", tailLength = 2)).size)
    }

    @Test
    fun `opponent building splits road at vertex but endpoint building does not shorten it`() {
        val chain = chainRoads("p1", 5)
        val blockedMiddle = longestFor(chain, listOf(building(chainVertices[2], "p2")))
        assertEquals(3, blockedMiddle.size)

        val blockedByCity = longestFor(
            chain,
            listOf(building(chainVertices[2], "p2", CatanIntersectionObjectType.CITY))
        )
        assertEquals(3, blockedByCity.size)

        val blockedEndpoint = longestFor(chain, listOf(building(chainVertices[5], "p2")))
        assertEquals(5, blockedEndpoint.size)
    }

    @Test
    fun `own building does not interrupt the road`() {
        val chain = chainRoads("p1", 5)
        val longest = longestFor(chain, listOf(building(chainVertices[2], "p1")))
        assertEquals(5, longest.size)
    }

    @Test
    fun `longest road picks largest disconnected component`() {
        val roads = chainRoads("p1", 5, offsetIndex = 0) + chainRoads("p1", 3, offsetIndex = 1)
        assertEquals(5, longestFor(roads).size)
    }

    @Test
    fun `player without roads has empty longest road`() {
        assertTrue(longestFor(emptyList()).isEmpty())
    }

    // ---------------------------------------------------------------- service integration

    private class FakeContext(
        override val game: Game,
        initialSettings: JsonObject,
        initialPublic: JsonElement,
        initialPrivate: JsonElement?
    ) : GameContext {
        private var settingsValue = initialSettings
        private var publicValue = initialPublic
        private var privateValue = initialPrivate

        override val settings: JsonObject get() = settingsValue
        override val publicState: JsonElement get() = publicValue
        override val privateState: JsonElement? get() = privateValue

        override fun updatePublicState(value: JsonElement) {
            publicValue = value
        }

        override fun updatePrivateState(value: JsonElement?) {
            privateValue = value
        }

        override fun updateSettings(value: JsonElement) {
            settingsValue = value.jsonObject
        }

        override fun publishPublicState() = Unit

        override fun notify(peerId: String?, message: String, params: JsonElement?) = Unit
    }

    private fun gameWithThreePlayers() = Game(
        id = "catan-longest-road-test",
        owner = "p1",
        name = "Catan",
        type = CATAN_TYPE,
        players = mutableListOf(player("p1"), player("p2"), player("p3")),
        created = nowIso()
    )

    private fun finishActionWith(
        roads: List<CatanRoad>,
        intersections: List<CatanIntersection> = emptyList(),
        currentHolderId: String? = null,
        storedLongestPath: List<CatanRoad> = emptyList()
    ): CatanPublicGameState {
        val game = gameWithThreePlayers()
        val settings = service.getDefaultSettings()
        val started = service.startGame(game, settings)
        val ctx = FakeContext(game, settings, started.publicState, started.privateState)
        val public = decodeTree<CatanPublicGameState>(ctx.publicState)
        public.phase = CatanGamePhase.PLAYER_TURN
        public.activePlayerIndex = 0
        public.field = fieldWith(roads, intersections)
        public.longestRoad = storedLongestPath.toMutableList()
        if (currentHolderId != null) {
            public.playersStates.first { it.playerId == currentHolderId }
                .specialCards += CatanSpecialCard.LONGEST_ROAD
        }
        ctx.updatePublicState(encodeTree(public))

        runBlocking {
            service.performAction(ctx, encodeTree(CatanEndTurnAction()), "p1")
        }
        return decodeTree(ctx.publicState)
    }

    private fun CatanPublicGameState.holderIds(): List<String> =
        playersStates
            .filter { CatanSpecialCard.LONGEST_ROAD in it.specialCards }
            .map { it.playerId }

    private fun CatanPublicGameState.pointsOf(playerId: String): Int =
        playersStates.first { it.playerId == playerId }.points

    @Test
    fun `sole player with at least five roads takes the card`() {
        val p2Path = chainRoads("p2", 5, offsetIndex = 0)
        val state = finishActionWith(
            roads = p2Path + chainRoads("p3", 4, offsetIndex = 1)
        )

        assertEquals(listOf("p2"), state.holderIds())
        assertEquals(2, state.pointsOf("p2"))
        assertEquals(0, state.pointsOf("p1"))
        assertEquals(5, state.longestRoad.size)
        assertTrue(state.longestRoad.all { it.playerId == "p2" })
    }

    @Test
    fun `first place tie without a holder awards no card`() {
        val state = finishActionWith(
            roads = chainRoads("p2", 5, offsetIndex = 0) + chainRoads("p3", 5, offsetIndex = 1)
        )

        assertTrue(state.holderIds().isEmpty())
        assertTrue(state.longestRoad.isEmpty())
        assertEquals(0, state.pointsOf("p1"))
        assertEquals(0, state.pointsOf("p2"))
        assertEquals(0, state.pointsOf("p3"))
    }

    @Test
    fun `current holder keeps the card when tied`() {
        val p2Path = chainRoads("p2", 5, offsetIndex = 1)
        val state = finishActionWith(
            roads = chainRoads("p1", 5, offsetIndex = 0) + p2Path,
            currentHolderId = "p2",
            storedLongestPath = p2Path
        )

        assertEquals(listOf("p2"), state.holderIds())
        assertEquals(2, state.pointsOf("p2"))
        assertEquals(0, state.pointsOf("p1"))
        assertEquals(5, state.longestRoad.size)
        assertTrue(state.longestRoad.all { it.playerId == "p2" })
    }

    @Test
    fun `holder loses the card and points when road is cut below five and nobody qualifies`() {
        val oldPath = chainRoads("p1", 6, offsetIndex = 0)
        val state = finishActionWith(
            roads = oldPath,
            intersections = listOf(building(chainVertices[3], "p2")),
            currentHolderId = "p1",
            storedLongestPath = oldPath
        )

        assertTrue(state.holderIds().isEmpty())
        assertTrue(state.longestRoad.isEmpty())
        assertEquals(0, state.pointsOf("p1"))
    }

    @Test
    fun `holder loses the card to a strict new leader after the old road is cut`() {
        val oldPath = chainRoads("p1", 6, offsetIndex = 0)
        val state = finishActionWith(
            roads = oldPath + chainRoads("p2", 5, offsetIndex = 1),
            intersections = listOf(building(chainVertices[3], "p2")),
            currentHolderId = "p1",
            storedLongestPath = oldPath
        )

        assertEquals(listOf("p2"), state.holderIds())
        // p2 has 1 point for the blocking settlement plus 2 for Longest Road.
        assertEquals(3, state.pointsOf("p2"))
        assertEquals(0, state.pointsOf("p1"))
        assertEquals(5, state.longestRoad.size)
        assertTrue(state.longestRoad.all { it.playerId == "p2" })
    }

    @Test
    fun `tie between two new leaders above old holder leaves the card unassigned`() {
        val oldPath = chainRoads("p1", 6, offsetIndex = 0)
        val state = finishActionWith(
            roads = oldPath +
                chainRoads("p2", 5, offsetIndex = 1) +
                chainRoads("p3", 5, offsetIndex = 2),
            intersections = listOf(building(chainVertices[3], "p2")),
            currentHolderId = "p1",
            storedLongestPath = oldPath
        )

        assertTrue(state.holderIds().isEmpty())
        assertTrue(state.longestRoad.isEmpty())
        assertEquals(0, state.pointsOf("p1"))
        // p2 still gets 1 point for the blocking settlement, but no Longest Road points.
        assertEquals(1, state.pointsOf("p2"))
        assertEquals(0, state.pointsOf("p3"))
    }

    @Test
    fun `holder keeps card when still leading but highlight follows current path`() {
        val storedOldPath = chainRoads("p1", 6, startVertex = 0)
        val currentPath = chainRoads("p1", 5, offsetIndex = 1)
        val state = finishActionWith(
            roads = currentPath + chainRoads("p2", 4, offsetIndex = 2),
            currentHolderId = "p1",
            storedLongestPath = storedOldPath
        )

        assertEquals(listOf("p1"), state.holderIds())
        assertEquals(2, state.pointsOf("p1"))
        assertEquals(5, state.longestRoad.size)
        assertEquals(currentPath.map { it.position }.toSet(), state.longestRoad.map { it.position }.toSet())
        assertTrue(state.longestRoad.all { it.playerId == "p1" })
    }
}
