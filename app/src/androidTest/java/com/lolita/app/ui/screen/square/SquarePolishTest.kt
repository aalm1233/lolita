package com.lolita.app.ui.screen.square

import android.content.Context
import android.content.Intent
import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.ContextWrapper
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.google.gson.JsonParser
import com.lolita.app.data.file.*
import com.lolita.app.data.local.LolitaDatabase
import com.lolita.app.data.local.entity.*
import com.lolita.app.data.preferences.AppPreferences
import com.lolita.app.data.repository.*
import com.lolita.app.data.square.*
import com.lolita.app.domain.model.ItemComposition
import com.lolita.app.domain.model.CategorySemantic
import com.lolita.app.domain.usecase.AddSquareWishUseCase
import com.lolita.app.ui.screen.common.GalleryCard
import com.lolita.app.ui.screen.common.GalleryCardCaption
import com.lolita.app.ui.screen.item.ItemCardData
import com.lolita.app.ui.theme.*
import com.lolita.app.ui.theme.skin.component.SkinArtBackground
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.*
import org.junit.Assert.*
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.UUID

/** Dedicated AVD only. Current public package is pushed to /sdcard/Download/square-polish.zip. */
class SquarePolishTest {
    @get:Rule val compose = createComposeRule()
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val target = inst.targetContext
    private val testRoot = File(target.cacheDir, "browse-${UUID.randomUUID()}")
    private val context = object : ContextWrapper(target) {
        override fun getFilesDir() = File(testRoot, "files").apply { mkdirs() }
        override fun getCacheDir() = File(testRoot, "cache").apply { mkdirs() }
        override fun getNoBackupFilesDir() = File(testRoot, "no-backup").apply { mkdirs() }
    }
    private lateinit var db: LolitaDatabase
    private lateinit var repo: SquareRepository
    private lateinit var drafts: ItemDraftRepository
    private var model: SquareViewModel? = null
    private val store = ViewModelStore()
    private val settingsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val skin = mutableStateOf(SkinType.CLASSIC)
    private val dark = mutableStateOf(false)
    private val money = MutableStateFlow(true)
    private var openedId = 0L
    private var wishOpened = false
    private val outgoing = mutableListOf<Intent>()
    private var linkMode = "app"
    private lateinit var host: android.view.View
    private fun <T> io(block: suspend () -> T) = runBlocking(Dispatchers.IO) { block() }
    @Before fun setup() {
        db = Room.inMemoryDatabaseBuilder(context, LolitaDatabase::class.java).build()
        drafts = ItemDraftRepository(db, ItemRepository(db.itemDao(), database = db, context = context))
        repo = SquareRepository(context, db, drafts, defaultServiceUrl="")
        ImageFileHelper.configure(context, db)
        io { repo.load() }
    }
    @After fun cleanup() {
        inst.runOnMainSync { store.clear() }
        settingsScope.cancel()
        io { db.close() }
        testRoot.deleteRecursively()
        ImageFileHelper.configure(target, com.lolita.app.di.AppModule.database())
    }
    private fun imported(scrollable: Boolean = false, scrollKind: String? = null, fixtureName: String = "square-polish"): SquareCatalog = io {
        val input = File(target.cacheDir, "$fixtureName-public-fixture.zip")
        if (!input.isFile) {
            val fd = inst.uiAutomation.executeShellCommand("cat /sdcard/Download/$fixtureName.zip")
            FileInputStream(fd.fileDescriptor).use { source -> input.outputStream().use { source.copyTo(it) } }; fd.close()
        }
        val preview = repo.preview(Uri.fromFile(input)) {}
        val ready = if (scrollable) {
            // Repeat public content only in this isolated fixture to guarantee a long feed.
            val available = SquareVisibility.events(preview.catalog).filter {
                it.canRegister && (scrollKind == null || SquareEventPresentation.kind(it) == scrollKind)
            }
            val templates = if (scrollKind == null) available.take(1) else available
            val extraCount = if (scrollKind == null) 8 else 14
            val extra = (1..extraCount).map { index ->
                val event = templates[(index - 1) % templates.size]
                event.copy(id = "scroll-fixture-$index", designId = "scroll-design-$index",
                    batchId = "scroll-batch-$index", title = "滚动验收 $index · ${event.title}")
            }
            preview.copy(catalog = preview.catalog.copy(events = preview.catalog.events + extra)).also {
                SquarePackage.validate(it.catalog)
            }
        } else preview
        repo.apply(ready)
        repo.catalog.value!!
    }
    private fun show() {
        val settings = PreferenceDataStoreFactory.create(scope = settingsScope) {
            File(testRoot, "settings.preferences_pb")
        }
        inst.runOnMainSync {
            model = SquareViewModel(repo, SavedStateHandle(), money, AppPreferences(context, settings))
            store.put("square", model!!)
        }
        compose.setContent {
            val view = LocalView.current
            SideEffect { host = view; (view.context as android.app.Activity).window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE) }
            val cfg = Configuration(LocalConfiguration.current).apply { uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or if (dark.value) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO }
            val base = LocalContext.current
            val linkContext = remember(base) { object : ContextWrapper(base) {
                override fun startActivity(intent: Intent) {
                    if (intent.action != Intent.ACTION_VIEW) { super.startActivity(intent); return }
                    outgoing.add(Intent(intent))
                    when (linkMode) {
                        "browser" -> if (intent.`package` != null) throw ActivityNotFoundException()
                        "blocked" -> throw SecurityException("controlled blocked handler")
                    }
                }
            } }
            CompositionLocalProvider(LocalConfiguration provides cfg, LocalContext provides linkContext) {
                LolitaTheme(skin.value, dark.value) {
                    Surface(color = MaterialTheme.colorScheme.background) {
                        Box(Modifier.fillMaxSize()) { SkinArtBackground(); SquareScreen({}, { openedId = it }, model!!, { wishOpened = true }) }
                    }
                }
            }
        }
        compose.waitUntil(15000) { model!!.busy.value == null }
    }
    private fun screenshot(name: String) {
        compose.waitForIdle(); inst.waitForIdleSync(); android.os.SystemClock.sleep(350)
        val dir = File(target.filesDir, "square-polish-native").apply { mkdirs() }
        val bitmap = inst.uiAutomation.takeScreenshot()
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }; bitmap.recycle()
    }

    private fun open(id: String) { compose.runOnIdle { model!!.open(id) }; compose.waitForIdle() }
    private fun scroll(tag: String) = compose.onNodeWithTag("square-product").performScrollToNode(hasTestTag(tag))
    private fun category(label: String): SemanticsNodeInteraction = compose.onNodeWithTag("square-kind-$label").also {
        if (target.resources.configuration.fontScale >= 1.5f) it.performScrollTo()
    }

    @Test fun waterfallFitsCoverRatiosAndKeepsBrowsingContextAcrossSevenSkins() {
        val catalog = imported(scrollable = true, scrollKind = "现货")
        show()
        val events = SquareBrowseFilter(kind = "现货").events(catalog)
        val large = target.resources.configuration.fontScale >= 1.5f
        val portrait = events.first { it.id == "liana" }
        val shopName = catalog.shops.first { it.id == portrait.shopId }.name
        val gridDate = SquareEventPresentation.time(portrait, catalog.capturedAt).summary
        val gridPrice = SquarePresentation.price(SquareBrowseFilter(kind = "现货").rows(catalog, portrait))
        fun portraitText(text: String) = compose.onNode(
            hasText(text) and hasAnyAncestor(hasTestTag("square-event-${portrait.id}")),
            useUnmergedTree = true
        )
        fun event(id: String) = compose.onNodeWithTag("square-event-$id")
        fun cover(id: String) = compose.onNodeWithTag("square-cover-$id", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val feed = compose.onNodeWithTag("square-feed")
        val display = compose.onNodeWithTag("square-display")
        fun selectMode(current: String, next: String) {
            compose.onNodeWithContentDescription("展示方式，当前$current").assertIsDisplayed()
            display.performClick()
            compose.waitUntil(5000) { model!!.waterfall.value == (next == "瀑布流") }
        }

        category("现货").performClick()
        val gridCover = cover(portrait.id)
        assertEquals(0.8f, gridCover.width / gridCover.height, 0.02f)
        portraitText(gridDate).assertExists()
        portraitText(gridPrice).assertExists()
        selectMode("网格", "瀑布流")
        for (type in SkinType.entries) for (night in listOf(false, true)) {
            compose.runOnIdle { skin.value = type; dark.value = night }
            feed.performScrollToIndex(0)
            val portraitCover = cover(portrait.id)
            assertEquals(0.75f, portraitCover.width / portraitCover.height, 0.02f)
            val portraitCard = event(portrait.id).fetchSemanticsNode().boundsInRoot
            assertEquals("Card ends at the image edge", portraitCover.bottom, portraitCard.bottom, 1f)
            val title = portraitText(portrait.title).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val storeLabel = portraitText(shopName).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue(title.top >= portraitCover.top && storeLabel.bottom <= portraitCover.bottom)
            assertTrue(title.bottom <= storeLabel.top)
            portraitText(gridDate).assertDoesNotExist()
            portraitText(gridPrice).assertDoesNotExist()
            if (!large) {
                val square = cover("victoria")
                assertEquals(1f, square.width / square.height, 0.02f)
                assertTrue("Second column starts alongside the portrait", square.left > portraitCover.left)
                assertEquals(portraitCover.top, square.top, 1f)
                val third = cover("scroll-fixture-1")
                assertEquals("The third cover follows the shorter column", square.left, third.left, 1f)
                assertTrue(third.top < event(portrait.id).fetchSemanticsNode().boundsInRoot.bottom)
            }
            screenshot("waterfall-${type.name.lowercase()}-${if (night) "dark" else "light"}")
        }

        val controls = compose.onNodeWithTag("square-controls")
        val header = controls.fetchSemanticsNode().boundsInRoot
        val last = events.last()
        feed.performScrollToNode(hasTestTag("square-event-${last.id}"))
        event(portrait.id).assertIsNotDisplayed()
        assertEquals(header.top, controls.fetchSemanticsNode().boundsInRoot.top, 1f)
        event(last.id).performClick()
        compose.onNodeWithTag("square-detail-topbar").assertIsDisplayed()
        compose.runOnIdle { model!!.back() }
        event(last.id).assertIsDisplayed()
        category("现货").assertIsSelected()
        compose.onNodeWithContentDescription("展示方式，当前瀑布流").assertIsDisplayed()

        val anchorIndex = 4
        feed.performScrollToIndex(anchorIndex)
        selectMode("瀑布流", "网格")
        event(events[anchorIndex].id).assertIsDisplayed()
        event(portrait.id).assertIsNotDisplayed()
        selectMode("网格", "瀑布流")
        event(events[anchorIndex].id).assertIsDisplayed()

        compose.onNodeWithTag("square-search-open").performClick()
        compose.waitUntil(10000) { ViewCompat.getRootWindowInsets(host)?.isVisible(WindowInsetsCompat.Type.ime()) == true }
        compose.onNodeWithTag("square-search").performTextInput("no-result")
        compose.onNodeWithText("暂无商品").assertIsDisplayed()
        screenshot("waterfall-search-empty-ime")
        compose.onNodeWithText("取消").performClick()
        compose.runOnIdle { model!!.set("shop", portrait.shopId); money.value = false }
        compose.onNodeWithTag("square-shop-chip").assertIsDisplayed()
        compose.onAllNodes(hasText("¥", substring = true)).assertCountEquals(0)
        selectMode("瀑布流", "网格")
        compose.onNodeWithTag("square-shop-chip").assertIsDisplayed()
        category("现货").assertIsSelected()
    }

    @Test fun waterfallCaptionFadesFromThePhotoAndKeepsWhiteLabelsReadable() {
        val backdrop = mutableStateOf(Color.White)
        compose.setContent {
            LolitaTheme(SkinType.CLASSIC, darkTheme = false) {
                Box(Modifier.size(180.dp, 184.dp).background(backdrop.value).testTag("photo")) {
                    GalleryCardCaption("瀑布流标题", "浅底示例店铺", strongContrast = true)
                }
            }
        }
        val photo = compose.onNodeWithTag("photo")
        val cover = photo.fetchSemanticsNode().boundsInRoot
        val title = compose.onNodeWithText("瀑布流标题").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val shop = compose.onNodeWithText("浅底示例店铺").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val titleY = (title.top - cover.top).toInt()
        val shopY = (shop.top - cover.top).toInt()
        val fade = (cover.width * 26f / 180f).toInt()
        val x = (cover.width * 4f / 180f).toInt()
        for (background in listOf(Color.White, Color(0xFF222222))) {
            compose.runOnIdle { backdrop.value = background }
            val pixels = photo.captureToImage().toPixelMap()
            val top = pixels[x, titleY - fade + 1]
            val midpoint = pixels[x, titleY - fade / 2]
            val titleBackground = pixels[x, titleY + 2]
            val shopBackground = pixels[x, shopY + 2]
            assertEquals("The edge of the fade should stay part of the photograph", background.red, top.red, .03f)
            assertTrue("The midpoint should be between photo and title shade", midpoint.red in titleBackground.red..top.red)
            assertTrue("White photo shows a progressive fade", background != Color.White || midpoint.red in 0.70f..0.94f)
            val subtitleColor = Color.White.copy(alpha = .8f).compositeOver(shopBackground)
            assertTrue((Color.White.luminance() + .05f) / (titleBackground.luminance() + .05f) >= 4.5f)
            assertTrue((subtitleColor.luminance() + .05f) / (shopBackground.luminance() + .05f) >= 4.5f)
        }
    }

    @Test fun productPhotoAndIdentityAlignAbovePartChoicesAcrossSevenSkins() {
        val catalog = imported()
        val event = catalog.events.single { it.id == "dorothy-cotton" }
        val shopName = catalog.shops.single { it.id == event.shopId }.name
        val identity = "$shopName · ${event.title.substringBefore(" · ")}"
        show()
        open(event.id)
        for (type in SkinType.entries) for (night in listOf(false, true)) {
            compose.runOnIdle { skin.value = type; dark.value = night }
            val container = compose.onNodeWithTag("square-product").getUnclippedBoundsInRoot()
            val frame = compose.onNodeWithTag("square-product-images").assertIsDisplayed().getUnclippedBoundsInRoot()
            val source = compose.onNodeWithText(identity).assertIsDisplayed().getUnclippedBoundsInRoot()
            val title = compose.onNodeWithTag("square-product-title").assertIsDisplayed().getUnclippedBoundsInRoot()
            val parts = compose.onNodeWithTag("square-part-list").assertIsDisplayed().getUnclippedBoundsInRoot()
            assertEquals(16f, (frame.left - container.left).value, .75f)
            assertEquals(16f, (container.right - frame.right).value, .75f)
            assertEquals(frame.left, source.left)
            assertEquals(frame.left, title.left)
            assertEquals(frame.left, parts.left)
            assertTrue(frame.bottom <= source.top && source.bottom <= title.top && title.bottom <= parts.top)
            compose.onNodeWithTag("square-add-wish").assertIsDisplayed()
            screenshot("refined-detail-${type.name.lowercase()}-${if (night) "dark" else "light"}")
        }
    }

    @Test fun wardrobeGalleryRetainsNameBrandSpecsAndClick() {
        val item = Item(brandId = 1, categoryId = 1, name = "花园洋装", description = "",
            status = ItemStatus.OWNED, size = "M", colors = listOf("蓝色"))
        val data = ItemCardData(item, "衣橱品牌", null, "连衣裙", null, false)
        var opened = false
        compose.setContent {
            LolitaTheme(SkinType.CLASSIC, darkTheme = false) {
                Box(Modifier.width(160.dp)) {
                    GalleryCard(data, onClick = { opened = true }, onLongClick = {})
                }
            }
        }
        compose.onNodeWithText("衣橱品牌").assertIsDisplayed()
        compose.onNodeWithText("连衣裙 · M · 蓝色").assertIsDisplayed()
        compose.onNodeWithText("花园洋装").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(opened) }
    }

    @Test fun topControlsStayVisibleWhileProductsScrollAcrossSevenSkinsAndModes() {
        val c = imported(scrollable = true); show()
        val (kind, events) = SquareVisibility.events(c).groupBy { SquareEventPresentation.kind(it) }
            .maxBy { it.value.size }
        assertTrue("Fixture must contain enough products to scroll", events.size >= 4)
        compose.runOnIdle { model!!.set("kind", kind) }
        for (type in SkinType.entries) for (night in listOf(false, true)) {
            compose.runOnIdle { skin.value = type; dark.value = night }
            compose.onNodeWithTag("square-feed").performScrollToIndex(0)
            val before = compose.onNodeWithTag("square-controls").fetchSemanticsNode().boundsInRoot
            val suffix = "${type.name.lowercase()}-${if (night) "dark" else "light"}"
            screenshot("pinned-before-$suffix")
            compose.onNodeWithTag("square-feed").performScrollToNode(hasTestTag("square-event-${events.last().id}"))
            compose.onNodeWithTag("square-event-${events.first().id}").assertIsNotDisplayed()
            compose.onNodeWithTag("square-controls").assertIsDisplayed()
            val after = compose.onNodeWithTag("square-controls").fetchSemanticsNode().boundsInRoot
            assertEquals("Controls top must stay fixed after product scroll", before.top, after.top, 1f)
            assertEquals("Controls height must stay fixed after product scroll", before.height, after.height, 1f)
            compose.onNodeWithTag("square-search-open").assertIsDisplayed()
            category(kind).assertIsDisplayed().assertIsSelected()
            compose.onNodeWithTag("square-filter-button").assertIsDisplayed()
            screenshot("pinned-scrolled-$suffix")
            compose.onNodeWithTag("square-filter-button").performClick()
            compose.onNodeWithTag("square-filter-done").assertIsDisplayed().performClick()
            compose.onNodeWithTag("square-controls").assertIsDisplayed()
        }
    }

    @Test fun scrolledFeedSearchKeyboardFiltersAndDetailReturnRemainUsable() {
        val c = imported(scrollable = true); show()
        val (kind, events) = SquareVisibility.events(c).groupBy { SquareEventPresentation.kind(it) }
            .maxBy { it.value.size }
        compose.runOnIdle { model!!.set("kind", kind) }
        compose.onNodeWithTag("square-feed").performScrollToNode(hasTestTag("square-event-${events.last().id}"))
        compose.onNodeWithTag("square-search-open").assertIsDisplayed().performClick()
        compose.onNodeWithTag("square-search").assertIsFocused()
        compose.waitUntil(10000) { ViewCompat.getRootWindowInsets(host)?.isVisible(WindowInsetsCompat.Type.ime()) == true }
        val before = compose.onNodeWithTag("square-controls").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("square-feed").performScrollToIndex(0)
        compose.onNodeWithTag("square-feed").performTouchInput { swipeUp() }
        compose.onNodeWithTag("square-search").assertIsDisplayed()
        assertEquals(before.top, compose.onNodeWithTag("square-controls").fetchSemanticsNode().boundsInRoot.top, 1f)
        screenshot("pinned-search-real-ime")
        compose.onNodeWithTag("square-filter-button").performClick()
        compose.onNodeWithTag("square-filter-done").assertIsDisplayed().performClick()
        compose.onNodeWithText("取消").performClick()
        val event = events.first { it.canRegister }
        compose.onNodeWithTag("square-feed").performScrollToNode(hasTestTag("square-event-${event.id}"))
        compose.onNodeWithTag("square-event-${event.id}").performClick()
        compose.onNodeWithTag("square-detail-topbar").assertIsDisplayed()
        compose.runOnIdle { model!!.back() }
        compose.onNodeWithTag("square-controls").assertIsDisplayed()
        category(kind).assertIsSelected()
        compose.runOnIdle { model!!.set("shop", event.shopId); model!!.set("query", "无匹配商品") }
        compose.onNodeWithTag("square-shop-chip").assertIsDisplayed()
        compose.onNodeWithText("暂无商品").assertIsDisplayed()
        screenshot("pinned-empty-selected")
        compose.onNodeWithTag("square-shop-chip").performClick()
        assertEquals("", model!!.shop.value)
        assertEquals("无匹配商品", model!!.query.value)
        assertEquals(kind, model!!.kind.value)
    }

    @Test fun inlineFilterSheetAcrossSevenSkinsAndModes() {
        val c = imported(); show()
        val e = SquareVisibility.events(c).first { it.canRegister }
        compose.runOnIdle { model!!.set("kind", SquareEventPresentation.kind(e)); model!!.set("shop", e.shopId) }
        for (type in SkinType.entries) for (night in listOf(false, true)) {
            compose.runOnIdle { skin.value = type; dark.value = night }
            val suffix = "${type.name.lowercase()}-${if (night) "dark" else "light"}"
            compose.onNodeWithTag("square-shop-chip").assertIsDisplayed()
            compose.onNodeWithTag("square-filter-button").assertIsDisplayed()
            screenshot("inline-selected-$suffix")
            compose.onNodeWithTag("square-filter-button").performClick()
            compose.onNodeWithTag("square-filter-shop").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("square-filter-done").assertIsDisplayed()
            screenshot("inline-filters-$suffix")
            compose.onNodeWithTag("square-filter-shop").performClick()
            compose.onNodeWithTag("square-shop-search").assertIsDisplayed()
            screenshot("inline-shops-$suffix")
            compose.onNodeWithText("关闭").performClick()
            compose.onNodeWithTag("square-filter-done").performClick()
        }
    }

    @Test fun shopFilterLivesInSheetAndKeepsCategorySearchAndAttributes() {
        val c = imported(); show()
        assertEquals("上新", model!!.kind.value)
        compose.onNodeWithTag("square-kind-上新").assertIsSelected()
        compose.onNodeWithTag("square-kind-全部").assertDoesNotExist()
        compose.onNodeWithTag("square-filter-shop").assertDoesNotExist()
        val e = SquareVisibility.events(c).first { it.canRegister }
        val shopName = c.shops.single { it.id == e.shopId }.name
        val currentKind = SquareEventPresentation.kind(e)
        compose.onNodeWithTag("square-kind-$currentKind").performClick()
        compose.onNodeWithTag("square-filter-button").performClick()
        compose.onNodeWithTag("square-filter-shop").performScrollTo().performClick()
        compose.onNodeWithTag("square-shop-search").performTextInput(shopName)
        compose.waitUntil(10000) { ViewCompat.getRootWindowInsets(host)?.isVisible(WindowInsetsCompat.Type.ime()) == true }
        screenshot("shop-search-ime")
        compose.onNodeWithTag("square-shop-${e.shopId}").performClick()
        assertEquals(e.shopId, model!!.shop.value)
        compose.onNodeWithTag("square-filter-done").assertIsDisplayed()
        compose.onNodeWithTag("square-filter-done").performClick()
        compose.onNodeWithTag("square-shop-chip").assertIsDisplayed()
        compose.onNodeWithTag("square-filter-button").assertContentDescriptionEquals("筛选，已选1项")
        compose.runOnIdle { model!!.set("query", e.title.take(3)); model!!.set("form", "小物") }
        compose.onNodeWithTag("square-filter-button").performClick()
        compose.onNodeWithText("清除属性").performClick()
        assertEquals(e.shopId, model!!.shop.value)
        assertEquals(currentKind, model!!.kind.value)
        assertEquals(e.title.take(3), model!!.query.value)
        compose.onNodeWithTag("square-filter-shop").performScrollTo().performClick()
        compose.onNodeWithTag("square-shop-all").performClick()
        assertEquals("", model!!.shop.value)
        compose.onNodeWithTag("square-filter-done").performClick()
        compose.onNodeWithTag("square-shop-chip").assertDoesNotExist()
        compose.runOnIdle { model!!.set("shop", e.shopId); model!!.set("query", "无匹配商品") }
        compose.onNodeWithText("清除店铺筛选").performClick()
        assertEquals("", model!!.shop.value)
        assertEquals("无匹配商品", model!!.query.value)
        assertEquals(currentKind, model!!.kind.value)
        val legacy = SquareViewModel(repo, SavedStateHandle(mapOf("square.kind" to "")), money)
        store.put("legacy", legacy)
        assertEquals("上新", legacy.kind.value)
        val restored = SquareViewModel(repo, SavedStateHandle(mapOf("square.kind" to "现货")), money)
        store.put("restored", restored)
        assertEquals("现货", restored.kind.value)
    }

    @Test fun collapsedSearchCancelBackAndDetailReturnKeepFilterContext() {
        val c = imported(); show()
        val event = SquareVisibility.events(c).first { it.canRegister }
        val keyword = event.title.take(3)
        val currentKind = SquareEventPresentation.kind(event)
        compose.runOnIdle { model!!.set("shop", event.shopId); model!!.set("kind", currentKind) }
        compose.onNodeWithTag("square-search").assertDoesNotExist()
        compose.onNodeWithTag("square-search-open").performClick()
        compose.onNodeWithTag("square-search").assertIsFocused()
        compose.onNodeWithText("搜索商品或店铺").assertExists()
        compose.onNodeWithTag("square-search").performTextInput(keyword)
        compose.onNodeWithTag("square-event-${event.id}").assertExists()
        open(event.id)
        compose.onNodeWithTag("square-product").assertExists()
        compose.onNodeWithTag("square-detail-topbar").assertIsDisplayed()
        compose.runOnIdle { model!!.back() }
        compose.onNodeWithTag("square-detail-topbar").assertDoesNotExist()
        compose.onNodeWithTag("square-search").assertTextContains(keyword)
        compose.onNodeWithText("取消").performClick()
        compose.onNodeWithTag("square-search").assertDoesNotExist()
        compose.onNodeWithTag("square-search-open").assertIsDisplayed()
        assertEquals("", model!!.query.value)
        assertEquals(event.shopId, model!!.shop.value); assertEquals(currentKind, model!!.kind.value)
        compose.onNodeWithTag("square-search-open").performClick()
        compose.onNodeWithTag("square-search").performTextInput(keyword)
        compose.waitUntil(10000) { ViewCompat.getRootWindowInsets(host)?.isVisible(WindowInsetsCompat.Type.ime()) == true }
        screenshot("search-real-ime")
        inst.uiAutomation.executeShellCommand("input keyevent 4").close()
        compose.waitUntil(10000) { ViewCompat.getRootWindowInsets(host)?.isVisible(WindowInsetsCompat.Type.ime()) == false }
        inst.uiAutomation.executeShellCommand("input keyevent 4").close()
        compose.waitUntil(10000) { compose.onAllNodesWithTag("square-search").fetchSemanticsNodes().isEmpty() }
        assertEquals("", model!!.query.value)
        compose.onNodeWithTag("square-search-open").assertIsDisplayed()
        assertEquals(event.shopId, model!!.shop.value); assertEquals(currentKind, model!!.kind.value)
    }

    @Test fun collapsedAndExpandedSearchAcrossSevenSkinsAndModes() {
        imported(); show()
        for (type in SkinType.entries) for (night in listOf(false, true)) {
            compose.runOnIdle { skin.value = type; dark.value = night }
            val suffix = "${type.name.lowercase()}-${if (night) "dark" else "light"}"
            compose.onNodeWithTag("square-search").assertDoesNotExist()
            compose.onNodeWithTag("square-search-open").assertIsDisplayed()
            screenshot("search-collapsed-$suffix")
            compose.onNodeWithTag("square-search-open").performClick()
            compose.onNodeWithTag("square-search").assertIsFocused()
            compose.waitUntil(10000) { ViewCompat.getRootWindowInsets(host)?.isVisible(WindowInsetsCompat.Type.ime()) == true }
            compose.onNodeWithText("取消").assertIsDisplayed()
            screenshot("search-expanded-$suffix")
            compose.onNodeWithText("取消").performClick()
            compose.waitUntil(10000) { ViewCompat.getRootWindowInsets(host)?.isVisible(WindowInsetsCompat.Type.ime()) == false }
        }
    }

    @Test fun compactHierarchyShowsOwnTitleAndSwitchesRealOzzColour() {
        imported(); show(); screenshot("feed-normal")
        open("angelo-villainess-elegance-deposit")
        compose.onNodeWithTag("square-product-title").assertTextEquals("蕾丝姬袖连衣裙")
        scroll("square-color:紫色"); compose.onNodeWithTag("square-color:紫色").performClick()
        assertEquals("紫色", model!!.currentBrowseChoice()!!.color)
        assertTrue(model!!.currentBrowseSelection()!!.photos.isNotEmpty())
        screenshot("ozz-choices")
        scroll("square-parameters")
        compose.onNodeWithText("衣长(cm)").assertExists()
        compose.onNodeWithText("完整参数与售卖说明").assertExists()
        compose.onNodeWithText("完整参数与售卖说明").performClick()
        screenshot("ozz-parameters-expanded")
        compose.runOnIdle { money.value = false }
        compose.onAllNodes(hasText("¥", substring = true)).assertCountEquals(0)
    }

    @Test fun seriesReferenceCanBeViewedButDirectWishHasNoBorrowedCover() {
        imported(); show(); open("jixiangtian-2025-repeat-drop")
        compose.onNodeWithTag("square-series-reference").assertIsDisplayed()
        compose.onNodeWithText("暂无单品图").assertDoesNotExist(); screenshot("neo-reference")
        val before = model!!.currentBrowseSelection()!!
        assertTrue(before.photos.isEmpty()); assertTrue(before.seriesPhotos.isNotEmpty())
        compose.onNodeWithTag("square-add-wish").performClick()
        compose.waitUntil(15000) { io { db.itemDao().getItemCount() } == 1 && model!!.busy.value == null }
        assertTrue(io { db.itemDao().getAllItemsList().single() }.imageUrls.isEmpty())
        compose.onNodeWithText("已在心愿 · 查看").assertExists()
    }

    @Test fun bunnySearchSeparatesPartAndColourAndKeepsSourceIdentity() {
        val c = imported(); show(); open("bow-bunny-acc-spot")
        compose.onNodeWithTag("square-all-parts").performClick()
        compose.onNodeWithTag("square-part-search").performTextInput("经典颈饰")
        screenshot("bunny-search")
        compose.onNodeWithTag("square-part-option-${SquarePresentation.groups(c, c.events.single { it.id == "bow-bunny-acc-spot" }).single { it.label == "经典颈饰" }.key}").performClick()
        assertEquals("acc-01", model!!.currentBrowsePart()!!.partKey)
        scroll("square-color:白蓝"); compose.onNodeWithTag("square-color:白蓝").performClick()
        assertEquals("acc-02", model!!.currentBrowsePart()!!.partKey)
        assertEquals("白蓝", model!!.currentBrowseChoice()!!.color)
        screenshot("bunny-colour")
        compose.onNodeWithTag("square-add-wish").performClick()
        compose.waitUntil(15000) { io { db.itemDao().getItemCount() } == 1 && model!!.busy.value == null }
        compose.onNodeWithText("已在心愿 · 查看").assertExists()
        compose.onNodeWithTag("square-color:棕色").performClick()
        assertEquals("acc-04", model!!.currentBrowsePart()!!.partKey)
        assertTrue(model!!.currentWishMatch().exact.isEmpty())
    }

    @Test fun merchantColourSuffixesKeepOneItemAndSelectTheActualWishVariant() {
        val c = imported(fixtureName = "square-color-variants")
        val event = c.events.single { it.id == "b-grade-clearance-spot" }
        val group = SquarePresentation.groups(c, event).single { it.label == "单排扣修身长袖衬衫" }
        assertEquals(setOf("bg-03", "bg-04"), group.members.map { it.partKey }.toSet())
        val colors = group.members.flatMap { SquareBrowse.colors(c, it) }
        assertEquals(setOf("生成色", "绀色"), colors.toSet())

        show()
        open(event.id)
        compose.onNodeWithTag("square-all-parts").performScrollTo().performClick()
        compose.onNodeWithTag("square-part-search").performTextInput("绀色")
        compose.onNodeWithTag("square-part-option-${group.key}").performClick()
        assertEquals("绀色", model!!.currentBrowseChoice()!!.color)
        assertEquals("bg-04", model!!.currentBrowsePart()!!.partKey)
        scroll("square-product-title")
        compose.onNodeWithTag("square-product-title").assertTextEquals(group.label)
        scroll("square-color:生成色")
        compose.onNodeWithTag("square-color:生成色").performClick()
        assertEquals("bg-03", model!!.currentBrowsePart()!!.partKey)
        scroll("square-product-title")
        compose.onNodeWithTag("square-product-title").assertTextEquals(group.label)
        screenshot("same-garment-colour-detail")

        compose.onNodeWithText("选多件").performClick()
        compose.onNodeWithTag("square-wish-search").performTextInput("绀色")
        val memberTag = "square-wish-part-bg-04"
        compose.onNodeWithTag("square-wish-options").performScrollToNode(hasTestTag(memberTag))
        compose.onNodeWithTag(memberTag).performClick()
        assertEquals(setOf("生成色", "绀色"), model!!.selectedWishes().map { it.color }.toSet())
        screenshot("same-garment-colour-wish")
        inst.uiAutomation.executeShellCommand("input keyevent 4").close()
        for (type in SkinType.entries) for (night in listOf(false, true)) {
            compose.runOnIdle { skin.value = type; dark.value = night }
            compose.onNodeWithTag(memberTag).assertIsDisplayed()
            compose.onNodeWithTag("square-save-wishes").assertIsDisplayed()
            screenshot("same-garment-colour-${type.name.lowercase()}-${if (night) "dark" else "light"}")
        }
        compose.onNodeWithTag("square-save-wishes").performClick()
        compose.waitUntil(25000) { io { db.itemDao().getItemCount() } == 2 && model!!.busy.value == null }
        assertEquals(setOf("生成色", "绀色"), io { db.itemDao().getAllItemsList() }.flatMap { it.colors }.toSet())
    }

    @Test fun lanternSelectsExactBatchAndSizeAcrossDetailAndMultiWish() {
        val c = imported(fixtureName = "square-variant-specs")
        val event = c.events.single { it.id == "caramelantike-dengying-2026-12-preview" }
        val groups = SquarePresentation.groups(c, event)
        assertEquals(setOf("鱼骨胸衣", "前短后长下裙"), groups.map { it.label }.toSet())
        assertTrue(groups.all { it.variants.size == 224 })
        val skirt = groups.single { it.label == "前短后长下裙" }
        val chest = groups.single { it.label == "鱼骨胸衣" }
        show()
        open(event.id)
        compose.runOnIdle { model!!.selectBrowse(skirt.key) }
        scroll("square-size:M")
        val before = model!!.currentBrowseSelection()!!.selectedSkuKey
        compose.onNodeWithTag("square-size:M").performClick()
        val medium = model!!.currentBrowseSelection()!!.selectedSkuKey
        assertNotNull(before)
        assertNotNull(medium)
        assertNotEquals(before, medium)
        val latest = "第八批 · 27年10月"
        scroll("square-batch:$latest")
        compose.onNodeWithTag("square-batch:$latest").performClick()
        val exact = model!!.currentBrowseSelection()!!.selectedSkuKey
        assertNotEquals(medium, exact)
        val variant = skirt.variantFor(model!!.currentBrowseChoice()!!)!!
        assertEquals("M", variant.size)
        assertEquals(latest, variant.batch)
        assertEquals(exact, model!!.currentBrowseSelection()!!.rows.single().second.key)
        assertTrue(model!!.currentBrowseSelection()!!.onlyInCombination)
        assertTrue(model!!.currentBrowseSelection()!!.photos.isEmpty())
        screenshot("variants-lantern-exact")

        compose.onNodeWithText("选多件").performClick()
        val list = compose.onNodeWithTag("square-wish-options")
        val tag = "square-wish-group-${chest.key}"
        list.performScrollToNode(hasTestTag(tag))
        compose.onNodeWithTag(tag).performClick()
        assertEquals(2, model!!.selectedWishes().size)
        val sizeTag = "square-wish-size:L"
        list.performScrollToNode(hasTestTag(sizeTag))
        compose.onNodeWithTag(sizeTag).performClick()
        val selectedSkirt = model!!.selectedWishes().single { w -> skirt.members.any { it.key == w.key } }
        assertEquals("L", skirt.variantFor(selectedSkirt)!!.size)
        val editedSku = SquareBrowse.select(c, skirt.members.single { it.key == selectedSkirt.key }, selectedSkirt).selectedSkuKey
        assertNotEquals(exact, editedSku)

        for (type in SkinType.entries) for (night in listOf(false, true)) {
            compose.runOnIdle { skin.value = type; dark.value = night }
            compose.onNodeWithTag("square-save-wishes").assertIsDisplayed()
            screenshot("variants-${type.name.lowercase()}-${if(night) "dark" else "light"}")
        }
        compose.onNodeWithTag("square-save-wishes").performClick()
        compose.waitUntil(25000) { io { db.itemDao().getItemCount() } == 2 && model!!.busy.value == null }
        val origins = io { db.orderImportDao().sources() }.flatMap {
            SquareWishSnapshot.decode(it.snapshotJson, it.imagePaths.size).members
        }
        val saved = origins.single { it.partKey == skirt.members.first().partKey }
        assertEquals(editedSku, saved.origins.single().selectedSkuKey)
        assertEquals(editedSku, saved.origins.single().candidates.single().key)
        assertTrue(saved.photos.isEmpty())
    }

    @Test fun auditedGarmentsKeepDifferentCutsAndShowOnlyAvailableSizes() {
        val c = imported(fixtureName = "square-variant-specs")
        val velvet = c.events.single { it.id == "liujin-4-spot" }
        val skirtGroups = SquarePresentation.groups(c, velvet).filter { it.members.any { m -> m.partKey in setOf("p8", "p9") } }
        assertEquals(2, skirtGroups.size)
        val clearance = c.events.single { it.id == "nyanya-2026-clearance-4-6-9" }
        val dress = SquarePresentation.groups(c, clearance).single { it.label == "国王猫猫巡游记 OP" }
        assertEquals(setOf("森林绿" to "S", "森林绿" to "L", "酒红色" to "M"),
            dress.variants.map { it.color to it.size }.toSet())
        show()
        open(clearance.id)
        compose.runOnIdle { model!!.selectBrowse(dress.key) }
        scroll("square-color:酒红色")
        compose.onNodeWithTag("square-color:酒红色").performClick()
        scroll("square-size:M")
        compose.onNodeWithTag("square-size:M").assertIsSelected()
        compose.onNodeWithTag("square-size:S").assertDoesNotExist()
        assertEquals("6100051736642", model!!.currentBrowseSelection()!!.rows.single().second.id)
        scroll("square-color:森林绿")
        compose.onNodeWithTag("square-color:森林绿").performClick()
        scroll("square-size:L")
        compose.onNodeWithTag("square-size:L").performClick()
        assertEquals("6100051736643", model!!.currentBrowseSelection()!!.rows.single().second.id)
        screenshot("variants-nyanya-sizes")
    }

    @Test fun accessoryFilterCardAndDetailAgreeAndClearKeepsShopAndSearch() {
        val c = imported(); show(); val e = c.events.single { it.id == "jixiangtian-2025-repeat-drop" }
        compose.runOnIdle { model!!.set("shop", e.shopId); model!!.set("kind", SquareEventPresentation.kind(e)); model!!.set("form", "小物"); model!!.set("query", "吉祥天") }
        compose.onNodeWithTag("square-event-${e.id}").performScrollTo().performClick()
        assertTrue(model!!.currentBrowsePart()!!.accessory)
        assertFalse(model!!.currentBrowsePart()!!.name.contains("OP")); screenshot("filtered-accessory")
        compose.runOnIdle { model!!.back() }
        compose.onNodeWithTag("square-filter-button").performClick()
        compose.onNodeWithTag("square-filter-form:小物").assertIsDisplayed()
        compose.onNodeWithTag("square-filter-done").assertIsDisplayed(); screenshot("filters-full-height")
        compose.onNodeWithText("清除属性").performClick()
        assertEquals(e.shopId, model!!.shop.value); assertEquals("吉祥天", model!!.query.value)
        assertEquals("", model!!.form.value)
        compose.onNodeWithTag("square-filter-done").performClick()
        compose.runOnIdle { model!!.set("color", "不存在的颜色") }
        compose.onNodeWithText("清除属性筛选").assertIsDisplayed(); screenshot("empty-filter-actions")
        compose.onNodeWithText("清除属性筛选").performClick()
        assertEquals(e.shopId, model!!.shop.value); assertEquals("吉祥天", model!!.query.value)
    }

    @Test fun multiSearchKeepsHiddenChoicesAndSavesIndependentMembers() {
        val c = imported(); show(); open("bow-bunny-acc-spot")
        compose.onNodeWithText("选多件").performClick()
        val second = model!!.browseParts().first { it.partKey == "acc-02" }
        compose.runOnIdle { model!!.toggleWish(second.key) }
        compose.onNodeWithTag("square-wish-options").performScrollToNode(hasTestTag("square-wish-search"))
        compose.onNodeWithTag("square-wish-search").performTextInput("贝雷帽")
        assertEquals(2, model!!.selectedWishes().size)
        compose.onNodeWithTag("square-save-wishes").assertIsDisplayed().assertTextContains("2 件", substring = true)
        screenshot("multi-hidden-selection")
        inst.uiAutomation.executeShellCommand("input keyevent 4").close()
        compose.onNodeWithTag("square-save-wishes").performClick()
        compose.waitUntil(20000) { io { db.itemDao().getItemCount() } == 2 && model!!.busy.value == null }
        assertTrue(io { db.priceDao().getAllPricesList().isEmpty() })
    }

    @Test fun actualSevenSkinsLightDarkHaveReachableFeedDetailReferenceAndFilters() {
        imported(); show()
        for (type in SkinType.entries) for (night in listOf(false, true)) {
            compose.runOnIdle { skin.value = type; dark.value = night; model!!.back() }
            val suffix = "${type.name.lowercase()}-${if (night) "dark" else "light"}"
            screenshot("feed-$suffix")
            open("angelo-villainess-elegance-deposit")
            compose.onNodeWithTag("square-add-wish").assertIsDisplayed(); screenshot("detail-$suffix")
            compose.runOnIdle { model!!.back() }; open("jixiangtian-2025-repeat-drop")
            compose.onNodeWithTag("square-series-reference").assertIsDisplayed(); screenshot("reference-$suffix")
            compose.runOnIdle { model!!.back() }
            compose.onNodeWithTag("square-filter-button").performClick()
            compose.onNodeWithTag("square-filter-done").assertIsDisplayed(); screenshot("filters-$suffix")
            compose.onNodeWithTag("square-filter-done").performClick()
            open("bow-bunny-acc-spot")
            compose.onNodeWithTag("square-all-parts").performClick(); screenshot("parts-$suffix")
            compose.onNodeWithText("完成").performClick()
            compose.onNodeWithText("选多件").performClick()
            compose.onNodeWithTag("square-save-wishes").assertIsDisplayed(); screenshot("multi-$suffix")
            compose.runOnIdle { model!!.closeMulti(); model!!.back() }
        }
    }

    @Test fun realFilterAndPartSearchKeyboardKeepActionsReachable() {
        imported(); show()
        compose.onNodeWithTag("square-filter-button").performClick()
        compose.onNodeWithTag("square-filter-color-search").performScrollTo().performTextInput("粉")
        compose.waitUntil(10000) { ViewCompat.getRootWindowInsets(host)?.isVisible(WindowInsetsCompat.Type.ime()) == true }
        compose.onNodeWithTag("square-filter-done").assertIsDisplayed(); screenshot("filter-real-ime")
        inst.uiAutomation.executeShellCommand("input keyevent 4").close()
        compose.onNodeWithTag("square-filter-done").performClick()
        open("bow-bunny-acc-spot"); compose.onNodeWithTag("square-all-parts").performClick()
        compose.onNodeWithTag("square-part-search").performTextInput("颈饰")
        compose.waitUntil(10000) { ViewCompat.getRootWindowInsets(host)?.isVisible(WindowInsetsCompat.Type.ime()) == true }
        compose.onNodeWithText("完成").assertIsDisplayed(); screenshot("part-real-ime")
    }
}
