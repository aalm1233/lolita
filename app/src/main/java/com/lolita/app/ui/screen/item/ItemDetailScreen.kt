package com.lolita.app.ui.screen.item

import com.lolita.app.ui.screen.common.uiErrorText

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lolita.app.ui.screen.common.LolitaShimmerImage
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lolita.app.data.local.entity.Item
import com.lolita.app.domain.model.mannequinSubject
import com.lolita.app.domain.model.MannequinPresentation
import com.lolita.app.domain.model.CategorySemantic
import com.lolita.app.domain.model.supportsMaterialPreparation
import com.lolita.app.domain.model.supportsVirtualTryOn
import com.lolita.app.domain.model.productReferenceImages
import com.lolita.app.domain.usecase.OrderAccounting
import com.lolita.app.ui.theme.skin.component.skinClickable
import com.lolita.app.data.local.entity.ItemPriority
import com.lolita.app.data.local.entity.ItemStatus
import com.lolita.app.data.local.entity.PriceType
import com.lolita.app.ui.component.FullScreenImageViewer
import com.lolita.app.ui.component.ImageGalleryPager
import com.lolita.app.ui.screen.common.GradientTopAppBar
import com.lolita.app.ui.screen.common.BrandLogo
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.FlowRow
import com.lolita.app.ui.screen.common.findColorHex
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import com.lolita.app.ui.screen.common.SectionHeader
import com.lolita.app.ui.screen.common.LolitaCard
import com.lolita.app.ui.screen.common.CardVariant
import com.lolita.app.ui.screen.common.ImageFrame
import com.lolita.app.ui.screen.common.ExpandableInfo
import com.lolita.app.ui.screen.common.LolitaSection
import com.lolita.app.ui.screen.common.ShimmerLine
import com.lolita.app.ui.screen.common.ShimmerRect
import com.lolita.app.ui.theme.numericReading
import com.lolita.app.ui.theme.LolitaSkin
import com.lolita.app.ui.theme.skin.icon.IconKey
import com.lolita.app.ui.theme.skin.icon.SkinIcon
import androidx.compose.ui.platform.testTag
import com.lolita.app.data.local.entity.ItemPurchaseReview
import com.lolita.app.data.local.entity.PurchaseRecordStatus
import com.valentinilk.shimmer.ShimmerBounds
import com.valentinilk.shimmer.rememberShimmer
import com.valentinilk.shimmer.shimmer

