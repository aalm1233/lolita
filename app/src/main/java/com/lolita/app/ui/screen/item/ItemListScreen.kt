package com.lolita.app.ui.screen.item

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import com.lolita.app.ui.navigation.LocalHazeState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import com.lolita.app.ui.theme.skin.animation.skinItemAppear
import com.lolita.app.ui.theme.skin.animation.ObserveSkinScroll
import com.lolita.app.ui.theme.skin.animation.rememberSkinFlingBehavior
import com.lolita.app.ui.theme.skin.animation.SkinTabIndicator
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lolita.app.ui.screen.common.LolitaShimmerImage
import com.lolita.app.ui.screen.common.heroSharedElement
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import com.lolita.app.data.local.entity.Item
import com.lolita.app.data.local.entity.ItemStatus
import com.lolita.app.domain.model.StorageTree
import com.lolita.app.domain.model.WardrobeFamily
import com.lolita.app.ui.screen.common.SkinEmptyState
import com.lolita.app.ui.screen.common.WardrobeEmptyIllustration
import com.lolita.app.ui.screen.common.SortMenuButton
import com.lolita.app.ui.screen.common.SortOption
import com.lolita.app.ui.screen.common.SwipeToDeleteContainer
import com.lolita.app.ui.screen.common.CardVariant
import com.lolita.app.ui.screen.common.LolitaCard
import com.lolita.app.ui.screen.common.BrandLogo
import com.lolita.app.ui.screen.coordinate.CoordinateListContent
import com.lolita.app.ui.screen.coordinate.CoordinateListViewModel
import com.lolita.app.ui.theme.skin.icon.IconKey
import com.lolita.app.ui.theme.skin.icon.SkinIcon
import com.lolita.app.ui.screen.common.findColorHex
import com.lolita.app.ui.screen.common.ViewMode
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed as staggeredItemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import com.lolita.app.ui.screen.common.GalleryCard
import com.lolita.app.ui.component.GalleryPreviewDialog
import com.lolita.app.ui.theme.metadata
import com.lolita.app.ui.theme.LolitaSkin
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import com.lolita.app.ui.screen.common.ShimmerRect
import com.lolita.app.ui.screen.common.ShimmerLine
import com.lolita.app.ui.screen.common.ShimmerCircle
import com.valentinilk.shimmer.ShimmerBounds
import com.valentinilk.shimmer.rememberShimmer
import com.valentinilk.shimmer.shimmer

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ItemListScreen(
    onNavigateToDetail: (Long) -> Unit,
    onNavigateToEdit: (Long?) -> Unit,
    onNavigateToCoordinateDetail: (Long) -> Unit = {},
    onNavigateToCoordinateAdd: () -> Unit = {},
    onNavigateToCoordinateEdit: (Long) -> Unit = {},
    onNavigateToQuickOutfit: () -> Unit = {},
    onNavigateToLocationDetail: (Long) -> Unit = {},
    onNavigateToFilteredList: (filterType: String, filterValue: String, title: String) -> Unit = { _, _, _ -> },
    viewModel: ItemListViewModel = viewModel(),
    onAddItem: (WardrobeFamily?) -> Unit = { onNavigateToEdit(null) },
    onImportOrders: () -> Unit = {},
    onImportProduct: () -> Unit = {},
    onRestoreBackup: () -> Unit = {},
    initialPage: Int = 0
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(context, lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshTodayOutfitDay()
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                viewModel.refreshTodayOutfitDay()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        viewModel.refreshTodayOutfitDay()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            context.unregisterReceiver(receiver)
        }
    }
    val coordinateViewModel: CoordinateListViewModel = viewModel()
    val coordinateUiState by coordinateViewModel.uiState.collectAsState()
    var itemToDelete by remember { mutableStateOf<Item?>(null) }
    var showFilterPanel by rememberSaveable { mutableStateOf(false) }
    var isSearchMode by rememberSaveable { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    var requestSearchFocus by remember { mutableStateOf(false) }
    val skin = LolitaSkin.current
    val hazeState = LocalHazeState.current
    val topBarBlurEnabled = skin.topBarBlurEnabled && hazeState != null
    val topBarGradient = if (isSystemInDarkTheme()) {
        Brush.horizontalGradient(skin.gradientColorsDark)
    } else {
        Brush.horizontalGradient(skin.gradientColors)
    }
    val pagerState = rememberPagerState(initialPage = initialPage.coerceIn(0, 3), pageCount = { 4 })
    ObserveSkinScroll(pagerState)
    val coroutineScope = rememberCoroutineScope()
    val activeFilters = listOfNotNull(
        uiState.filterFamily?.filterLabel,
        uiState.filterCategoryId?.let { uiState.categoryNames[it] ?: "类型" },
        "待付款".takeIf { uiState.filterPendingPaymentOnly },
        "尺码 ${uiState.filterSize}".takeIf { uiState.filterSize.isNotBlank() },
        "存放位置".takeIf { uiState.filterLocationId != null },
        "规格".takeIf { uiState.filterSpecification.isNotBlank() },
        uiState.filterSeason, uiState.filterStyle, uiState.filterColor,
        uiState.filterBrandId?.let { uiState.brandNames[it] ?: "品牌" }
    )
    val showWardrobeAdd = uiState.isLoading || uiState.filteredItems.isNotEmpty()
    var chooseImport by remember { mutableStateOf(false) }
    if (chooseImport) AlertDialog(onDismissRequest = { chooseImport = false }, title = { Text("从淘宝导入") }, text = {
        Column {
            TextButton(onClick = { chooseImport = false; onImportProduct() }) { Text("商品链接导入（试用）") }
            TextButton(onClick = { chooseImport = false; onImportOrders() }) { Text("订单文件导入") }
        }
    }, confirmButton = { TextButton(onClick = { chooseImport = false }) { Text("取消") } })

    // Sync pager -> filter
    LaunchedEffect(pagerState.currentPage) {
        when (pagerState.currentPage) {
            0 -> { /* Location tab - no status filter needed */ }
            1 -> viewModel.filterByStatuses(setOf(ItemStatus.OWNED, ItemStatus.PENDING_BALANCE, ItemStatus.PENDING_PAYMENT, ItemStatus.PENDING_REVIEW))
        }
    }
    if (itemToDelete != null) {
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = { Text("确认删除") },
            text = { Text("确定要删除「${itemToDelete!!.name}」吗？此操作不可撤销。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteItem(itemToDelete!!)
                        itemToDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    SkinIcon(IconKey.Delete, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) {
                    Text("取消")
                }
            }
        )
    }

    // H5: Show error message when delete fails (e.g. RESTRICT foreign key)
    uiState.errorMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { viewModel.clearError() },
            title = { Text("操作未完成") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { viewModel.clearError() }) {
                    Text("确定")
                }
            }
        )
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            val page = pagerState.currentPage
            if (page != 1 || showWardrobeAdd) {
                FloatingActionButton(
                    onClick = {
                        when (page) {
                            1 -> onAddItem(uiState.filterFamily)
                            2 -> onNavigateToCoordinateAdd()
                            else -> onNavigateToEdit(null)
                        }
                    },
                    modifier = Modifier.semantics {
                        contentDescription = if (page == 2) "新建套装" else "添加物品"
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(16.dp)
                ) {
                    SkinIcon(IconKey.Add, tint = Color.White)
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Unified top bar (Xiaohongshu-style: search icon | tabs | actions)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (topBarBlurEnabled) {
                            Modifier.hazeEffect(
                                state = hazeState!!,
                                style = HazeStyle(
                                    backgroundColor = if (isSystemInDarkTheme()) skin.topBarBlurTintDark else skin.topBarBlurTint,
                                    tint = HazeTint(
                                        (if (isSystemInDarkTheme()) skin.topBarBlurTintDark else skin.topBarBlurTint)
                                            .copy(alpha = skin.topBarBlurAlpha)
                                    ),
                                    blurRadius = 25.dp
                                )
                            )
                        } else {
                            Modifier
                        }
                    ),
                color = Color.Transparent
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (topBarBlurEnabled) Modifier else Modifier.background(topBarGradient))
                        .statusBarsPadding()
                ) {
                    AnimatedContent(
                        targetState = isSearchMode,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "topBarMode"
                    ) { searchMode ->
                        if (searchMode) {
                            // Search mode: pill TextField + cancel
                            SearchModeBar(
                                query = uiState.searchQuery,
                                onQueryChange = { viewModel.search(it) },
                                onCancel = {
                                    viewModel.search("")
                                    isSearchMode = false
                                },
                                focusRequester = searchFocusRequester,
                                placeholder = "搜索物品"
                            )
                            LaunchedEffect(requestSearchFocus) {
                                if (requestSearchFocus) {
                                    searchFocusRequester.requestFocus()
                                    requestSearchFocus = false
                                }
                            }
                        } else {
                            // Normal mode: search icon | tabs | action icons
                            NormalModeBar(
                                selectedPage = pagerState.currentPage,
                                onSearchClick = {
                                    requestSearchFocus = true
                                    isSearchMode = true
                                },
                                onTabSelected = { index ->
                                    coroutineScope.launch { pagerState.animateScrollToPage(index) }
                                },
                                onFilterClick = {
                                    if (pagerState.currentPage == 1) {
                                        showFilterPanel = !showFilterPanel
                                    }
                                },
                                activeFilterCount = if (pagerState.currentPage == 1) activeFilters.size else 0,
                                showViewControls = pagerState.currentPage == 1 || pagerState.currentPage == 2,
                                currentSort = when (pagerState.currentPage) {
                                    2 -> coordinateUiState.sortOption
                                    else -> uiState.sortOption
                                },
                                showPriceOptions = when (pagerState.currentPage) {
                                    1 -> uiState.showTotalPrice
                                    2 -> coordinateUiState.showPrice
                                    else -> false
                                },
                                onSortSelected = {
                                    when (pagerState.currentPage) {
                                        2 -> coordinateViewModel.setSortOption(it)
                                        else -> viewModel.setSortOption(it)
                                    }
                                },
                                onViewModeToggle = {
                                    if (pagerState.currentPage == 2) {
                                        val next = when (coordinateUiState.columnsPerRow) { 1 -> 2; 2 -> 3; else -> 1 }
                                        coordinateViewModel.setColumns(next)
                                    } else {
                                        when {
                                            uiState.viewMode == ViewMode.LIST -> {
                                                viewModel.setViewMode(ViewMode.GRID)
                                                viewModel.setColumns(2)
                                            }
                                            uiState.viewMode == ViewMode.GRID && uiState.columnsPerRow < 3 -> {
                                                viewModel.setColumns(3)
                                            }
                                            uiState.viewMode == ViewMode.GRID -> {
                                                viewModel.setViewMode(ViewMode.GALLERY)
                                            }
                                            else -> {
                                                viewModel.setViewMode(ViewMode.LIST)
                                                viewModel.setColumns(1)
                                            }
                                        }
                                    }
                                },
                                viewModeIcon = when (pagerState.currentPage) {
                                    2 -> when (coordinateUiState.columnsPerRow) {
                                        1 -> IconKey.ViewAgenda
                                        2 -> IconKey.GridView
                                        else -> IconKey.Apps
                                    }
                                    else -> when {
                                        uiState.viewMode == ViewMode.LIST -> IconKey.ViewAgenda
                                        uiState.viewMode == ViewMode.GRID && uiState.columnsPerRow == 2 -> IconKey.GridView
                                        uiState.viewMode == ViewMode.GRID -> IconKey.Apps
                                        else -> IconKey.Gallery
                                    }
                                }
                            )
                        }
                    }
                }
            }

            if (showFilterPanel && pagerState.currentPage == 1) {
                ModalBottomSheet(
                    onDismissRequest = { showFilterPanel = false },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    shape = skin.cardShape
                ) {
                    Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp)) {
                        Text("筛选服饰", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
                        Box(Modifier.weight(1f, fill = false)) {
                            FilterPanel(
                                uiState = uiState,
                                onSeasonSelected = viewModel::filterBySeason,
                                onStyleSelected = viewModel::filterByStyle,
                                onColorSelected = viewModel::filterByColor,
                                onBrandSelected = viewModel::filterByBrand,
                                viewModel = viewModel,
                                locations = viewModel.locations.collectAsState().value
                            )
                        }
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { viewModel.clearWardrobeFilters(keepSearch = true) }) { Text("重置") }
                            Button(onClick = { showFilterPanel = false }) { Text("查看 ${uiState.filteredItems.size} 件") }
                        }
                    }
                }
            }

            if (pagerState.currentPage == 0) TodayOutfitShortcut(
                hasTodayOutfit = uiState.hasTodayOutfit,
                imageUrl = uiState.todayOutfitItemImages.firstOrNull { !it.isNullOrBlank() },
                onClick = onNavigateToQuickOutfit,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = skin.spacingSmall)
            )

            PurchaseReviewShortcut(
                reviewCount = uiState.purchaseReviews.size,
                showPrices = uiState.showTotalPrice,
                onClick = { onNavigateToFilteredList("status_review", "", "待核对购买资料") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = skin.spacingSmall)
            )

            if (pagerState.currentPage == 1 && !uiState.isLoading) {
                val hasFilters = activeFilters.isNotEmpty()
                val hasQuery = uiState.searchQuery.isNotBlank()
                val showTotal = uiState.showTotalPrice && uiState.totalPrice > 0
                if (hasFilters || hasQuery || showTotal) {
                    val summary = buildList {
                        if (hasFilters) {
                            val labels = activeFilters.take(2).joinToString("、")
                            add(if (activeFilters.size > 2) "${labels}等 ${activeFilters.size} 项" else labels)
                        }
                        add("共 ${uiState.filteredItems.size} 件")
                        if (showTotal) add("合计 ¥%.0f".format(uiState.totalPrice))
                    }.joinToString(" · ")
                    WardrobeFilterSummary(summary, hasFilters) {
                        viewModel.clearWardrobeFilters(keepSearch = true)
                    }
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f)
            ) { page ->
                when (page) {
                0 -> {
                    val locations by viewModel.locations.collectAsState()
                    val locationItemCounts by viewModel.locationItemCounts.collectAsState()
                    val locationItemImages by viewModel.locationItemImages.collectAsState()
                    val unassignedCount by viewModel.unassignedItemCount.collectAsState()
                    LocationListContent(
                        locations = locations,
                        locationItemCounts = locationItemCounts,
                        locationItemImages = locationItemImages,
                        unassignedItemCount = unassignedCount,
                        onLocationClick = { locationId ->
                            onNavigateToLocationDetail(locationId)
                        }
                    )
                }
                1 -> {
                    // Item list content
                    Column(modifier = Modifier.fillMaxSize()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val listPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 80.dp)

                        if (uiState.isLoading) {
                            val shimmer = rememberShimmer(ShimmerBounds.Window)
                            if (uiState.viewMode == ViewMode.GALLERY) {
                                LazyVerticalStaggeredGrid(
                                    columns = StaggeredGridCells.Fixed(2),
                                    verticalItemSpacing = 8.dp,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = listPadding
                                ) {
                                    items(4) {
                                        GalleryCardSkeleton(
                                            modifier = Modifier.shimmer(shimmer)
                                        )
                                    }
                                }
                            } else if (uiState.columnsPerRow == 1) {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = listPadding
                                ) {
                                    items(5) {
                                        ItemCardSkeleton(
                                            modifier = Modifier.shimmer(shimmer)
                                        )
                                    }
                                }
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(uiState.columnsPerRow),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = listPadding
                                ) {
                                    items(6) {
                                        ItemGridCardSkeleton(
                                            modifier = Modifier.shimmer(shimmer)
                                        )
                                    }
                                }
                            }
                        } else if (uiState.filteredItems.isEmpty()) {
                            val filtered = activeFilters.isNotEmpty() || uiState.searchQuery.isNotBlank()
                            SkinEmptyState(
                                iconKey = if (filtered) IconKey.Search else IconKey.Home,
                                title = if (filtered) "没有匹配的物品" else "从心爱之物开始整理",
                                subtitle = if (filtered) "调整筛选或搜索，已有资料仍然保留" else "照片、名称，先记下来就好",
                                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                                actionLabel = if (filtered) "清除筛选与搜索" else if (uiState.items.isEmpty()) "添加第一件物品" else "添加物品",
                                onAction = { if (filtered) viewModel.clearWardrobeFilters() else onAddItem(null) },
                                illustration = if (filtered) null else ({ WardrobeEmptyIllustration() }),
                                secondaryActions = { if (!filtered) {
                                    TextButton(onClick = { chooseImport = true }) { Text("从淘宝导入") }
                                    TextButton(onClick = onRestoreBackup) { Text("已有资料？恢复备份") }
                                } }
                            )
                        } else if (uiState.viewMode == ViewMode.GALLERY) {
                            var showPreview by remember { mutableStateOf(false) }
                            var previewStartIndex by remember { mutableIntStateOf(0) }
                            val flingBehavior = rememberSkinFlingBehavior()
                            val staggeredState = rememberLazyStaggeredGridState()
                            ObserveSkinScroll(staggeredState)
                            LazyVerticalStaggeredGrid(
                                state = staggeredState,
                                flingBehavior = flingBehavior,
                                columns = StaggeredGridCells.Fixed(2),
                                verticalItemSpacing = 8.dp,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = listPadding
                            ) {
                                staggeredItemsIndexed(
                                    items = uiState.galleryCardDataList,
                                    key = { _, data -> data.item.id }
                                ) { index, data ->
                                    GalleryCard(
                                        data = data,
                                        onClick = {
                                            previewStartIndex = index
                                            showPreview = true
                                        },
                                        onLongClick = { itemToDelete = data.item },
                                        modifier = Modifier.skinItemAppear(index)
                                    )
                                }
                            }
                            if (showPreview) {
                                GalleryPreviewDialog(
                                    items = uiState.galleryCardDataList,
                                    startIndex = previewStartIndex,
                                    onDismiss = { showPreview = false },
                                    onNavigateToDetail = onNavigateToDetail
                                )
                            }
                        } else if (uiState.columnsPerRow == 1) {
                            val flingBehavior = rememberSkinFlingBehavior()
                            val listState = rememberLazyListState()
                            ObserveSkinScroll(listState)
                            LazyColumn(
                                state = listState,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = listPadding,
                                flingBehavior = flingBehavior
                            ) {
                                itemsIndexed(
                                    items = uiState.itemCardDataList,
                                    key = { _, data -> data.item.id }
                                ) { index, data ->
                                    SwipeToDeleteContainer(
                                        onDelete = { itemToDelete = data.item }
                                    ) {
                                        ItemCard(
                                            data = data,
                                            onClick = { onNavigateToDetail(data.item.id) },
                                            onEdit = { onNavigateToEdit(data.item.id) },
                                            onDelete = { itemToDelete = data.item },
                                            modifier = Modifier
                                                .skinItemAppear(index)
                                                .animateItem()
                                        )
                                    }
                                }
                            }
                        } else {
                            val gridState = rememberLazyGridState()
                            ObserveSkinScroll(gridState)
                            LazyVerticalGrid(
                                state = gridState,
                                flingBehavior = rememberSkinFlingBehavior(),
                                columns = GridCells.Fixed(uiState.columnsPerRow),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = listPadding
                            ) {
                                items(
                                    items = uiState.itemCardDataList,
                                    key = { it.item.id }
                                ) { data ->
                                    ItemGridCard(
                                        data = data,
                                        showSpecifications = uiState.columnsPerRow == 2,
                                        showBrand = !(uiState.columnsPerRow == 3 &&
                                            uiState.categorySemantics[data.item.categoryId]?.family == WardrobeFamily.WIG &&
                                            (data.item.brandId == uiState.unsetBrandId || data.brandName.isNullOrBlank())),
                                        onClick = { onNavigateToDetail(data.item.id) },
                                        onEdit = { onNavigateToEdit(data.item.id) },
                                        onDelete = { itemToDelete = data.item }
                                    )
                                }
                            }
                        }
                    }
                }
                2 -> {
                    // Coordinate list content (tab 3)
                    CoordinateListContent(
                        onNavigateToDetail = onNavigateToCoordinateDetail,
                        onNavigateToEdit = onNavigateToCoordinateEdit,
                        viewModel = coordinateViewModel
                    )
                }
                3 -> {
                    WishlistContent(
                        onNavigateToDetail = onNavigateToDetail,
                        onNavigateToEdit = onNavigateToEdit
                    )
                }
                }
            }

        }
    }
}

