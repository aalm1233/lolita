package com.lolita.app.ui.screen.calendar

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import com.lolita.app.ui.theme.skin.animation.ObserveSkinScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items

import androidx.compose.material3.*
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lolita.app.data.local.entity.PaymentWithItemInfo
import com.lolita.app.data.local.entity.PriceType
import com.lolita.app.data.repository.ItemRepository
import com.lolita.app.data.repository.PaymentRepository
import com.lolita.app.data.repository.PriceRepository
import com.lolita.app.di.AppModule

import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId
import java.time.LocalDate
import java.text.SimpleDateFormat
import java.util.*
import com.lolita.app.ui.theme.LolitaSkin
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.lolita.app.ui.theme.skin.icon.IconKey
import com.lolita.app.ui.theme.skin.icon.SkinIcon
import com.lolita.app.ui.screen.common.GlassSurface
import com.lolita.app.ui.screen.common.LolitaShimmerImage
import com.lolita.app.ui.theme.shape.SquircleShape
import com.lolita.app.ui.component.FullScreenImageViewer
import com.lolita.app.data.file.ImageFileHelper
import com.lolita.app.data.preferences.AppPreferences

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

// --- ViewModel ---

data class MonthStats(
    val month: Int, // 0-based
    val paidTotal: Double = 0.0,
    val paidCount: Int = 0,
    val unpaidTotal: Double = 0.0,
    val unpaidCount: Int = 0,
    val overdueAmount: Double = 0.0
)

data class PaymentCalendarUiState(
    val currentYear: Int = Calendar.getInstance().get(Calendar.YEAR),
    val selectedMonth: Int? = null, // 0-based, null = no month selected
    val yearPayments: List<PaymentWithItemInfo> = emptyList(),
    val monthStatsMap: Map<Int, MonthStats> = emptyMap(),
    val yearPaidTotal: Double = 0.0,
    val yearPaidCount: Int = 0,
    val yearUnpaidTotal: Double = 0.0,
    val yearUnpaidCount: Int = 0,
    val yearOverdueAmount: Double = 0.0,
    val isLoading: Boolean = true,
    val observedAtMillis: Long = System.currentTimeMillis()
)