/**
 * Item Detail Screen - 物品详情界面
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemDetailScreen(
    itemId: Long,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onNavigateToPriceManage: () -> Unit = {},
    onNavigateToRecommendation: (Long) -> Unit = {},
    onNavigateToItem: (Long) -> Unit = {},
    onCreateChild: (Long) -> Unit = {},
    onNavigateToParentPriceManage: (Long) -> Unit = onNavigateToItem,
    onNavigateToTryOn: (Long) -> Unit = {},
    onNavigateToMannequin: (Long) -> Unit = {},
    onNavigateToLocation: (Long) -> Unit = {},
    onCopyToNew: (String) -> Unit = {},
    viewModel: ItemEditViewModel = viewModel(),
    currentMaterial: com.lolita.app.data.local.entity.ItemTryOnMaterial? = null,
    onNavigateToMaterial: (Long) -> Unit = {},
    onSupplement: (Long) -> Unit = {},
    onViewMaterial: (Long) -> Unit = onNavigateToMaterial,
    onNavigateToRecordPayment: (Long) -> Unit = {},
    onNavigateToStorage: (Long, Long?) -> Unit = { room, _ -> onNavigateToLocation(room) },
    onNavigateToCoordinate: (Long) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val sourceRecords by viewModel.sourceRecords.collectAsState()
    val sourceUriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    val skin = LolitaSkin.current
    val heroHeight = (LocalConfiguration.current.screenHeightDp * 0.30f).dp.coerceIn(180.dp, 248.dp)
    val heroShape = skin.cardShape
    val coroutineScope = rememberCoroutineScope()
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showError by remember { mutableStateOf<String?>(null) }
    var showAttachPicker by remember { mutableStateOf(false) }
    var childToAttach by remember { mutableStateOf<Item?>(null) }
    var shareChildPrice by remember { mutableStateOf(false) }
    var childToDetach by remember { mutableStateOf<Item?>(null) }
    LaunchedEffect(uiState.coverError) {
        uiState.coverError?.let { showError = it; viewModel.clearCoverError() }
    }

    // Load item data
    LaunchedEffect(itemId) {
        viewModel.loadDetail(itemId)
    }

    // Show error dialog
    if (showError != null) {
        AlertDialog(
            onDismissRequest = { showError = null },
            title = { Text("操作未完成") },
            text = { Text(showError ?: "") },
            confirmButton = {
                TextButton(onClick = { showError = null }) {
                    Text("确定")
                }
            }
        )
    }

    // Show delete confirmation dialog
    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("确认删除") },
            text = { Text("将删除该物品及相关价格、付款记录，此操作无法撤销。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        coroutineScope.launch {
                            viewModel.deleteItem()
                                .onSuccess { onBack() }
                                .onFailure { showError = uiErrorText(it) }
                        }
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
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    if (showAttachPicker) {
        val parentIds = uiState.allItems.mapNotNull { it.parentItemId }.toSet()
        ItemSearchPickerDialog(
            title = "添加已有小物",
            items = uiState.allItems.filter { it.id != itemId && it.parentItemId == null && it.id !in parentIds },
            onSelect = { childToAttach = it; shareChildPrice = false; showAttachPicker = false },
            onDismiss = { showAttachPicker = false }
        )
    }
    childToAttach?.let { child ->
        AlertDialog(
            onDismissRequest = { childToAttach = null },
            title = { Text("关联 ${child.name}") },
            text = {
                Column {
                    Text("关联只改变所属主件，保留小物的图片、尺寸与穿搭记录。")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = shareChildPrice, onCheckedChange = { shareChildPrice = it })
                        Text("随主件计价")
                    }
                    Text(if (shareChildPrice) "不单独计价，随主件付清后变为已拥有"
                        else "保留独立价格，按自己的付款判断拥有状态",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    coroutineScope.launch {
                        viewModel.attachExistingChild(child.id, shareChildPrice)
                            .onSuccess { childToAttach = null }
                            .onFailure { childToAttach = null; showError = uiErrorText(it) }
                    }
                }) { Text("关联") }
            },
            dismissButton = { TextButton(onClick = { childToAttach = null }) { Text("取消") } }
        )
    }
    childToDetach?.let { child ->
        AlertDialog(
            onDismissRequest = { childToDetach = null },
            title = { Text("解除小物关联") },
            text = { Text("${child.name} 将变为独立服饰，现有图片、穿搭和付款记录都会保留；共用价格的小物解除后需要单独录入价格。") },
            confirmButton = {
                TextButton(onClick = {
                    coroutineScope.launch {
                        viewModel.detachChild(child.id).onSuccess { childToDetach = null }
                            .onFailure { childToDetach = null; showError = uiErrorText(it) }
                    }
                }) { Text("解除关联") }
            },
            dismissButton = { TextButton(onClick = { childToDetach = null }) { Text("取消") } }
        )
    }

    val hasImage = uiState.item?.imageUrls?.isNotEmpty() == true

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            run {
                GradientTopAppBar(
                    title = { Text("物品详情") },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "返回" }) {
                            SkinIcon(IconKey.ArrowBack)
                        }
                    },
                    actions = {
                        IconButton(onClick = { onEdit(itemId) }, modifier = Modifier.semantics { contentDescription = "编辑物品" }) {
                            SkinIcon(IconKey.Edit)
                        }
                        IconButton(onClick = { showDeleteDialog = true }, modifier = Modifier.semantics { contentDescription = "删除物品" }) {
                            SkinIcon(IconKey.Delete, tint = MaterialTheme.colorScheme.error)
                        }
                    }
                )
            }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        if (uiState.isLoading) {
            val shimmer = rememberShimmer(ShimmerBounds.Window)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = padding.calculateTopPadding(),
                        bottom = padding.calculateBottomPadding()
                    )
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                // Hero image skeleton
                ShimmerRect(
                    width = 400.dp,
                    height = heroHeight,
                    shape = heroShape,
                    modifier = Modifier.fillMaxWidth().shimmer(shimmer)
                )
                // Content section skeleton
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Name + status
                    ShimmerLine(widthFraction = 0.7f, height = 24.dp, modifier = Modifier.shimmer(shimmer))
                    ShimmerLine(widthFraction = 0.4f, height = 16.dp, modifier = Modifier.shimmer(shimmer))
                    // Basic info card
                    LolitaCard(modifier = Modifier.fillMaxWidth().shimmer(shimmer)) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ShimmerLine(widthFraction = 0.3f, height = 18.dp)
                            ShimmerLine(widthFraction = 0.8f, height = 14.dp)
                            ShimmerLine(widthFraction = 0.6f, height = 14.dp)
                            ShimmerLine(widthFraction = 0.7f, height = 14.dp)
                            ShimmerLine(widthFraction = 0.5f, height = 14.dp)
                        }
                    }
                    // Price info card
                    LolitaCard(modifier = Modifier.fillMaxWidth().shimmer(shimmer)) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ShimmerLine(widthFraction = 0.3f, height = 18.dp)
                            ShimmerLine(widthFraction = 0.9f, height = 14.dp)
                            ShimmerLine(widthFraction = 0.6f, height = 14.dp)
                        }
                    }
                }
            }
        } else {
            val item = uiState.item
            if (item == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Text("物品不存在")
                }
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                top = padding.calculateTopPadding(),
                                bottom = padding.calculateBottomPadding()
                            )
                            .verticalScroll(rememberScrollState())
                    ) {
                    // Image section
                    if (item.imageUrls.isNotEmpty()) {
                        key(item.id, item.imageUrls.first()) {
                            var showFullScreen by remember { mutableStateOf(false) }
                            var selectedPage by remember { mutableIntStateOf(0) }
                            var currentPage by remember { mutableIntStateOf(0) }
                            ImageFrame(Modifier.fillMaxWidth().padding(horizontal=skin.spacingLarge,vertical=skin.spacingMedium)) {
                            ImageGalleryPager(
                                imageUrls = item.imageUrls,
                                onImageClick = { page -> selectedPage = page; showFullScreen = true },
                                modifier = Modifier.fillMaxWidth().height(heroHeight).testTag("item-detail-images"),
                                contentDescription = item.name,
                                sharedTransitionKey = "itemImage-${item.id}",
                                contentScale = ContentScale.Fit,
                                imageShape = heroShape,
                                imageBackgroundColor = MaterialTheme.colorScheme.surface,
                                onPageChanged = { currentPage = it }
                            )
                            }
                            val path = item.imageUrls.getOrNull(currentPage)
                            val isCover = path == item.imageUrls.first()
                            Row(Modifier.fillMaxWidth().padding(horizontal = skin.spacingLarge),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text("${currentPage + 1} / ${item.imageUrls.size}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.weight(1f))
                                TextButton(onClick = { path?.let(viewModel::setImageCover) },
                                    enabled = path != null && !isCover && !uiState.isSettingCover && !uiState.isSaving) {
                                    Text(if (uiState.isSettingCover) "设置中…" else if (isCover) "当前封面" else "设为封面")
                                }
                            }
                            if (showFullScreen) FullScreenImageViewer(imageUrls = item.imageUrls,
                                initialPage = selectedPage, onDismiss = { showFullScreen = false })
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp)
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(88.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f)
                                )
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = item.name.firstOrNull()?.toString() ?: "?",
                                            style = MaterialTheme.typography.headlineMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "暂无图片",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Content section
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(skin.spacingLarge),
                        verticalArrangement = Arrangement.spacedBy(skin.spacingMedium)
                    ) {
                        // Name and status
                        Column(verticalArrangement=Arrangement.spacedBy(skin.spacingSmall)) {
                            uiState.brands.find{it.id==item.brandId && !it.isUnsetBrand}?.let{brand->Text(brand.name,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary)}
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.headlineSmall,
                                    modifier = Modifier.weight(1f).padding(end = skin.spacingMedium),
                                    softWrap = true
                                )

                                StatusBadge(item.status)
                            }

                            if (item.status == ItemStatus.WISHED) {
                                Spacer(modifier = Modifier.height(8.dp))
                                PriorityBadge(item.priority)
                            }
                        }

                        val locationId = item.locationId?.takeIf { item.status.supportsStorage }
                        val coordinate = uiState.coordinates.firstOrNull { it.id == item.coordinateId }
                        if (locationId != null || item.coordinateId != null) {
                            LolitaCard(variant = CardVariant.COMPACT, modifier = Modifier.fillMaxWidth()) {
                                Column {
                                    if (locationId != null) {
                                        val path = com.lolita.app.domain.model.StorageTree.pathFor(
                                            locationId, item.storageNodeId, uiState.locations, uiState.storageNodes)
                                        ItemDetailLink("存放位置", path) { onNavigateToStorage(locationId, item.storageNodeId) }
                                    }
                                    coordinate?.let { value ->
                                        ItemDetailLink("所属套装", value.name) { onNavigateToCoordinate(value.id) }
                                    } ?: if (item.coordinateId != null) {
                                        DetailRow("所属套装", "资料暂不可用")
                                    } else Unit
                                }
                            }
                        }

                        ItemOrderSummary(
                            item = item,
                            uiState = uiState,
                            onNavigateToPriceManage = onNavigateToPriceManage,
                            onNavigateToRecordPayment = onNavigateToRecordPayment,
                            onNavigateToItem = onNavigateToItem,
                            onNavigateToParentPriceManage = onNavigateToParentPriceManage
                        )

                        LolitaSection(title = "基本信息") {
                            val brand = uiState.brands.find { it.id == item.brandId }
                            row {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            modifier = Modifier.size(6.dp),
                                            shape = MaterialTheme.shapes.extraLarge,
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                        ) {}
                                        Text(
                                            text = "品牌",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        BrandLogo(brand = brand, size = 20.dp)
                                        Text(
                                            text = if (brand?.isUnsetBrand == true) "未设置品牌" else brand?.name ?: "资料暂不可用",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }

                            row {
                                DetailRow(
                                    label = "类型",
                                    value = uiState.categories.find { it.id == item.categoryId }?.name ?: "资料暂不可用"
                                )
                            }

                            item.colors.takeIf { it.isNotEmpty() }?.let { colors ->
                                if (colors.isNotEmpty()) {
                                    row {
                                        ColorChipsRow(label = "颜色", colors = colors)
                                    }
                                }
                            }
                            item.season?.let { season ->
                                if (season.isNotEmpty()) row { DetailRow(label = "季节", value = season.replace(",", "、")) }
                            }
                            item.style?.let { style ->
                                if (style.isNotEmpty()) row { DetailRow(label = "风格", value = style) }
                            }
                            item.source?.let { source ->
                                if (source.isNotEmpty()) row { DetailRow(label = "来源", value = source) }
                            }
                        }

                        com.lolita.app.ui.screen.square.SquareItemSources(sourceRecords, com.lolita.app.ui.screen.price.pricingMoneyVisible())
                        LolitaSection("商品来源") {
                            sourceRecords.mapNotNull { it.publicUrl }.distinct().forEach { url -> row {
                                Text(url,style=MaterialTheme.typography.bodySmall)
                                TextButton(onClick={runCatching { sourceUriHandler.openUri(url) }.onFailure { showError="商品链接无法打开，请稍后重试" }}){Text("查看公开商品链接")}
                            } }
                            row {
                            TextButton(onClick={onSupplement(item.id)},modifier=Modifier.fillMaxWidth()){Text("补全本件商品资料")}
                        } }
                        TextButton(onClick = { coroutineScope.launch {
                            runCatching { viewModel.copyToNewDraft() }.onSuccess(onCopyToNew).onFailure { showError = uiErrorText(it) }
                        } }, modifier = Modifier.fillMaxWidth()) { Text("复制资料为新物品") }

                        WardrobeSpecificationDetails(
                            uiState.categories.firstOrNull { it.id == item.categoryId }?.categorySemantic ?: com.lolita.app.domain.model.CategorySemantic.UNCONFIRMED,
                            com.lolita.app.domain.model.WardrobeSpecifications.decode(item.specificationsJson), item.composition)

                        item.parentItemId?.let { parentId ->
                            val parent = uiState.allItems.find { it.id == parentId }
                            LolitaSection(title = "所属主件") {
                                row {
                                    TextButton(onClick = { onNavigateToItem(parentId) }, modifier = Modifier.fillMaxWidth()) {
                                        Text(parent?.name ?: "查看主件")
                                        Spacer(Modifier.width(8.dp))
                                        SkinIcon(IconKey.ArrowForward, modifier = Modifier.size(16.dp))
                                    }
                                    Text(if (item.includedInParentPrice) "已随主件计价，拥有状态随主件"
                                        else "独立计价，拥有状态按本件付款计算",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        if (item.parentItemId == null) {
                            if (uiState.children.isEmpty()) {
                                LolitaCard(modifier = Modifier.fillMaxWidth(), variant = CardVariant.COMPACT) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(skin.spacingSmall)
                                    ) {
                                        Text("小物", modifier = Modifier.weight(1f),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        TextButton(onClick = { onCreateChild(item.id) }) {
                                            SkinIcon(IconKey.Add, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(skin.spacingSmall))
                                            Text("新增小物")
                                        }
                                        TextButton(onClick = { showAttachPicker = true }) { Text("添加已有") }
                                    }
                                }
                            } else {
                                LolitaSection(title = "所属小物", action = {
                                    TextButton(onClick = { onCreateChild(item.id) }) {
                                        SkinIcon(IconKey.Add, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("新增小物")
                                    }
                                }) {
                                    uiState.children.forEach { child ->
                                        row {
                                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                Row(modifier = Modifier.weight(1f).skinClickable { onNavigateToItem(child.id) }
                                                    .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    LolitaShimmerImage(model = child.imageUrls.firstOrNull(), contentDescription = child.name,
                                                        modifier = Modifier.size(48.dp).clip(MaterialTheme.shapes.small),
                                                        contentScale = ContentScale.Crop, placeholderInitial = child.name.firstOrNull()?.toString())
                                                    Spacer(Modifier.width(12.dp))
                                                    Column(Modifier.weight(1f)) {
                                                        Text(child.name, style = MaterialTheme.typography.bodyMedium)
                                                        Text(if (child.includedInParentPrice) "随主件计价" else "独立计价",
                                                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                        Text(itemStatusLabel(child.status), style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.primary)
                                                    }
                                                }
                                                TextButton(onClick = { childToDetach = child }) { Text("解除") }
                                            }
                                        }
                                    }
                                    row {
                                        OutlinedButton(onClick = { showAttachPicker = true }, modifier = Modifier.fillMaxWidth()) {
                                            Text("添加已有小物")
                                        }
                                    }
                                }
                            }
                        }

                        if (item.description.isNotEmpty()) {
                            val fromSquare=item.description.startsWith("广场资料 ·")
                            val split=item.description.indexOf("\n来源与购买快照")
                            LolitaSection(if(fromSquare) "物品资料与来源" else "备注") {
                                row { Column(verticalArrangement=Arrangement.spacedBy(skin.spacingMedium)) {
                                    if(fromSquare) {
                                        if(split>0)Text(item.description.substringBefore("\n来源与购买快照").substringAfter("\n"),style=MaterialTheme.typography.bodyLarge)
                                        else Text("来自广场的商品资料，完整来源保留如下。",style=MaterialTheme.typography.bodyMedium)
                                        ExpandableInfo("查看完整来源与购买快照") {
                                            Text(if(split>0)item.description.substring(split+1) else item.description,style=MaterialTheme.typography.bodyMedium)
                                        }
                                    } else Text(item.description,style=MaterialTheme.typography.bodyLarge)
                                } }
                            }
                        }

                        if (!item.size.isNullOrEmpty() || item.sizeChartImageUrl != null || item.sizeChartImageUrls.isNotEmpty()) {
                            LolitaCard(modifier = Modifier.fillMaxWidth()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SectionHeader(title = "尺码与资料图")
                                    if (!item.size.isNullOrEmpty()) {
                                        Spacer(Modifier.height(8.dp))
                                        DetailRow(label = "尺码", value = item.size!!)
                                    }
                                    val charts = (listOfNotNull(item.sizeChartImageUrl) + item.sizeChartImageUrls).distinct()
                                    if (charts.isNotEmpty()) {
                                        SizeChartGallery(charts)
                                    }
                                }
                            }
                        }

                        if (item.status == ItemStatus.OWNED || item.status.supportsVirtualTryOn ||
                            mannequinSubject(uiState.categories.firstOrNull { it.id == item.categoryId }, confirmedSemantics = true)?.presentation == MannequinPresentation.WIG_HEAD) LolitaCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(skin.spacingSmall)) {
                                MannequinDetailEntry(item, uiState.categories.firstOrNull { it.id == item.categoryId }, onNavigateToMannequin)

                                if (item.status == ItemStatus.OWNED) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        OutlinedButton(
                                            onClick = { onNavigateToRecommendation(item.id) },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                        ) {
                                            SkinIcon(IconKey.Star, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("搭配推荐")
                                        }
                                    }
                                }
                                if (item.status.supportsVirtualTryOn) {
                                    OutlinedButton(
                                        onClick = { onNavigateToTryOn(item.id) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        SkinIcon(IconKey.Outfit, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(skin.spacingMedium))
                                        Text("虚拟试衣")
                                    }
                                }
                            }
                        }

                        ItemDisplaySection(item, uiState.categories.firstOrNull { it.id == item.categoryId }, currentMaterial,
                            onNavigateToMaterial, onViewMaterial)

                        LolitaCard {
                            com.lolita.app.ui.screen.common.ExpandableInfo("记录信息") {
                            Column {
                                DetailRow(
                                    label = "创建时间",
                                    value = formatDate(item.createdAt)
                                )
                            }
                            Column {
                                DetailRow(
                                    label = "更新时间",
                                    value = formatDate(item.updatedAt)
                                )
                            }
                        }
                        }
                    }
                }


                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemDetailLink(label: String, value: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium)
        }
        SkinIcon(IconKey.KeyboardArrowRight, modifier = Modifier.size(18.dp))
    }
}

@Composable
internal fun ItemOrderSummary(
    item: Item,
    uiState: ItemEditUiState,
    onNavigateToPriceManage: () -> Unit,
    onNavigateToItem: (Long) -> Unit,
    onNavigateToParentPriceManage: (Long) -> Unit = onNavigateToItem,
    onNavigateToRecordPayment: (Long) -> Unit = {}
) {
    val showMoney = com.lolita.app.ui.screen.price.pricingMoneyVisible()
    val skin = LolitaSkin.current
    val currentOrder = uiState.pricesWithPayments.singleOrNull()
    val sharedParentId = item.parentItemId.takeIf { item.includedInParentPrice }
    val orderStatus = currentOrder?.binding?.purchaseRecordStatus ?: currentOrder?.price?.purchaseRecordStatus
    val hasUnknownPaymentDates = currentOrder?.payments?.any { it.isPaid && it.paidDate == null } == true
    // The Room projection is authoritative, including inherited parent data. The fallback also
    // supports an isolated summary before the full detail subscription supplies its projection.
    val fallbackNeedsReview = when {
        sharedParentId != null -> item.status == ItemStatus.PENDING_REVIEW
        currentOrder != null -> item.status == ItemStatus.PENDING_REVIEW ||
            orderStatus != PurchaseRecordStatus.TRACKED || hasUnknownPaymentDates
        else -> item.status != ItemStatus.WISHED
    }
    val projectedReview = uiState.purchaseReviews.firstOrNull { it.item.id == item.id }
    val purchaseReview = if (uiState.purchaseReviewsLoaded) projectedReview else {
        projectedReview ?: if (fallbackNeedsReview) ItemPurchaseReview(item, sharedParentId ?: item.id,
            currentOrder?.price?.id, orderStatus, hasUnknownPaymentDates) else null
    }

    LolitaCard(
        modifier = Modifier.fillMaxWidth(),
        variant = CardVariant.COMPACT,
        onClick = {
            if (sharedParentId != null) onNavigateToItem(sharedParentId)
            else onNavigateToPriceManage()
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(skin.spacingSmall)) {
            val stackHeader=LocalConfiguration.current.fontScale>=1.5f || LocalConfiguration.current.screenWidthDp<360
            val summaryAction: @Composable () -> Unit = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (sharedParentId != null) "查看主件" else if (currentOrder == null && uiState.legacyPriceCount == 0) "设置价格" else "查看",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(skin.spacingSmall))
                    SkinIcon(IconKey.ArrowForward, modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary)
                }
            }
            SectionHeader(title="价格与付款",action=if(stackHeader)null else summaryAction)
            if(stackHeader)summaryAction()
            when {
                item.includedInParentPrice -> Text(
                    "已随主件计价",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                currentOrder != null -> {
                    val paidAmount = OrderAccounting.sum(currentOrder.payments.filter { it.isPaid }.map { it.amount })
                    val remainingAmount = OrderAccounting.remaining(currentOrder.price.totalPrice, paidAmount)
                    if (showMoney) Text("¥${String.format("%.2f", currentOrder.price.totalPrice)}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary)
                    if (orderStatus == PurchaseRecordStatus.TRACKED) {
                        val paymentStatus = when {
                            remainingAmount <= 0.005 -> "已结清"
                            item.status == ItemStatus.PENDING_BALANCE -> "待补尾款"
                            else -> "待付款"
                        }
                        Text(paymentStatus, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (orderStatus != PurchaseRecordStatus.TRACKED) {
                        Text(
                            if (orderStatus == PurchaseRecordStatus.HISTORICAL_OWNED)
                                "历史已购，付款记录未补全" else "历史付款资料待核对",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (showMoney && paidAmount > 0) Text("已录实付 ¥${String.format("%.2f", paidAmount)}",
                            style = MaterialTheme.typography.bodySmall)
                    } else if (showMoney) FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(skin.spacingLarge),
                        verticalArrangement = Arrangement.spacedBy(skin.spacingSmall)
                    ) {
                        Text("实付 ¥${String.format("%.2f", paidAmount)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("待付 ¥${String.format("%.2f", remainingAmount)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (remainingAmount > 0) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                currentOrder == null && uiState.referencePrice != null -> {
                    Text("独立参考价 · 不计入待付", style = MaterialTheme.typography.bodySmall)
                    if (showMoney) Text(com.lolita.app.ui.screen.price.formatPriceAmount(uiState.referencePrice!!.amount), style = MaterialTheme.typography.titleLarge.numericReading)
                }
                else -> Text(
                    if (uiState.legacyPriceCount > 0) "历史价格待核对" else if (uiState.cancelledOrderCount > 0) "原订单已取消，可记参考价或重新购买" else "尚未记录参考价或订单",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (uiState.cancelledOrderCount > 0) Text("${uiState.cancelledOrderCount} 笔已取消订单及退款记录保留", style = MaterialTheme.typography.bodySmall)
            if (showMoney && currentOrder != null && currentOrder.refunds.any { it.voidedAt == null }) {
                val refunded = OrderAccounting.sum(currentOrder.refunds.filter { it.voidedAt == null }.map { it.amount })
                val paid = OrderAccounting.sum(currentOrder.payments.filter { it.isPaid }.map { it.amount })
                Text("已退回 ${com.lolita.app.ui.screen.price.formatPriceAmount(refunded)} · 净支出 ${com.lolita.app.ui.screen.price.formatPriceAmount((OrderAccounting.cents(paid) - OrderAccounting.cents(refunded)) / 100.0)}", style = MaterialTheme.typography.bodySmall)
            }
            if (uiState.legacyPriceCount > 0) Text("另有 ${uiState.legacyPriceCount} 笔历史订单，可在账本查看。", style = MaterialTheme.typography.bodySmall)
            currentOrder?.takeIf { showMoney }?.let { order ->
                com.lolita.app.ui.screen.common.ExpandableInfo("订单明细") {
                    Text("订单总价（含邮费） ¥${String.format("%.2f", order.price.totalPrice)}", style = MaterialTheme.typography.bodyMedium)
                    Text("付款形式：${when (order.price.type) { PriceType.FULL -> "全款"; PriceType.DEPOSIT_BALANCE -> "定金尾款"; PriceType.MULTI_STAGE -> "多段付款" }}", style = MaterialTheme.typography.bodySmall)
                    Text("邮费 ¥${String.format("%.2f", order.price.shipping)}", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (currentOrder != null && orderStatus == PurchaseRecordStatus.TRACKED &&
                OrderAccounting.remaining(currentOrder.price.totalPrice, OrderAccounting.sum(currentOrder.payments.filter { it.isPaid }.map { it.amount })) > 0.005) {
                if (!showMoney) Text("记付款时将显示金额。", style = MaterialTheme.typography.bodySmall)
                Button(onClick = { onNavigateToRecordPayment(currentOrder.price.id) }, modifier = Modifier.fillMaxWidth().testTag("itemRecordPayment")) {
                    Text(if (sharedParentId == null) "记一笔付款" else "为主件记一笔付款")
                }
            }
            if (purchaseReview != null) {
                if (currentOrder == null && uiState.legacyPriceCount > 0 && sharedParentId == null) Text(
                    "先选择一笔历史订单，再核对购买资料。",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text((if (sharedParentId != null) "共用价格的小物随主件补全资料。" else "") + purchaseReview.reasonText,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(
                    onClick = {
                        if (sharedParentId != null) onNavigateToParentPriceManage(sharedParentId)
                        else onNavigateToPriceManage()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("reviewPurchaseStatusButton")
                ) { Text(if (sharedParentId != null) "核对主件购买资料" else "核对购买资料") }
            }
        }
    }
}

/**
 * Status Badge Component
 */
