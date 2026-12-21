package com.lolita.app.ui.screen.square

import android.content.ContextWrapper
import android.graphics.Bitmap
import androidx.compose.material3.Surface
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.lolita.app.data.file.ImageFileHelper
import com.lolita.app.data.local.LolitaDatabase
import com.lolita.app.data.repository.*
import com.lolita.app.data.square.*
import com.lolita.app.ui.theme.LolitaTheme
import com.lolita.app.ui.theme.SkinType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.ServerSocket
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class SquareDirectoryRefreshTest {
    @get:Rule val compose = createComposeRule()
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val root = File(inst.targetContext.cacheDir, "directory-${UUID.randomUUID()}")
    private val context = object : ContextWrapper(inst.targetContext) {
        override fun getFilesDir() = File(root, "files").apply { mkdirs() }
        override fun getNoBackupFilesDir() = File(root, "no-backup").apply { mkdirs() }
    }
    private lateinit var db: LolitaDatabase
    private lateinit var drafts: ItemDraftRepository
    private lateinit var repo: SquareRepository
    private lateinit var server: ServerSocket
    private lateinit var worker: Thread
    private val models = ViewModelStore()
    private val gson = GsonBuilder().serializeNulls().create()
    private val image = Bitmap.createBitmap(32, 40, Bitmap.Config.ARGB_8888).let { bitmap ->
        bitmap.eraseColor(0xff775599.toInt())
        ByteArrayOutputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it); bitmap.recycle(); it.toByteArray() }
    }
    private val sha = MessageDigest.getInstance("SHA-256").digest(image).joinToString("") { "%02x".format(it) }
    private val asset = SquareAsset("images/$sha.png", sha, image.size.toLong(), 32, 40)
    private val full = fixture()
    @Volatile private var hidden = false
    @Volatile private var hideAll = false
    @Volatile private var failure = ""
    @Volatile private var afterFeed = false
    @Volatile private var omitHistoricalChange = false
    private val feedReceived = CountDownLatch(1)
    private val releaseFeed = CountDownLatch(1)
    private val base get() = "http://127.0.0.1:${server.localPort}"
    private val index get() = File(context.filesDir, "square_catalog/catalog.json")
    private fun <T> io(block: suspend () -> T): T = runBlocking(Dispatchers.IO) { block() }

    private fun fixture(): SquareCatalog {
        fun product(id: String, shop: String): SquareProduct {
            val props = mapOf("颜色分类" to "蓝色JSK", "尺码" to "M")
            val sku = SquareSku("sku", "$id:sku", id, props, "199", "全款", "未知", "JSK", "蓝色", "M", "单品",
                listOf(SquarePart("JSK", "JSK", "JSK", false, "蓝色", "M", "独立SKU", null)), emptyList(), false, props, id, listOf(asset.path))
            return SquareProduct(id, 1, shop, "商品-$id", "https://item.taobao.com/item.htm?id=${id.drop(1)}", "2026-12-21", "FULL", "全款",
                listOf(sku), JsonObject(), listOf(SquareImage(asset.path, "main", 0, "")))
        }
        fun event(id: String, shop: String, title: String, vararg products: String) = SquareEvent(id, 1, shop, id, id, title,
            "", "上新", "开售", "未知", "199", "全款", "", "", "", "2026-12-21", products.toList())
        return SquareCatalog(packageId = "directory-fixture", title = "测试目录", capturedAt = "2026-12-21",
            shops = listOf(SquareShop("shop-a", "保留店铺", 1), SquareShop("shop-b", "临时隐藏店铺", 1)),
            events = listOf(event("event-a", "shop-a", "保留动态", "p1", "p2"), event("event-b", "shop-b", "隐藏店铺动态", "p3"),
                event("event-c", "shop-a", "单独隐藏动态", "p4")),
            products = listOf(product("p1", "shop-a"), product("p2", "shop-a"), product("p3", "shop-b"), product("p4", "shop-a")),
            assets = listOf(asset))
    }

    private fun current() = when {
        hideAll -> full.copy(shops = emptyList(), events = emptyList(), products = emptyList())
        hidden -> full.copy(shops = full.shops.take(1), events = listOf(full.events.first()), products = full.products.take(1))
        else -> full
    }

    private fun partialArchive() = full.copy(shops = full.shops.take(1), events = full.events.take(1), products = full.products.take(2))

    @Before fun setup() {
        db = Room.inMemoryDatabaseBuilder(context, LolitaDatabase::class.java).build()
        drafts = ItemDraftRepository(db, ItemRepository(db.itemDao(), database = db, context = context))
        repo = SquareRepository(context, db, drafts, defaultServiceUrl = "")
        ImageFileHelper.configure(context, db)
        server = ServerSocket(0)
        worker = Thread {
            try {
                while (!server.isClosed) server.accept().use { socket ->
                    val input = socket.getInputStream().bufferedReader()
                    val route = input.readLine().split(' ')[1]
                    while (!input.readLine().isNullOrEmpty()) { }
                    var status = 200
                    val body = when {
                        route == "/v1/health" -> """{"format":"lolita.square.api","schemaVersion":1,"serverId":"directory-test"}""".toByteArray()
                        route.startsWith("/v1/square/changes") -> {
                            val after = Regex("after=([0-9]+)").find(route)!!.groupValues[1].toLong()
                            val changes = when {
                                failure == "advance" && afterFeed -> listOf(mapOf("seq" to after + 1L, "catalog" to full))
                                failure == "partial" && after == 1L -> listOf(mapOf("seq" to 2L, "catalog" to full))
                                failure == "partial" && after == 2L -> { status = 503; emptyList() }
                                after == 0L -> listOf(mapOf("seq" to 1L, "catalog" to if (omitHistoricalChange) partialArchive() else full))
                                else -> emptyList()
                            }
                            val cursor = changes.lastOrNull()?.get("seq") ?: after
                            gson.toJson(mapOf("serverId" to if (afterFeed && failure == "identity") "other-server" else "directory-test",
                                "cursor" to cursor, "hasMore" to (failure == "partial" && after == 1L), "changes" to changes)).toByteArray()
                        }
                        route == "/v1/square/feed" -> {
                            afterFeed = true
                            if (failure == "delayed") { feedReceived.countDown(); releaseFeed.await(10, TimeUnit.SECONDS) }
                            if (failure == "feed") { status = 503; "{}".toByteArray() }
                            else current().let { c ->
                                val feed = gson.toJsonTree(mapOf("shops" to c.shops, "events" to c.events, "products" to c.products)).asJsonObject
                                if (failure == "paged-feed") feed.addProperty("next", "event-c")
                                gson.toJson(feed).toByteArray()
                            }
                        }
                        route.startsWith("/v1/images/") -> image
                        else -> { status = 404; byteArrayOf() }
                    }
                    socket.getOutputStream().write(("HTTP/1.1 $status Result\r\nContent-Length: ${body.size}\r\nX-Content-SHA256: $sha\r\nConnection: close\r\n\r\n").toByteArray() + body)
                }
            } catch (_: java.net.SocketException) { }
        }.apply { isDaemon = true; start() }
        io { repo.configureService(base) }
    }

    @After fun cleanup() {
        releaseFeed.countDown(); inst.runOnMainSync { models.clear() }; server.close(); worker.join(1000)
        ImageFileHelper.configure(inst.targetContext, com.lolita.app.di.AppModule.database())
        db.close(); root.deleteRecursively()
    }

    private fun refresh() { afterFeed = false; io { repo.refreshSilently() } }
    private fun reopen() { repo = SquareRepository(context, db, drafts, defaultServiceUrl = ""); io { repo.load() } }
    private fun visibleIds() = repo.catalog.value!!.products.map { it.id }

    @Test fun legacyCacheHidesMissingDirectoryAndRecoversWithSameIdsAndPrivateWish() {
        refresh()
        // Exact 2.79.8 on-disk format, including the existing cursor marker.
        val legacy = JsonParser.parseString(index.readText()).asJsonObject.apply { remove("directoryVisibility") }
        index.writeText(legacy.toString())
        val state = File(index.parentFile, "network-state.json")
        val marker = JsonParser.parseString(state.readText()).asJsonObject
        marker.addProperty("catalogSha256", MessageDigest.getInstance("SHA-256").digest(index.readBytes()).joinToString("") { "%02x".format(it) })
        state.writeText(marker.toString())
        reopen()
        assertEquals(full, repo.catalog.value)
        val event = full.events[1]
        val part = SquareBrowse.parts(full, event).single()
        val request = SquareBrowse.request(full, event, listOf(SquareBrowseChoice(part.key, "蓝色", "M")), false)
        val added = io { repo.addWishes(request) }
        val item = io { db.itemDao().getItemById(added.itemIds.single()) }!!
        val privateImage = File(item.imageUrls.first()).readBytes()
        val sources = io { db.orderImportDao().sources() }
        val original = io { repo.fetchImage(asset.path, false) }
        hidden = true
        refresh()
        assertEquals(listOf("p1"), visibleIds())
        assertEquals(listOf("event-a"), repo.catalog.value!!.events.map { it.id })
        assertEquals(listOf("shop-a"), repo.catalog.value!!.shops.map { it.id })
        val persisted = JsonParser.parseString(index.readText()).asJsonObject
        assertEquals(4, persisted["products"].asJsonArray.size())
        assertEquals(3, persisted["events"].asJsonArray.size())
        assertArrayEquals(image, original.readBytes())
        assertEquals(item, io { db.itemDao().getItemById(item.id) })
        assertEquals(sources, io { db.orderImportDao().sources() })
        assertArrayEquals(privateImage, File(item.imageUrls.first()).readBytes())
        assertTrue(runCatching { io { repo.addWishes(request) } }.isFailure)
        io { repo.configureService("") }; reopen(); refresh()
        assertEquals(listOf("p1"), visibleIds())
        io { repo.configureService(base) }; hidden = false; refresh()
        assertEquals(full, repo.catalog.value)
        assertEquals(item, io { db.itemDao().getItemById(item.id) })
        val existing = io { repo.addWishes(request) }
        assertEquals(0, existing.added)
        assertEquals(listOf(item.id), existing.itemIds)
    }

    @Test fun failedPartialOrInconsistentDirectoryNeverHidesExistingRows() {
        refresh(); assertEquals(full, repo.catalog.value)
        hidden = true
        for (mode in listOf("feed", "paged-feed", "identity", "advance", "partial")) {
            failure = mode; refresh(); assertEquals(full, repo.catalog.value)
            reopen(); assertEquals(full, repo.catalog.value)
        }
        failure = ""; refresh(); assertEquals(listOf("p1"), visibleIds())
        hidden = false; failure = "feed"; refresh(); assertEquals(listOf("p1"), visibleIds())
        failure = ""; refresh(); assertEquals(full, repo.catalog.value)
    }

    @Test fun newInstallRecoversRestoredRecordWhoseOldChangeWasSkipped() {
        hidden = true; omitHistoricalChange = true; refresh()
        assertEquals(listOf("p1"), visibleIds())
        hidden = false; omitHistoricalChange = false; refresh()
        assertEquals(full, repo.catalog.value)
    }

    @Test fun oldResponseCannotCommitAfterAddressChangesEvenWhenChangedBack() {
        refresh(); hidden = true; failure = "delayed"; afterFeed = false
        io {
            coroutineScope {
                val pending = async { repo.refreshSilently() }
                assertTrue(feedReceived.await(10, TimeUnit.SECONDS))
                repo.configureService(""); repo.configureService(base)
                releaseFeed.countDown(); pending.await()
            }
        }
        assertEquals(full, repo.catalog.value)
        failure = ""; refresh(); assertEquals(listOf("p1"), visibleIds())
    }

    @Test fun authoritativeEmptyDirectoryStaysHiddenOfflineAndRestores() {
        refresh(); hideAll = true; refresh()
        assertTrue(repo.catalog.value!!.events.isEmpty())
        assertTrue(repo.catalog.value!!.shops.isEmpty())
        assertTrue(visibleIds().isEmpty())
        reopen(); assertTrue(visibleIds().isEmpty())
        hideAll = false; refresh(); assertEquals(full, repo.catalog.value)
    }

    @Test fun realFeedRefreshClosesHiddenDetailAndRetainsVisibleShop() {
        refresh()
        lateinit var vm: SquareViewModel
        inst.runOnMainSync { vm = SquareViewModel(repo, SavedStateHandle(), MutableStateFlow(true)); models.put("square", vm) }
        compose.setContent { LolitaTheme(SkinType.DEFAULT, false) { Surface { SquareScreen({}, {}, vm) } } }
        compose.waitUntil(10000) { vm.busy.value == null && vm.catalog.value != null }
        compose.runOnIdle { vm.open("event-b") }
        compose.onNodeWithTag("square-product").assertExists()
        hidden = true
        compose.runOnIdle { vm.refresh() }
        compose.waitUntil(15000) { !vm.refreshing.value && vm.eventId.value == null }
        compose.onNodeWithTag("square-feed").assertExists()
        compose.onAllNodesWithText("隐藏店铺动态", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("保留动态", substring = true).assertAny(hasText("保留动态", substring = true))
        assertEquals(listOf("p1"), visibleIds())
    }
}