class PaymentCalendarViewModel(
    private val priceRepository: PriceRepository = AppModule.priceRepository(),
    private val paymentRepository: PaymentRepository = AppModule.paymentRepository(),
    private val itemRepository: ItemRepository = AppModule.itemRepository(),
    private val currentTimeMillis: () -> Long = System::currentTimeMillis,
    private val currentTimeZone: () -> TimeZone = TimeZone::getDefault
) : ViewModel() {

    private data class ClockSnapshot(val millis: Long, val zone: ZoneId)
    private fun clockSnapshot() = ClockSnapshot(currentTimeMillis(), currentTimeZone().toZoneId())
    private val clock = MutableStateFlow(clockSnapshot())
    private val selectedYear = MutableStateFlow(
        java.time.Instant.ofEpochMilli(clock.value.millis).atZone(clock.value.zone).year
    )
    private val _uiState = MutableStateFlow(PaymentCalendarUiState(
        currentYear = selectedYear.value, observedAtMillis = clock.value.millis
    ))
    val uiState: StateFlow<PaymentCalendarUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            // Only changing the selected year or local zone replaces the Room subscription.
            combine(selectedYear, clock.map { it.zone }.distinctUntilChanged()) { year, zone -> year to zone }
                .collectLatest { (year, zone) ->
                    val start = LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
                    val end = LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
                    priceRepository.getPaymentsWithItemInfoByDateRange(start, end)
                        .combine(clock) { payments, _ -> payments to currentTimeMillis() }
                        .collect { (payments, now) ->
                            val paid = payments.filter { it.isPaid }
                            val unpaid = payments.filter { !it.isPaid }
                            _uiState.update { state ->
                                state.copy(
                                    currentYear = year,
                                    yearPayments = payments,
                                    monthStatsMap = buildMonthStatsMap(payments, year, now, zone),
                                    yearPaidTotal = paid.sumOf { it.amount },
                                    yearPaidCount = paid.size,
                                    yearUnpaidTotal = unpaid.sumOf { it.amount },
                                    yearUnpaidCount = unpaid.size,
                                    yearOverdueAmount = unpaid.filter { it.dueDate < now }.sumOf { it.amount },
                                    observedAtMillis = now,
                                    isLoading = false
                                )
                            }
                        }
                }
        }
        viewModelScope.launch {
            // Wake at the next due boundary while resident, and poll at most once per minute otherwise.
            uiState.map { state ->
                state.yearPayments.filter { !it.isPaid && it.dueDate >= state.observedAtMillis }
                    .minOfOrNull { it.dueDate }
            }.distinctUntilChanged().collectLatest { nextDue ->
                while (isActive) {
                    delay(nextDue?.let { (it - currentTimeMillis() + 1).coerceIn(1L, 60_000L) } ?: 60_000L)
                    refreshTime()
                }
            }
        }
    }

    fun refreshTime() {
        clock.value = clockSnapshot()
    }

    private fun changeYear(offset: Int) {
        _uiState.update { it.copy(selectedMonth = null, isLoading = true) }
        selectedYear.value += offset
    }

    fun previousYear() = changeYear(-1)

    fun nextYear() = changeYear(1)

    fun selectMonth(month: Int) {
        val current = _uiState.value.selectedMonth
        _uiState.value = _uiState.value.copy(
            selectedMonth = if (current == month) null else month
        )
    }

    private fun buildMonthStatsMap(
        payments: List<PaymentWithItemInfo>,
        year: Int,
        now: Long,
        zone: ZoneId
    ): Map<Int, MonthStats> {
        val cal = Calendar.getInstance(TimeZone.getTimeZone(zone))
        val monthPayments = mutableMapOf<Int, MutableList<PaymentWithItemInfo>>()
        payments.forEach { p ->
            cal.timeInMillis = p.dueDate
            if (cal.get(Calendar.YEAR) == year) {
                val month = cal.get(Calendar.MONTH)
                monthPayments.getOrPut(month) { mutableListOf() }.add(p)
            }
        }
        return monthPayments.mapValues { (month, list) ->
            val paid = list.filter { it.isPaid }
            val unpaid = list.filter { !it.isPaid }
            MonthStats(
                month = month,
                paidTotal = paid.sumOf { it.amount },
                paidCount = paid.size,
                unpaidTotal = unpaid.sumOf { it.amount },
                unpaidCount = unpaid.size,
                overdueAmount = unpaid.filter { it.dueDate < now }.sumOf { it.amount }
            )
        }
    }
}