@Composable
private fun StatusBadge(status: ItemStatus) {
    Surface(
        color = when (status) {
            ItemStatus.OWNED -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f)
            ItemStatus.WISHED -> MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
            ItemStatus.PENDING_BALANCE -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f)
            ItemStatus.PENDING_PAYMENT -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f)
            ItemStatus.PENDING_REVIEW -> MaterialTheme.colorScheme.surfaceVariant
        },
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = when (status) {
                ItemStatus.OWNED -> "已拥有"
                ItemStatus.WISHED -> "心愿"
                ItemStatus.PENDING_BALANCE -> "待补尾款"
                ItemStatus.PENDING_PAYMENT -> "待付款"
                ItemStatus.PENDING_REVIEW -> "待核对"
            },
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * Priority Badge Component
 */
@Composable
private fun PriorityBadge(priority: ItemPriority) {
    val priorityColor = when (priority) {
        ItemPriority.HIGH -> MaterialTheme.colorScheme.primary
        ItemPriority.MEDIUM -> MaterialTheme.colorScheme.tertiary
        ItemPriority.LOW -> MaterialTheme.colorScheme.secondary
    }
    Surface(
        color = priorityColor.copy(alpha = 0.3f),
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = when (priority) {
                ItemPriority.HIGH -> "高优先级"
                ItemPriority.MEDIUM -> "中优先级"
                ItemPriority.LOW -> "低优先级"
            },
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * Detail Row Component
 */
@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(6.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            ) {}
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorChipsRow(label: String, colors: List<String>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.width(80.dp)
        ) {
            Surface(
                modifier = Modifier.size(6.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            ) {}
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            colors.forEach { colorName ->
                val hex = findColorHex(colorName)
                val chipColor = if (hex != null) Color(hex) else Color.Gray
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(chipColor)
                        )
                        Text(
                            text = colorName,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

/**
 * Format timestamp to readable date
 */
private fun formatDate(timestamp: Long): String {
    val javaDate = java.util.Date(timestamp)
    val format = java.text.SimpleDateFormat("yyyy年MM月dd日 HH:mm", java.util.Locale.getDefault())
    return format.format(javaDate)
}

@Composable
private fun SizeChartGallery(images: List<String>) {
    var preview by remember { mutableStateOf<Int?>(null) }
    Text("共 ${images.size} 张", style = MaterialTheme.typography.bodySmall)
    ImageGalleryPager(imageUrls = images, onImageClick = { preview = it },
        modifier = Modifier.fillMaxWidth().height(240.dp), contentDescription = "尺码表",
        contentScale = ContentScale.Fit)
    preview?.let { page -> FullScreenImageViewer(images, page) { preview = null } }
}

@Composable
internal fun MannequinDetailEntry(item: Item, category: com.lolita.app.data.local.entity.Category?, onNavigate: (Long) -> Unit) {
    val subject = mannequinSubject(category, confirmedSemantics = true)
    if (subject?.presentation != MannequinPresentation.WIG_HEAD || item.productReferenceImages.isEmpty()) return
    val skin = LolitaSkin.current
    OutlinedButton(onClick = { onNavigate(item.id) }, modifier = Modifier.fillMaxWidth()) {
        SkinIcon(IconKey.Outfit, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(skin.spacingMedium))
        Text("生成假发头模图")
    }
}

@Composable
internal fun ItemDisplaySection(item: Item, category: com.lolita.app.data.local.entity.Category?,
    material: com.lolita.app.data.local.entity.ItemTryOnMaterial?, onGenerate: (Long) -> Unit, onView: (Long) -> Unit) {
    if (category?.categorySemantic?.supportsMaterialPreparation != true || !item.status.supportsVirtualTryOn) return
    LolitaSection(title = "展示图") { row {
        material?.let {
            com.lolita.app.ui.screen.material.MaterialPhoto(it.imagePath, "查看已确认展示图", onClick = { onView(item.id) }, height = 150, checker = true)
            Text("AI 生成 · 已确认", style = MaterialTheme.typography.bodySmall)
        } ?: Text("按类型生成人台或主视图，核对后保存到相册，可作封面或用于试衣。", style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = { onGenerate(item.id) }, modifier = Modifier.fillMaxWidth()) { Text("生成展示图") }
    } }
}
