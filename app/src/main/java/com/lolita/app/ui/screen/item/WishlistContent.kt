package com.lolita.app.ui.screen.item

import com.lolita.app.ui.screen.common.uiErrorText

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import com.lolita.app.ui.theme.skin.animation.skinItemAppear
import com.lolita.app.ui.theme.skin.animation.ObserveSkinScroll
import com.lolita.app.ui.theme.skin.animation.rememberSkinFlingBehavior
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lolita.app.ui.screen.common.LolitaShimmerImage
import com.lolita.app.ui.screen.common.heroSharedElement
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lolita.app.data.local.entity.Item
import com.lolita.app.data.local.entity.ItemPriority
import com.lolita.app.data.local.entity.ItemStatus
import com.lolita.app.data.repository.ItemRepository
import com.lolita.app.ui.screen.common.LolitaCard
import com.lolita.app.ui.screen.common.ShimmerLine
import com.lolita.app.ui.screen.common.ShimmerRect
import com.lolita.app.ui.screen.common.SkinEmptyState
import com.lolita.app.ui.screen.common.SwipeToDeleteContainer
import com.valentinilk.shimmer.ShimmerBounds
import com.valentinilk.shimmer.rememberShimmer
import com.valentinilk.shimmer.shimmer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import androidx.lifecycle.viewModelScope
import com.lolita.app.ui.theme.skin.icon.IconKey
import com.lolita.app.ui.theme.skin.icon.SkinIcon

data class WishlistUiState(
    val allItems: List<Item> = emptyList(),
    val filteredItems: List<Item> = emptyList(),
    val searchQuery: String = "",
    val isLoading: Boolean = true
)