@Composable
internal fun PurchaseReviewShortcut(reviewCount: Int, showPrices: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    if (!showPrices || reviewCount <= 0) return
    val skin = LolitaSkin.current
    LolitaCard(
        onClick = onClick,
        modifier = modifier.testTag("purchaseReviewShortcut").semantics(mergeDescendants = true) {},
        variant = CardVariant.COMPACT,
        contentPadding = PaddingValues(skin.spacingMedium)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(skin.spacingMedium)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(skin.spacingSmall)) {
                Text("待核对购买资料", style = MaterialTheme.typography.titleSmall)
                Text("$reviewCount 件服饰与小物 · 查看清单", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("去核对", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            SkinIcon(IconKey.ArrowForward, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun TodayOutfitShortcut(
    hasTodayOutfit: Boolean,
    imageUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val skin = LolitaSkin.current
    val accent = if (isSystemInDarkTheme()) skin.accentColorDark else skin.accentColor
    val status = if (hasTodayOutfit) "已记录" else "尚未记录"

    LolitaCard(
        modifier = modifier.semantics(mergeDescendants = true) { stateDescription = status },
        onClick = onClick,
        variant = CardVariant.COMPACT,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(skin.cornerRadiusMedium)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = skin.spacingSmall)
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(skin.spacingMedium)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(skin.cornerRadiusSmall))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                if (hasTodayOutfit && imageUrl != null) {
                    LolitaShimmerImage(
                        model = java.io.File(imageUrl),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        circularRevealEnabled = false
                    )
                } else {
                    SkinIcon(IconKey.Outfit, modifier = Modifier.size(24.dp), tint = accent)
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "今日穿搭",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (hasTodayOutfit) "已记录" else "尚未记录",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(skin.spacingSmall)
            ) {
                Text(
                    text = if (hasTodayOutfit) "查看" else "记录",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                SkinIcon(
                    IconKey.KeyboardArrowRight,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun NormalModeBar(
    selectedPage: Int,
    onSearchClick: () -> Unit,
    onTabSelected: (Int) -> Unit,
    onFilterClick: () -> Unit,
    activeFilterCount: Int,
    currentSort: SortOption,
    showPriceOptions: Boolean,
    showViewControls: Boolean = true,
    onSortSelected: (SortOption) -> Unit,
    onViewModeToggle: () -> Unit,
    viewModeIcon: IconKey
) {
    val pageTabs = listOf("位置", "服饰", "套装", "心愿")
    val contentColor = LocalContentColor.current

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth >= 360.dp && LocalDensity.current.fontScale < 1.5f
        val tools: @Composable () -> Unit = {
            if (selectedPage == 1) {
                if (compact) {
                    IconButton(
                        onClick = onFilterClick,
                        modifier = Modifier.size(48.dp).testTag("homeFilterButton").semantics {
                            contentDescription = "筛选"
                            if (activeFilterCount > 0) stateDescription = "已选 $activeFilterCount 项"
                        }
                    ) {
                        if (activeFilterCount > 0) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SkinIcon(IconKey.FilterList, Modifier.size(17.dp).testTag("homeFilterGlyph"), tint = contentColor)
                                WardrobeFilterBadge(activeFilterCount, compact = true)
                            }
                        } else {
                            SkinIcon(IconKey.FilterList, tint = contentColor)
                        }
                    }
                } else {
                    TextButton(
                        onClick = onFilterClick,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("homeFilterButton").semantics {
                            if (activeFilterCount > 0) stateDescription = "已选 $activeFilterCount 项"
                        }
                    ) {
                        SkinIcon(IconKey.FilterList, Modifier.size(18.dp), tint = contentColor)
                        Spacer(Modifier.width(6.dp))
                        Text("筛选", color = contentColor)
                        if (activeFilterCount > 0) {
                            Spacer(Modifier.width(4.dp))
                            WardrobeFilterBadge(activeFilterCount)
                        }
                    }
                }
            } else if (compact) {
                Spacer(Modifier.width(48.dp))
            }
            SortMenuButton(
                currentSort = currentSort,
                showPriceOptions = showPriceOptions,
                onSortSelected = onSortSelected,
                modifier = Modifier.size(48.dp),
                iconTint = contentColor.copy(alpha = 0.8f),
                icon = if (selectedPage == 1) IconKey.SwapVert else IconKey.Sort,
                defaultLabel = if (selectedPage == 1) "默认排序（服装优先）" else SortOption.DEFAULT.label
            )
            IconButton(
                onClick = onViewModeToggle,
                modifier = Modifier.size(48.dp).semantics { contentDescription = "切换展示方式" }
            ) {
                SkinIcon(viewModeIcon, tint = contentColor.copy(alpha = 0.8f))
            }
        }
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Search icon (left)
                IconButton(
                    onClick = onSearchClick,
                    modifier = Modifier.size(48.dp).semantics { contentDescription = "搜索物品" }
                ) {
                    SkinIcon(IconKey.Search, tint = contentColor)
                }

                // Tabs (centered)
                TabRow(
                    selectedTabIndex = selectedPage,
                    modifier = Modifier
                        .weight(1f),
                    containerColor = Color.Transparent,
                    contentColor = contentColor,
                    divider = {},
                    indicator = { tabPositions ->
                        SkinTabIndicator(
                            tabPositions = tabPositions,
                            selectedTabIndex = selectedPage
                        )
                    }
                ) {
                    pageTabs.forEachIndexed { index, label ->
                        Tab(
                            selected = selectedPage == index,
                            onClick = { onTabSelected(index) },
                            modifier = Modifier.heightIn(min = 34.dp),
                            selectedContentColor = contentColor,
                            unselectedContentColor = contentColor.copy(alpha = 0.88f)
                        ) {
                            Text(
                                text = label,
                                modifier = Modifier.padding(vertical = 8.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selectedPage == index) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip
                            )
                        }
                    }
                }
                if (compact) {
                    if (showViewControls) tools() else Spacer(Modifier.width(144.dp))
                }
            }
            if (!compact && showViewControls) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) { tools() }
            }
        }
    }
}

@Composable
private fun WardrobeFilterSummary(summary: String, canClear: Boolean, onClear: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).testTag("wardrobeFilterSummary"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            summary,
            Modifier.weight(1f).padding(vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (canClear) TextButton(onClick = onClear, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("清除筛选")
        }
    }
}

@Composable
private fun WardrobeFilterBadge(count: Int, compact: Boolean = false) {
    Surface(Modifier.testTag("homeFilterBadge"), shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
        Text(
            count.toString(),
            modifier = Modifier.padding(horizontal = if (compact) 2.dp else 4.dp),
            color = MaterialTheme.colorScheme.onSurface,
            style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
            maxLines = 1
        )
    }
}

@Composable
internal fun SearchModeBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onCancel: () -> Unit,
    focusRequester: FocusRequester,
    placeholder: String,
    inputModifier: Modifier = Modifier
) {
    val contentColor = LocalContentColor.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(20.dp),
            color = contentColor.copy(alpha = 0.2f)
        ) {
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .focusRequester(focusRequester)
                    .then(inputModifier),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = contentColor),
                cursorBrush = SolidColor(contentColor),
                decorationBox = { innerTextField ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SkinIcon(IconKey.Search, modifier = Modifier.size(18.dp), tint = contentColor.copy(alpha = 0.7f))
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.weight(1f)) {
                            if (query.isEmpty()) {
                                Text(placeholder, color = contentColor.copy(alpha = 0.6f), style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            innerTextField()
                        }
                        if (query.isNotEmpty()) {
                            SkinIcon(
                                IconKey.Close,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { onQueryChange("") },
                                tint = contentColor.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            )
        }
        Text(
            "取消",
            color = contentColor,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.clickable { onCancel() }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ItemCard(
    data: ItemCardData,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val item = data.item
    val skin = LolitaSkin.current
    var showMenu by remember { mutableStateOf(false) }
    val imageShape = RoundedCornerShape(skin.cornerRadiusSmall)
    val details = listOfNotNull(
        data.categoryName?.takeIf { it.isNotBlank() },
        item.colors.takeIf { it.isNotEmpty() }?.joinToString("、")
    ).joinToString(" · ")

    LolitaCard(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(skin.spacingMedium)
        ) {
            if (item.imageUrls.isNotEmpty()) {
                LolitaShimmerImage(
                    model = item.imageUrls.firstOrNull()?.let { java.io.File(it) },
                    contentDescription = item.name,
                    modifier = Modifier
                        .size(88.dp)
                        .heroSharedElement("itemImage-${item.id}")
                        .clip(imageShape),
                    contentScale = ContentScale.Crop,
                    placeholderInitial = item.name.firstOrNull()?.toString()
                )
            } else {
                Box(
                    modifier = Modifier.size(88.dp).clip(imageShape).background(
                        Brush.linearGradient(listOf(
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f),
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                        ))
                    ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = data.categoryName?.firstOrNull()?.toString() ?: "?",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(skin.spacingSmall)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.status != ItemStatus.WISHED && data.showPrice && data.itemPrice != null && data.itemPrice > 0) {
                        Text(
                            text = "¥%.0f".format(data.itemPrice),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = skin.spacingSmall)
                        )
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }, modifier = Modifier.semantics { contentDescription = "编辑或删除物品" }) {
                            SkinIcon(IconKey.Edit, tint = MaterialTheme.colorScheme.primary)
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("编辑") },
                                onClick = { showMenu = false; onEdit() },
                                leadingIcon = { SkinIcon(IconKey.Edit) }
                            )
                            DropdownMenuItem(
                                text = { Text("删除") },
                                onClick = { showMenu = false; onDelete() },
                                leadingIcon = { SkinIcon(IconKey.Delete, tint = MaterialTheme.colorScheme.error) },
                                colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error)
                            )
                        }
                    }
                }
                if (item.status == ItemStatus.WISHED && data.showPrice && data.itemPrice != null) {
                    Text("参考 ¥%.2f".format(data.itemPrice), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary)
                }
                data.brandName?.let { brand ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(skin.spacingSmall)
                    ) {
                        BrandLogo(logoUrl = data.brandLogoUrl, brandName = brand, size = 14.dp)
                        Text(
                            text = brand,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (details.isNotEmpty()) {
                    Text(
                        text = details,
                        style = MaterialTheme.typography.metadata,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (item.parentItemId != null) {
                    Text(
                        text = if (item.includedInParentPrice) "小物 · 随主件计价" else "小物 · 独立计价",
                        style = MaterialTheme.typography.metadata,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(skin.spacingSmall),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(6.dp).clip(CircleShape).background(
                            when (item.status) {
                                ItemStatus.OWNED -> MaterialTheme.colorScheme.tertiary
                                ItemStatus.WISHED -> MaterialTheme.colorScheme.primary
                                ItemStatus.PENDING_BALANCE, ItemStatus.PENDING_PAYMENT, ItemStatus.PENDING_REVIEW -> MaterialTheme.colorScheme.secondary
                            }
                        )
                    )
                    Text(
                        text = when (item.status) {
                            ItemStatus.OWNED -> "已拥有"
                            ItemStatus.WISHED -> "心愿"
                            ItemStatus.PENDING_BALANCE -> "待补尾款"
                            ItemStatus.PENDING_PAYMENT -> "待付款"
                            ItemStatus.PENDING_REVIEW -> "待核对"
                        },
                        style = MaterialTheme.typography.metadata,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

// region Skeleton composables for loading state

@Composable
private fun ItemCardSkeleton(modifier: Modifier = Modifier) {
    LolitaCard(
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ShimmerRect(
                width = 88.dp,
                height = 88.dp,
                shape = RoundedCornerShape(12.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ShimmerLine(widthFraction = 0.7f, height = 20.dp)
                ShimmerLine(widthFraction = 0.5f, height = 16.dp)
                ShimmerLine(widthFraction = 0.4f, height = 14.dp)
            }
        }
    }
}

@Composable
private fun ItemGridCardSkeleton(modifier: Modifier = Modifier) {
    LolitaCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(0.dp)
    ) {
        Column {
            ShimmerRect(
                width = 200.dp,
                height = 160.dp,
                shape = RoundedCornerShape(topStart = LolitaSkin.current.cornerRadiusMedium, topEnd = LolitaSkin.current.cornerRadiusMedium),
                modifier = Modifier.fillMaxWidth().aspectRatio(0.8f)
            )
            Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ShimmerLine(widthFraction = 0.8f, height = 40.dp)
                ShimmerLine(widthFraction = 0.5f, height = 14.dp)
                ShimmerLine(widthFraction = 0.4f, height = 14.dp)
            }
        }
    }
}

@Composable
private fun GalleryCardSkeleton(modifier: Modifier = Modifier) {
    val skin = LolitaSkin.current
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = skin.cardShape,
        colors = CardDefaults.cardColors(
            containerColor = if (isSystemInDarkTheme()) skin.cardContainerColorDark else skin.cardContainerColor
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = skin.cardElevation),
        border = skin.cardBorderStroke
    ) {
        ShimmerRect(
            width = 200.dp,
            height = 240.dp,
            shape = skin.cardShape,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// endregion

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ItemGridCard(
    data: ItemCardData,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    showBrand: Boolean = true,
    showSpecifications: Boolean = false
) {
    val item = data.item
    val brandName = data.brandName.takeIf { showBrand }
    val brandLogoUrl = data.brandLogoUrl
    val categoryName = data.categoryName
    val itemPrice = data.itemPrice
    val showPrice = data.showPrice
    var showMenu by remember { mutableStateOf(false) }
    val skin = LolitaSkin.current
    val filterAccent = if (isSystemInDarkTheme()) skin.accentColorDark else skin.accentColor

    LolitaCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(0.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { showMenu = true }
                )
        ) {
            Column {
                // Image area with price overlay
                Box {
                    if (item.imageUrls.isNotEmpty()) {
                        LolitaShimmerImage(
                            model = java.io.File(item.imageUrls.first()),
                            contentDescription = item.name,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.8f)
                                .heroSharedElement("itemImage-${item.id}")
                                .clip(RoundedCornerShape(topStart = LolitaSkin.current.cornerRadiusMedium, topEnd = LolitaSkin.current.cornerRadiusMedium)),
                            contentScale = ContentScale.Crop,
                            placeholderInitial = item.name.firstOrNull()?.toString()
                        )
                    } else {
                        val initial = categoryName?.firstOrNull()?.toString() ?: "?"
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.8f)
                                .clip(RoundedCornerShape(topStart = LolitaSkin.current.cornerRadiusMedium, topEnd = LolitaSkin.current.cornerRadiusMedium))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f),
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initial,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (showPrice && itemPrice != null && (itemPrice > 0 || item.status == ItemStatus.WISHED)) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp),
                            color = Color.Black.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = if (item.status == ItemStatus.WISHED) "参考 ¥%.2f".format(itemPrice) else "¥%.0f".format(itemPrice),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.metadata,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }

                // Info area
                Column(
                    modifier = Modifier.padding(horizontal = skin.spacingMedium, vertical = skin.spacingMedium),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (showSpecifications) {
                        val details = listOfNotNull(categoryName, item.colors.firstOrNull()).joinToString(" · ")
                        if (details.isNotBlank()) Text(details, style = MaterialTheme.typography.metadata,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (item.parentItemId != null) {
                        Text(if (item.includedInParentPrice) "小物 · 随主件计价" else "小物 · 独立计价",
                            style = MaterialTheme.typography.metadata, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    brandName?.let {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            BrandLogo(logoUrl = brandLogoUrl, brandName = brandName, size = 14.dp)
                            Text(
                                text = it,
                                style = MaterialTheme.typography.metadata,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    when (item.status) {
                                        ItemStatus.OWNED -> MaterialTheme.colorScheme.tertiary
                                        ItemStatus.WISHED -> MaterialTheme.colorScheme.primary
                                        ItemStatus.PENDING_BALANCE, ItemStatus.PENDING_PAYMENT, ItemStatus.PENDING_REVIEW -> MaterialTheme.colorScheme.secondary
                                    }
                                )
                        )
                        Text(
                            text = when (item.status) {
                                ItemStatus.OWNED -> "已拥有"
                                ItemStatus.WISHED -> "心愿"
                                ItemStatus.PENDING_BALANCE -> "待补尾款"
                                ItemStatus.PENDING_PAYMENT -> "待付款"
                                ItemStatus.PENDING_REVIEW -> "待核对"
                            },
                            style = MaterialTheme.typography.metadata,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (showMenu) {
                DropdownMenu(
                    expanded = true,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("编辑") },
                        onClick = { showMenu = false; onEdit() },
                        leadingIcon = { SkinIcon(IconKey.Edit) }
                    )
                    DropdownMenuItem(
                        text = { Text("删除") },
                        onClick = { showMenu = false; onDelete() },
                        leadingIcon = {
                            SkinIcon(IconKey.Delete, tint = MaterialTheme.colorScheme.error)
                        },
                        colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error)
                    )
                }
            }
        }
    }
}

private val WardrobeFamily.filterLabel: String
    get() = if (this == WardrobeFamily.UNCONFIRMED) "品类待确认" else label

private val wardrobeFilterFamilies = WardrobeFamily.entries.filterNot { it == WardrobeFamily.UNCONFIRMED } +
    WardrobeFamily.UNCONFIRMED

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterPanel(
    uiState: ItemListUiState,
    onSeasonSelected: (String?) -> Unit,
    onStyleSelected: (String?) -> Unit,
    onColorSelected: (String?) -> Unit,
    onBrandSelected: (Long?) -> Unit,
    viewModel: ItemListViewModel,
    locations: List<com.lolita.app.data.local.entity.Location>
) {
    // Collect brand options that items actually use
    val usedBrandIds = uiState.items.map { it.brandId }.toSet()
    val brandOptions = uiState.brandNames.filter { it.key in usedBrandIds }
        .entries.sortedBy { it.value }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("品类", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                modifier = Modifier.fillMaxWidth().testTag("wardrobeFamilyFilters"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = uiState.filterFamily == null,
                    onClick = { viewModel.filterByFamily(null) },
                    label = { Text("全部") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                wardrobeFilterFamilies.forEach { family ->
                    FilterChip(
                        selected = uiState.filterFamily == family,
                        onClick = { viewModel.filterByFamily(family) },
                        label = { Text(family.filterLabel) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
            Text("付款状态", style = MaterialTheme.typography.labelLarge)
            FilterChip(
                selected = uiState.filterPendingPaymentOnly,
                onClick = viewModel::togglePendingPaymentOnly,
                label = { Text("待付款") },
                modifier = Modifier.heightIn(min = 48.dp)
            )
            WardrobeCategorySelector(uiState.filterCategoryId ?: 0L,
                uiState.categoryOptions.filter { uiState.filterFamily == null || it.categorySemantic.family == uiState.filterFamily },
                { viewModel.filterByCategory(it) }, preferredFamily = uiState.filterFamily, emptyLabel = "全部类型")
            if (uiState.filterCategoryId != null) TextButton(onClick = { viewModel.filterByCategory(null) }) { Text("清除类型筛选") }
            OutlinedTextField(uiState.filterSize, viewModel::filterBySize, label = { Text("尺码") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            var chooseLocation by remember { mutableStateOf(false) }
            OutlinedButton(onClick = { chooseLocation = true }, modifier = Modifier.fillMaxWidth()) {
                Text(uiState.filterLocationId?.let { room ->
                    StorageTree.pathFor(room, uiState.filterStorageNodeId, locations, uiState.storageNodes)
                } ?: "全部位置")
            }
            if (chooseLocation) com.lolita.app.ui.screen.common.StorageDestinationDialog(
                locations, uiState.storageNodes, onDismiss = { chooseLocation = false },
                onSelect = { room, node -> viewModel.filterByStorage(room, node); chooseLocation = false },
                allowUnassigned = false, title = "筛选存放位置"
            )
            if (uiState.filterLocationId != null) TextButton(onClick = { viewModel.filterByStorage(null, null) }) { Text("清除位置筛选") }
            if (uiState.filterFamily == WardrobeFamily.WIG || uiState.filterFamily == WardrobeFamily.FOOTWEAR) {
                OutlinedTextField(uiState.filterSpecification, viewModel::filterBySpecification,
                    label = { Text(if (uiState.filterFamily == WardrobeFamily.WIG) "发长或直卷" else "鞋码或跟高") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            // Season
            if (uiState.seasonOptions.isNotEmpty()) {
                FilterOptionRow(
                    label = "季节",
                    options = uiState.seasonOptions,
                    selectedValue = uiState.filterSeason,
                    onSelected = { onSeasonSelected(it) },
                    onClear = { onSeasonSelected(null) }
                )
            }
            // Style
            if (uiState.styleOptions.isNotEmpty()) {
                FilterOptionRow(
                    label = "风格",
                    options = uiState.styleOptions,
                    selectedValue = uiState.filterStyle,
                    onSelected = { onStyleSelected(it) },
                    onClear = { onStyleSelected(null) }
                )
            }
            // Color
            if (uiState.colorOptions.isNotEmpty()) {
                FilterOptionRow(
                    label = "颜色",
                    options = uiState.colorOptions,
                    selectedValue = uiState.filterColor,
                    onSelected = { onColorSelected(it) },
                    onClear = { onColorSelected(null) }
                )
            }
            // Brand
            if (brandOptions.isNotEmpty()) {
                FilterOptionRow(
                    label = "品牌",
                    options = brandOptions.map { it.value },
                    selectedValue = uiState.filterBrandId?.let { uiState.brandNames[it] },
                    onSelected = { name ->
                        val id = brandOptions.firstOrNull { it.value == name }?.key
                        onBrandSelected(id)
                    },
                    onClear = { onBrandSelected(null) },
                    searchable = true
                )
            }
        }
    }
}

@Composable
private fun FilterOptionRow(
    label: String,
    options: List<String>,
    selectedValue: String?,
    onSelected: (String) -> Unit,
    onClear: () -> Unit,
    searchable: Boolean = false
) {
    var expanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(min = 36.dp)
        )
        Box(modifier = Modifier.weight(1f)) {
            FilterChip(
                selected = selectedValue != null,
                onClick = {
                    searchQuery = ""
                    expanded = true
                },
                label = {
                    Text(
                        text = selectedValue ?: "全部",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                trailingIcon = if (selectedValue != null) {
                    {
                        SkinIcon(IconKey.Close, modifier = Modifier
                                .size(14.dp)
                                .clickable { onClear() })
                    }
                } else null,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                    selectedLabelColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.heightIn(min = 30.dp)
            )

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.heightIn(max = 280.dp)
            ) {
                if (searchable) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("搜索", style = MaterialTheme.typography.bodyMedium) },
                        modifier = Modifier
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .width(200.dp),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall,
                        shape = RoundedCornerShape(8.dp)
                    )
                }
                val filtered = if (searchQuery.isBlank()) options
                    else options.filter { it.contains(searchQuery, ignoreCase = true) }
                filtered.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                option,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        onClick = {
                            onSelected(option)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}