// --- UI ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentCalendarContent(
    viewModel: PaymentCalendarViewModel = viewModel(),
    modifier: Modifier = Modifier,
    onRecordPayment: (Long, Long?) -> Unit = { _, _ -> },
    onViewUndated: () -> Unit = {},
    onOpenAmountSettings: () -> Unit = {}
) {
    val showMoney = com.lolita.app.ui.screen.price.pricingMoneyVisible()
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(context, lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshTime()
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) { viewModel.refreshTime() }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        viewModel.refreshTime()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            context.unregisterReceiver(receiver)
        }
    }
    val scope = rememberCoroutineScope()
    val hazeState = rememberHazeState()

    val preferences = remember { AppPreferences(context) }
    val backgroundPath by preferences.paymentCalendarBackgroundPath.collectAsState(initial = null)
    val hasBackground = backgroundPath != null

    var showBottomSheet by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState()
    var showFullScreen by remember { mutableStateOf(false) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }

    // Gallery picker
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                val path = ImageFileHelper.copyToInternalStorage(context, it)
                backgroundPath?.let { old -> ImageFileHelper.deleteImage(old) }
                preferences.setPaymentCalendarBackgroundPath(path)
            }
        }
    }

    // Camera launcher
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            cameraUri?.let { uri ->
                scope.launch {
                    val path = ImageFileHelper.copyToInternalStorage(context, uri)
                    backgroundPath?.let { old -> ImageFileHelper.deleteImage(old) }
                    preferences.setPaymentCalendarBackgroundPath(path)
                }
            }
        }
    }

    // Camera permission launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                java.io.File(context.cacheDir, "camera_${System.currentTimeMillis()}.jpg")
            )
            cameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            Toast.makeText(context, "需要相机权限才能拍照", Toast.LENGTH_SHORT).show()
        }
    }

    Box(
        modifier = modifier.fillMaxSize()
    ) {
        // Layer 1: Background image
        if (hasBackground && backgroundPath != null) {
            LolitaShimmerImage(
                model = backgroundPath,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(state = hazeState),
                circularRevealEnabled = false
            )
        }

        // Layer 2: Content
        val listState = rememberLazyListState()
        ObserveSkinScroll(listState)
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        // requireUnconsumed = false lets us see events that
                        // LazyColumn's scrollable already consumed.
                        awaitFirstDown(requireUnconsumed = false)
                        val timedOut = withTimeoutOrNull(5000L) {
                            // Wait for all pointers to go up.
                            do {
                                val event = awaitPointerEvent()
                            } while (event.changes.any { it.pressed })
                        }
                        if (timedOut == null) {
                            showBottomSheet = true
                            // Consume remaining up events.
                            do {
                                val event = awaitPointerEvent()
                            } while (event.changes.any { it.pressed })
                        }
                    }
                },
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            item {
                YearHeader(
                    showMoney = showMoney,
                    year = uiState.currentYear,
                    yearPaidTotal = uiState.yearPaidTotal,
                    yearUnpaidTotal = uiState.yearUnpaidTotal,
                    yearOverdueAmount = uiState.yearOverdueAmount,
                    onPrevious = viewModel::previousYear,
                    onNext = viewModel::nextYear,
                    frosted = hasBackground,
                    hazeState = hazeState
                )
            }
            item {
                MonthCardGrid(
                    showMoney = showMoney,
                    monthStatsMap = uiState.monthStatsMap,
                    selectedMonth = uiState.selectedMonth,
                    currentYear = uiState.currentYear,
                    onMonthClick = viewModel::selectMonth,
                    frosted = hasBackground,
                    hazeState = hazeState
                )
            }

            item {
                Text("按实际付款日期统计已付，按应付日期统计待付。", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onViewUndated) { Text("查看日期待定金额与预算") }
                if (!showMoney) com.lolita.app.ui.screen.stats.HiddenAmountNotice(onOpenAmountSettings)
            }
            val selectedPayments = uiState.selectedMonth?.let { month ->
                getPaymentsForMonth(uiState.yearPayments, uiState.currentYear, month)
            } ?: emptyList()

            if (uiState.selectedMonth != null) {
                item {
                    Text(
                        "${uiState.selectedMonth!! + 1}月 付款记录",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (selectedPayments.isEmpty()) {
                    item {
                        GlassSurface(
                            glassTint = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth(),
                            shape = SquircleShape(16.dp),
                            hazeState = if (hasBackground) hazeState else null,
                            contentPadding = PaddingValues(12.dp)
                        ) {
                            Text(
                                "当月无付款记录",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(selectedPayments, key = { it.paymentId }) { payment ->
                        PaymentInfoCard(
                            payment = payment,
                            now = uiState.observedAtMillis,
                            showMoney = showMoney,
                            onMarkPaid = if (!payment.isPaid && payment.paymentId < 0) {{ onRecordPayment(payment.priceId, -payment.paymentId) }} else null,
                            frosted = hasBackground,
                            hazeState = hazeState
                        )
                    }
                }
            }
        }
    }

    // Bottom sheet
    if (showBottomSheet) {
        ModalBottomSheet(
            onDismissRequest = { showBottomSheet = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp)
            ) {
                BottomSheetOption(
                    text = "从相册选择",
                    icon = IconKey.Gallery,
                    onClick = {
                        showBottomSheet = false
                        galleryLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                )
                BottomSheetOption(
                    text = "拍照",
                    icon = IconKey.Camera,
                    onClick = {
                        showBottomSheet = false
                        val cameraPermission = Manifest.permission.CAMERA
                        if (ContextCompat.checkSelfPermission(
                                context, cameraPermission
                            ) == PackageManager.PERMISSION_GRANTED
                        ) {
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                java.io.File(context.cacheDir, "camera_${System.currentTimeMillis()}.jpg")
                            )
                            cameraUri = uri
                            cameraLauncher.launch(uri)
                        } else {
                            permissionLauncher.launch(cameraPermission)
                        }
                    }
                )
                if (hasBackground && backgroundPath != null) {
                    BottomSheetOption(
                        text = "查看大图",
                        icon = IconKey.OpenInNew,
                        onClick = {
                            showBottomSheet = false
                            showFullScreen = true
                        }
                    )
                    BottomSheetOption(
                        text = "恢复默认",
                        icon = IconKey.Delete,
                        onClick = {
                            showBottomSheet = false
                            scope.launch {
                                backgroundPath?.let { ImageFileHelper.deleteImage(it) }
                                preferences.setPaymentCalendarBackgroundPath(null)
                            }
                        }
                    )
                }
            }
        }
    }

    // Full screen viewer
    if (showFullScreen && backgroundPath != null) {
        FullScreenImageViewer(
            imageUrls = listOfNotNull(backgroundPath),
            onDismiss = { showFullScreen = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun YearHeader(
    year: Int,
    yearPaidTotal: Double,
    yearUnpaidTotal: Double,
    yearOverdueAmount: Double,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    frosted: Boolean = false,
    hazeState: HazeState? = null,
    showMoney: Boolean = true
) {
    val primaryColor = MaterialTheme.colorScheme.primary

    GlassSurface(
        glassTint = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth(),
        shape = SquircleShape(20.dp),
        hazeState = if (frosted) hazeState else null,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val skin = LolitaSkin.current
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrevious) {
                    SkinIcon(IconKey.KeyboardArrowLeft, Modifier.semantics { contentDescription = "上一年" })
                }
                Text("${year}年", style = MaterialTheme.typography.titleSmall,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f))
                IconButton(onClick = onNext) {
                    SkinIcon(IconKey.KeyboardArrowRight, Modifier.semantics { contentDescription = "下一年" })
                }
            }
            if (showMoney) FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(skin.spacingMedium, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(skin.spacingSmall)
            ) {
                Text("本年已付 ¥${formatAmount(yearPaidTotal)}", style = MaterialTheme.typography.labelMedium,
                    color = paidColor())
                Text("本年有日期待付 ¥${formatAmount(yearUnpaidTotal)}", style = MaterialTheme.typography.labelMedium,
                    color = primaryColor)
            }

            if (showMoney && yearOverdueAmount > 0) {
                Surface(
                    color = overdueColor().copy(alpha = 0.1f),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("⚠", fontSize = 10.sp)
                        Spacer(Modifier.width(2.dp))
                        Text(
                            "逾期 ¥${formatAmount(yearOverdueAmount)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = overdueColor(),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

private fun formatAmount(amount: Double): String {
    return "%,.2f".format(amount)
}

@Composable
private fun MonthCardGrid(
    monthStatsMap: Map<Int, MonthStats>,
    selectedMonth: Int?,
    currentYear: Int,
    onMonthClick: (Int) -> Unit,
    frosted: Boolean = false,
    hazeState: HazeState? = null,
    showMoney: Boolean = true
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(3) { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                repeat(4) { col ->
                    val month = row * 4 + col
                    MonthCard(
                        showMoney = showMoney,
                        month = month,
                        stats = monthStatsMap[month],
                        isSelected = month == selectedMonth,
                        frosted = frosted,
                        hazeState = hazeState,
                        modifier = Modifier.weight(1f),
                        onClick = { onMonthClick(month) }
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthCard(
    month: Int,
    stats: MonthStats?,
    isSelected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
    frosted: Boolean = false,
    hazeState: HazeState? = null,
    showMoney: Boolean = true
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val hasPayments = stats != null
    val hasOverdue = (stats?.overdueAmount ?: 0.0) > 0

    val bgColor by animateColorAsState(
        if (isSelected) primaryColor.copy(alpha = 0.15f)
        else Color.Transparent,
        animationSpec = tween(200), label = "monthBg"
    )

    // When selected, overlay the tint on top of the glass background
    val selectedOverlay = if (isSelected) {
        Modifier.background(bgColor, SquircleShape(12.dp))
    } else Modifier

    GlassSurface(
        glassTint = MaterialTheme.colorScheme.surface,
        onClick = onClick,
        modifier = modifier.height((48 * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)).dp).then(selectedOverlay),
        shape = SquircleShape(12.dp),
        hazeState = if (frosted) hazeState else null,
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
        elevation = 1.dp
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top,
            modifier = Modifier.fillMaxSize()
        ) {
            Text(
                "${month + 1}月",
                fontSize = 10.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (hasPayments) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            // Reserve consistent 2-line space for amounts so all cards
            // have the same layout regardless of data
            if (stats != null && !showMoney) {
                if (stats.paidCount > 0) Text("已付", fontSize = 9.sp, lineHeight = 10.sp, color = paidColor())
                if (stats.unpaidCount > 0) Text("待付", fontSize = 9.sp, lineHeight = 10.sp, color = primaryColor)
            }
            if (hasPayments && showMoney) {
                if (stats.paidTotal > 0) {
                    Text(
                        "已 ¥${formatCompactAmount(stats.paidTotal)}",
                        fontSize = 8.sp,
                        lineHeight = 9.sp,
                        color = paidColor(),
                        maxLines = 1
                    )
                }
                if (stats.unpaidTotal > 0) {
                    val unpaidColor = if (hasOverdue) overdueColor() else primaryColor
                    Text(
                        "待 ¥${formatCompactAmount(stats.unpaidTotal)}",
                        fontSize = 8.sp,
                        lineHeight = 9.sp,
                        color = unpaidColor,
                        maxLines = 1
                    )
                }
                if (hasOverdue && stats.overdueAmount > 0) {
                    Text(
                        "逾期",
                        fontSize = 7.sp,
                        lineHeight = 8.sp,
                        color = overdueColor(),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomSheetOption(
    text: String,
    icon: IconKey,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SkinIcon(icon, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

/**
 * Formats amounts over 9999 as "1.2万" for compact display in month cards.
 */
private fun formatCompactAmount(amount: Double): String {
    return if (amount >= 10000) {
        val wan = amount / 10000.0
        "%.1f万".format(wan)
    } else {
        "%.0f".format(amount)
    }
}

@Composable
private fun PaymentInfoCard(
    payment: PaymentWithItemInfo,
    now: Long,
    onMarkPaid: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    frosted: Boolean = false,
    hazeState: HazeState? = null,
    showMoney: Boolean = true
) {
    val typeLabel = when (payment.priceType) {
        PriceType.DEPOSIT_BALANCE -> "定金尾款"
        PriceType.FULL -> "全款"
        PriceType.MULTI_STAGE -> "多段付款"
    }
    val isOverdue = !payment.isPaid && payment.dueDate < now
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    GlassSurface(
        glassTint = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth(),
        shape = SquircleShape(16.dp),
        hazeState = if (frosted) hazeState else null,
        contentPadding = PaddingValues(12.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    payment.itemName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = if (payment.isPaid) paidColor().copy(alpha = 0.1f)
                    else if (isOverdue) overdueColor().copy(alpha = 0.1f)
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        if (payment.isPaid) "已付款" else if (isOverdue) "已逾期" else "待付款",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (payment.isPaid) paidColor()
                        else if (isOverdue) overdueColor()
                        else MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Column(Modifier.fillMaxWidth()) {
                Text(
                    typeLabel + (if (showMoney) " ¥${String.format("%.2f", payment.amount)}" else "") + "  ${if (payment.isPaid) "实付" else "应付"}: ${sdf.format(Date(payment.dueDate))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (onMarkPaid != null) {
                    TextButton(
                        onClick = onMarkPaid,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text("记付款", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

private fun getPaymentsForMonth(
    payments: List<PaymentWithItemInfo>,
    year: Int,
    month: Int
): List<PaymentWithItemInfo> {
    val cal = Calendar.getInstance()
    return payments.filter { p ->
        cal.timeInMillis = p.dueDate
        cal.get(Calendar.YEAR) == year && cal.get(Calendar.MONTH) == month
    }
}

@Composable
private fun paidColor(): Color = Color(0xFF4CAF50)

@Composable
private fun overdueColor(): Color = MaterialTheme.colorScheme.error