class WishlistViewModel(
    private val itemRepository: ItemRepository = com.lolita.app.di.AppModule.itemRepository()
) : ViewModel() {
    private val _uiState = MutableStateFlow(WishlistUiState())
    val uiState: StateFlow<WishlistUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            itemRepository.getWishlistByPriority().collect { items ->
                val query = _uiState.value.searchQuery
                _uiState.update {
                    it.copy(
                        allItems = items,
                        filteredItems = applySearch(items, query),
                        isLoading = false
                    )
                }
            }
        }
    }

    fun search(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(300)
            val items = _uiState.value.allItems
            _uiState.update { it.copy(filteredItems = applySearch(items, query)) }
        }
    }

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun clearError() { _errorMessage.value = null }

    fun deleteItem(item: Item) {
        viewModelScope.launch {
            try {
                itemRepository.deleteItem(item)
            } catch (e: Exception) {
                _errorMessage.value = uiErrorText(e, "删除失败")
            }
        }
    }

    private fun applySearch(items: List<Item>, query: String): List<Item> {
        if (query.isBlank()) return items
        return items.filter {
            it.name.contains(query, ignoreCase = true) ||
                it.description.contains(query, ignoreCase = true)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WishlistContent(
    onNavigateToDetail: (Long) -> Unit,
    onNavigateToEdit: (Long?) -> Unit,
    viewModel: WishlistViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val showMoney = com.lolita.app.ui.screen.price.pricingMoneyVisible()
    val deleteError by viewModel.errorMessage.collectAsState()
    var itemToDelete by remember { mutableStateOf<Item?>(null) }

    deleteError?.let { msg ->
        AlertDialog(
            onDismissRequest = { viewModel.clearError() },
            title = { Text("操作未完成") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { viewModel.clearError() }) { Text("确定") }
            }
        )
    }

    if (itemToDelete != null) {
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = { Text("确认删除") },
            text = { Text("确定要从心愿删除 \"${itemToDelete?.name}\" 吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        itemToDelete?.let { viewModel.deleteItem(it) }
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
                TextButton(onClick = { itemToDelete = null }) { Text("取消") }
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        if (uiState.allItems.isNotEmpty()) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = { viewModel.search(it) },
                placeholder = { Text("搜索心愿") },
                leadingIcon = { SkinIcon(IconKey.Search) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    cursorColor = MaterialTheme.colorScheme.primary
                )
            )
        }
        val listState = rememberLazyListState()
        ObserveSkinScroll(listState)
        if (uiState.isLoading) {
            val shimmer = rememberShimmer(ShimmerBounds.Window)
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(5) {
                    WishlistItemCardSkeleton(modifier = Modifier.shimmer(shimmer))
                }
            }
        } else if (uiState.allItems.isEmpty()) {
            SkinEmptyState(
                iconKey = IconKey.Wishlist,
                title = "心愿为空",
                subtitle = "添加心仪的服饰到心愿",
                modifier = Modifier.fillMaxSize()
            )
        } else if (uiState.filteredItems.isEmpty()) {
            SkinEmptyState(
                iconKey = IconKey.Search,
                title = "无搜索结果",
                subtitle = "试试其他关键词",
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val flingBehavior = rememberSkinFlingBehavior()
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
                flingBehavior = flingBehavior
            ) {
                itemsIndexed(uiState.filteredItems, key = { _, item -> item.id }) { index, item ->
                    SwipeToDeleteContainer(
                        onDelete = { itemToDelete = item }
                    ) {
                        WishlistItemCard(
                            item = item,
                            showMoney = showMoney,
                            onClick = { onNavigateToDetail(item.id) },
                            modifier = Modifier
                                .skinItemAppear(index)
                                .animateItem()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WishlistItemCard(
    item: Item,
    showMoney: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val referencePrice by remember(item.id) {
        com.lolita.app.di.AppModule.orderRepository().observeReferencePrice(item.id)
    }.collectAsState(initial = null)
    val borderColor = when (item.priority) {
        ItemPriority.HIGH -> MaterialTheme.colorScheme.primary
        ItemPriority.MEDIUM -> MaterialTheme.colorScheme.tertiary
        ItemPriority.LOW -> MaterialTheme.colorScheme.secondary
    }

    LolitaCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(borderColor)
            )

            // Thumbnail
            if (item.imageUrls.isNotEmpty()) {
                LolitaShimmerImage(
                    model = item.imageUrls.first(),
                    contentDescription = item.name,
                    modifier = Modifier
                        .size(72.dp)
                        .heroSharedElement("itemImage-${item.id}")
                        .clip(RoundedCornerShape(0.dp)),
                    contentScale = ContentScale.Crop,
                    placeholderInitial = item.name.firstOrNull()?.toString()
                )
            } else {
                Surface(
                    modifier = Modifier.size(72.dp),
                    color = borderColor.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(0.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        SkinIcon(
                            key = IconKey.Wishlist,
                            tint = borderColor,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        item.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        color = borderColor.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = when (item.priority) {
                                ItemPriority.HIGH -> "高"
                                ItemPriority.MEDIUM -> "中"
                                ItemPriority.LOW -> "低"
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = borderColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                referencePrice?.let { price ->
                    Text(if (showMoney) "参考 ${com.lolita.app.ui.screen.price.formatPriceAmount(price.amount)}" else "已记参考价",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                val summary = remember(item.description, showMoney) { wishlistNoteSummary(item.description, showMoney) }
                if (summary.isNotEmpty()) {
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

            }
        }
    }
}

private val wishlistLink = Regex("""https?://[^\s，。；、）】]+""", RegexOption.IGNORE_CASE)

private val wishlistExplicitAmount = Regex("""[¥￥]\s*\d|\d\s*元""")

internal fun wishlistNoteSummary(note: String, showMoney: Boolean): String = note.lineSequence()
    .map { wishlistLink.replace(it, "").trim(' ', '\t', '：', ':', '·') }
    .firstOrNull { it.isNotBlank() && (showMoney || !wishlistExplicitAmount.containsMatchIn(it)) }
    .orEmpty()

@Composable
private fun WishlistItemCardSkeleton(modifier: Modifier = Modifier) {
    LolitaCard(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            ShimmerRect(width = 4.dp, height = 72.dp, shape = RoundedCornerShape(0.dp))
            ShimmerRect(width = 72.dp, height = 72.dp, shape = RoundedCornerShape(0.dp))
            Column(
                modifier = Modifier.weight(1f).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ShimmerLine(widthFraction = 0.7f, height = 20.dp)
                ShimmerLine(widthFraction = 0.5f, height = 16.dp)
                ShimmerLine(widthFraction = 0.3f, height = 14.dp)
            }
        }
    }
}
