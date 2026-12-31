package com.leandromeda.rumo.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.leandromeda.rumo.R
import com.leandromeda.rumo.domain.logic.ExpenseDayGrouper
import com.leandromeda.rumo.domain.logic.FuelCostCalculator
import com.leandromeda.rumo.domain.logic.PixKeyHelper
import com.leandromeda.rumo.domain.logic.TripReportBuilder
import com.leandromeda.rumo.domain.model.Expense
import com.leandromeda.rumo.domain.model.ExpenseCategory
import com.leandromeda.rumo.domain.model.ExpensePayer
import com.leandromeda.rumo.domain.model.ExpensePermissions
import com.leandromeda.rumo.domain.model.ExpenseVisibility
import com.leandromeda.rumo.domain.model.Participant
import com.leandromeda.rumo.domain.model.SettlementRecord
import com.leandromeda.rumo.domain.model.SettlementTransfer
import com.leandromeda.rumo.domain.model.TripRoute
import com.leandromeda.rumo.pdf.TripPdfGenerator
import com.leandromeda.rumo.route.TripRouteClient
import kotlinx.coroutines.launch
import com.leandromeda.rumo.ui.components.ConfirmFullSettlementDialog
import com.leandromeda.rumo.ui.components.Formatters
import com.leandromeda.rumo.ui.components.MinimalCard
import com.leandromeda.rumo.ui.components.ParticipantAvatar
import com.leandromeda.rumo.ui.components.ParticipantPaidVsShareBar
import com.leandromeda.rumo.ui.components.RecordSettlementDialog
import com.leandromeda.rumo.ui.components.TripRouteSection
import com.leandromeda.rumo.ui.components.TripVisualInsightsCard
import com.leandromeda.rumo.ui.components.VisibilityBadge
import com.leandromeda.rumo.ui.components.icon
import com.leandromeda.rumo.ui.components.rotatingSavedBorder
import com.leandromeda.rumo.ui.components.tintColor
import com.leandromeda.rumo.ui.theme.LocalRumoDarkTheme
import com.leandromeda.rumo.ui.theme.NegativeDark
import com.leandromeda.rumo.ui.theme.NegativeLight
import com.leandromeda.rumo.ui.theme.PositiveDark
import com.leandromeda.rumo.ui.theme.PositiveLight
import com.leandromeda.rumo.ui.viewmodel.SavedExpenseHighlight
import com.leandromeda.rumo.ui.viewmodel.TripDetailState

private enum class ExpenseFilter(val label: String) {
    ALL("Todos"),
    SHARED("Compartilhados"),
    PRIVATE("Particulares")
}

private sealed interface ExpenseListRow {
    val key: String

    data class DayHeader(
        override val key: String,
        val label: String,
        val count: Int,
        val totalCents: Long
    ) : ExpenseListRow

    data class ExpenseItem(
        val expense: Expense
    ) : ExpenseListRow {
        override val key: String get() = expense.id
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripDetailScreen(
    state: TripDetailState,
    savedExpenseHighlight: SavedExpenseHighlight?,
    onClearSavedHighlight: (Long) -> Unit,
    onBack: () -> Unit,
    onOpenSyncHub: () -> Unit,
    onDeleteTrip: () -> Unit,
    onAddExpenseClick: () -> Unit,
    onEditExpenseClick: (String) -> Unit,
    onAddParticipant: (String) -> Unit,
    onRemoveParticipant: (String) -> Unit,
    onSetCurrentUser: (String) -> Unit,
    localDeviceId: String = "",
    onRecordSettlement: (fromId: String, toId: String, amountCents: Long, note: String) -> Unit = { _, _, _, _ -> },
    onRecordFullSettlement: (transfers: List<SettlementTransfer>, note: String) -> Unit = { _, _ -> },
    onDeleteSettlement: (settlementId: String) -> Unit = {},
    canEditTrip: Boolean = false,
    onEditTripDetails: (name: String, destination: String, currency: String) -> Unit = { _, _, _ -> },
    onSaveRoute: (TripRoute) -> Unit = {},
    forcedTab: Int? = null
) {
    val trip = state.trip ?: return
    val context = LocalContext.current
    val darkTheme = LocalRumoDarkTheme.current
    val positiveColor = if (darkTheme) PositiveDark else PositiveLight
    val negativeColor = if (darkTheme) NegativeDark else NegativeLight
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(forcedTab ?: 0) }
    LaunchedEffect(forcedTab) {
        if (forcedTab != null) {
            selectedTab = forcedTab
        }
    }
    var expenseFilter by remember { mutableStateOf(ExpenseFilter.ALL) }
    var showMenu by remember { mutableStateOf(false) }
    var showEditTripDialog by remember { mutableStateOf(false) }
    var showDeleteTripDialog by remember { mutableStateOf(false) }
    var showExportPdfDialog by remember { mutableStateOf(false) }
    var includePrivateInPdf by remember { mutableStateOf(false) }
    var isExportingPdf by remember { mutableStateOf(false) }
    var pdfExportError by remember { mutableStateOf<String?>(null) }
    var pendingSettlementPreset by remember { mutableStateOf<SettlementTransfer?>(null) }
    var showCustomSettlementDialog by remember { mutableStateOf(false) }
    var showFullSettlementDialog by remember { mutableStateOf(false) }
    var settlementToDelete by remember { mutableStateOf<SettlementRecord?>(null) }

    val participantById = remember(state.participants) {
        state.participants.associateBy { it.id }
    }

    val tripDateRange = remember(state.expenses) {
        ExpenseDayGrouper.computeTripDateRange(state.expenses)
    }

    val filteredExpenses = remember(state.expenses, expenseFilter) {
        when (expenseFilter) {
            ExpenseFilter.ALL -> state.expenses
            ExpenseFilter.SHARED -> state.expenses.filter { it.visibility == ExpenseVisibility.SHARED }
            ExpenseFilter.PRIVATE -> state.expenses.filter { it.visibility == ExpenseVisibility.PRIVATE }
        }
    }

    fun buildRows(expenses: List<Expense>): List<ExpenseListRow> {
        return ExpenseDayGrouper.groupByDay(expenses).flatMap { group ->
            buildList {
                add(
                    ExpenseListRow.DayHeader(
                        key = "day_${group.date}",
                        label = group.label,
                        count = group.expenses.size,
                        totalCents = group.totalCents
                    )
                )
                group.expenses.forEach { add(ExpenseListRow.ExpenseItem(it)) }
            }
        }
    }

    val expenseRows = remember(filteredExpenses) {
        buildRows(filteredExpenses)
    }

    LaunchedEffect(savedExpenseHighlight?.token, state.expenses) {
        val highlight = savedExpenseHighlight ?: return@LaunchedEffect
        val targetExpense = state.expenses.firstOrNull { it.id == highlight.expenseId } ?: return@LaunchedEffect
        selectedTab = 0
        val hiddenByFilter = (expenseFilter == ExpenseFilter.SHARED && targetExpense.visibility == ExpenseVisibility.PRIVATE) ||
            (expenseFilter == ExpenseFilter.PRIVATE && targetExpense.visibility == ExpenseVisibility.SHARED)
        if (hiddenByFilter) {
            expenseFilter = ExpenseFilter.ALL
        }
        val rowsAfterFilter = buildRows(
            expenses = if (hiddenByFilter) state.expenses else filteredExpenses
        )
        val rowIdx = rowsAfterFilter.indexOfFirst {
            it is ExpenseListRow.ExpenseItem && it.expense.id == highlight.expenseId
        }
        if (rowIdx >= 0) {
            // Keep Hero card + visual insights visible for top-most items; scroll down for older edited items
            val isTopItem = rowIdx <= 1
            val targetIndex = if (isTopItem) 0 else rowIdx + 4
            listState.animateScrollToItem(index = targetIndex)
        }
    }

    fun copyPixKey(pixKey: String, ownerName: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Chave PIX", pixKey))
        Toast.makeText(context, "Chave PIX de $ownerName copiada!", Toast.LENGTH_SHORT).show()
    }

    fun shareSummaryText() {
        val sb = StringBuilder()
        sb.appendLine("Resumo da viagem: ${trip.name}")
        if (trip.destination.isNotBlank()) sb.appendLine("Destino: ${trip.destination}")
        if (tripDateRange != null) {
            val daysText = "${tripDateRange.totalDays} ${if (tripDateRange.totalDays == 1) "dia" else "dias"}"
            sb.appendLine("Período: ${tripDateRange.label} ($daysText)")
        }
        if (trip.route.hasCompleteRoute) {
            val originName = trip.route.origin!!.name
            val destName = trip.route.destination!!.name
            val stopsPart = if (trip.route.outboundStops.isNotEmpty()) {
                " → ${trip.route.outboundStops.joinToString(" → ") { it.name }}"
            } else ""
            val distPart = trip.route.totalDistanceMeters?.let { " (${TripRouteClient.formatDistance(it)})" }.orEmpty()
            sb.appendLine("Roteiro: $originName$stopsPart → $destName$distPart")
        }
        sb.appendLine("Código Rumo: ${trip.syncCode}")
        sb.appendLine()
        sb.appendLine("Total compartilhado: ${Formatters.currency(state.summary.sharedTotalCents, trip.currencyCode)}")
        if (state.summary.settlements.isEmpty()) {
            sb.appendLine("Acerto: Tudo quitado!")
        } else {
            sb.appendLine()
            sb.appendLine("Acerto de contas:")
            state.summary.settlements.forEach { t ->
                val pixSuffix = if (t.to.pixKey.isNotBlank()) " · PIX: ${t.to.pixKey}" else ""
                sb.appendLine("- ${t.from.name} -> ${t.to.name}: ${Formatters.currency(t.amountCents, trip.currencyCode)}$pixSuffix")
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, sb.toString().trim())
        }
        context.startActivity(Intent.createChooser(intent, "Compartilhar resumo"))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = trip.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = listOfNotNull(
                            trip.destination.takeIf { it.isNotBlank() },
                            "${state.participants.size} ${if (state.participants.size == 1) "pessoa" else "pessoas"}"
                        ).joinToString(" · ")
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    if (canEditTrip) {
                        IconButton(onClick = { showEditTripDialog = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Editar viagem"
                            )
                        }
                    }
                    IconButton(onClick = onOpenSyncHub) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = "Sincronizar",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Mais opções")
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            if (canEditTrip) {
                                DropdownMenuItem(
                                    text = { Text("Editar viagem") },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        showEditTripDialog = true
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Compartilhar relatório (PDF)") },
                                leadingIcon = { Icon(Icons.Rounded.PictureAsPdf, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    pdfExportError = null
                                    showExportPdfDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Compartilhar resumo (texto)") },
                                leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    shareSummaryText()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Sincronizar (Internet / Bluetooth)") },
                                leadingIcon = { Icon(Icons.Rounded.Sync, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    onOpenSyncHub()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text("Excluir viagem", color = MaterialTheme.colorScheme.error)
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    showDeleteTripDialog = true
                                }
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedTab == 0) {
                ExtendedFloatingActionButton(
                    onClick = onAddExpenseClick,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(18.dp),
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text("Novo gasto") }
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero Financial Summary Card
            item {
                MinimalCard {
                    if (tripDateRange != null || trip.route.hasCompleteRoute) {
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (tripDateRange != null) {
                                val daysLabel = "${tripDateRange.totalDays} ${if (tripDateRange.totalDays == 1) "dia" else "dias"}"
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CalendarToday,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "${tripDateRange.label} · $daysLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            if (trip.route.hasCompleteRoute) {
                                val routeChipLabel = buildString {
                                    append(trip.route.origin!!.name.substringBefore(","))
                                    append(if (trip.route.isRoundTrip) " ⇄ " else " → ")
                                    append(trip.route.destination!!.name.substringBefore(","))
                                    trip.route.totalDistanceMeters?.let { dist ->
                                        append(" · ")
                                        append(TripRouteClient.formatDistance(dist))
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                                        .clickable { selectedTab = 2 }
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Route,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = routeChipLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    Text(
                        text = "Total compartilhado",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = Formatters.currency(state.summary.sharedTotalCents, trip.currencyCode),
                        style = MaterialTheme.typography.displaySmall,
                        maxLines = 1,
                        softWrap = false
                    )

                    val net = state.summary.myNetBalanceCents
                    val netLabel = when {
                        net > 0L -> "Você recebe ${Formatters.currency(net, trip.currencyCode)}"
                        net < 0L -> "Você deve ${Formatters.currency(-net, trip.currencyCode)}"
                        else -> "Contas equilibradas"
                    }
                    val netColor = when {
                        net > 0L -> positiveColor
                        net < 0L -> negativeColor
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(netColor.copy(alpha = 0.13f))
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = netLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = netColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Spacer(modifier = Modifier.height(14.dp))

                    // Two spacious stat tiles instead of 3 cramped columns
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "Minha cota",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = Formatters.currency(state.summary.mySharedQuotaCents, trip.currencyCode),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "Particulares",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = Formatters.currency(state.summary.privateTotalCents, trip.currencyCode),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Meu custo total",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = Formatters.currency(state.summary.myTotalTripCostCents, trip.currencyCode),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Tab Switcher
            item {
                val tabs = listOf("Gastos", "Acerto", "Rota", "Pessoas")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    tabs.forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                            icon = {}
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    // Expense Filter Pills (expenses are permanently grouped by day below)
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ExpenseFilter.entries.forEach { filter ->
                                FilterChip(
                                    selected = expenseFilter == filter,
                                    onClick = { expenseFilter = filter },
                                    label = { Text(filter.label) }
                                )
                            }
                        }
                    }

                    if (filteredExpenses.isNotEmpty()) {
                        item(key = "visual_insights") {
                            TripVisualInsightsCard(
                                expenses = filteredExpenses,
                                currencyCode = trip.currencyCode
                            )
                        }
                    }

                    if (expenseRows.isEmpty()) {
                        item {
                            MinimalCard {
                                Text(
                                    text = "Nenhum gasto registrado",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Toque em \"+ Novo gasto\" para adicionar um gasto compartilhado (padrão) ou particular.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(expenseRows, key = { it.key }) { row ->
                            when (row) {
                                is ExpenseListRow.DayHeader -> {
                                    DayGroupHeaderRow(
                                        label = row.label,
                                        count = row.count,
                                        totalFormatted = Formatters.currency(row.totalCents, trip.currencyCode)
                                    )
                                }

                                is ExpenseListRow.ExpenseItem -> {
                                    val expense = row.expense
                                    val token = savedExpenseHighlight
                                        ?.takeIf { it.expenseId == expense.id }
                                        ?.token
                                    val activeSplitCount = expense.splitParticipantIds
                                        .count { it in participantById }
                                        .takeIf { it > 0 }
                                        ?: state.participants.size.coerceAtLeast(1)
                                    ExpenseRowCard(
                                        expense = expense,
                                        currencyCode = trip.currencyCode,
                                        payerName = participantById[expense.paidByParticipantId]?.name ?: "—",
                                        activeSplitCount = activeSplitCount,
                                        highlightToken = token,
                                        onHighlightFinished = onClearSavedHighlight,
                                        onClick = {
                                            onEditExpenseClick(expense.id)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Settlement Tab
                    item {
                        MinimalCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Quem paga quem",
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(
                                        onClick = {
                                            pdfExportError = null
                                            showExportPdfDialog = true
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.PictureAsPdf,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "PDF",
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    TextButton(
                                        onClick = ::shareSummaryText,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Share,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Resumo",
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            if (state.summary.settlements.isEmpty()) {
                                Image(
                                    painter = painterResource(id = R.drawable.illus_settled_celebration),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(148.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircleOutline,
                                        contentDescription = null,
                                        tint = positiveColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "Todas as contas compartilhadas estão equilibradas.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    state.summary.settlements.forEach { transfer ->
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                                .padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                ParticipantAvatar(transfer.from.name, transfer.from.colorIndex, 30.dp)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = transfer.from.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                                    contentDescription = "paga para",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier
                                                        .padding(horizontal = 8.dp)
                                                        .size(16.dp)
                                                )
                                                ParticipantAvatar(transfer.to.name, transfer.to.colorIndex, 30.dp)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = transfer.to.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                            }
                                            if (transfer.to.pixKey.isNotBlank()) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                                                        .clickable { copyPixKey(transfer.to.pixKey, transfer.to.name) }
                                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "PIX (${PixKeyHelper.typeLabelPt(transfer.to.pixKey)})",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                        Text(
                                                            text = transfer.to.pixKey,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            fontWeight = FontWeight.Medium,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.ContentCopy,
                                                            contentDescription = "Copiar chave PIX",
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(15.dp)
                                                        )
                                                        Text(
                                                            text = "Copiar",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                }
                                            }
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column {
                                                    Text(
                                                        text = "Transferência sugerida",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = Formatters.currency(transfer.amountCents, trip.currencyCode),
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                                OutlinedButton(
                                                    onClick = { pendingSettlementPreset = transfer },
                                                    shape = RoundedCornerShape(12.dp),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Payments,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "Registrar PIX",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (state.summary.settlements.size >= 2) {
                                        Button(
                                            onClick = { showFullSettlementDialog = true },
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DoneAll,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Acerto total (${state.summary.settlements.size} transferências)",
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }

                            if (state.participants.size >= 2) {
                                Spacer(modifier = Modifier.height(6.dp))
                                TextButton(
                                    onClick = { showCustomSettlementDialog = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Payments,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Registrar acerto avulso",
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    item {
                        val maxRefCents = remember(state.summary.participantBalances) {
                            state.summary.participantBalances.maxOfOrNull {
                                maxOf(it.paidCents, it.shareCents)
                            } ?: 1L
                        }
                        MinimalCard {
                            Text(
                                text = "Saldo por participante",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                state.summary.participantBalances.forEach { bal ->
                                    val netColor = when {
                                        bal.netCents > 0L -> positiveColor
                                        bal.netCents < 0L -> negativeColor
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            ParticipantAvatar(bal.participant.name, bal.participant.colorIndex, 34.dp)
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = if (bal.participant.isCurrentUser) {
                                                    "${bal.participant.name} (você)"
                                                } else bal.participant.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(
                                                text = Formatters.currency(bal.netCents, trip.currencyCode, showPlusSign = true),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = netColor,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                        if (bal.paidCents > 0L || bal.shareCents > 0L) {
                                            ParticipantPaidVsShareBar(
                                                balance = bal,
                                                maxReferenceCents = maxRefCents,
                                                paidBarColor = if (bal.netCents < 0L) {
                                                    negativeColor
                                                } else {
                                                    MaterialTheme.colorScheme.primary
                                                }
                                            )
                                        }
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Pagou em gastos",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = Formatters.currency(bal.paidCents, trip.currencyCode),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                horizontalAlignment = Alignment.End
                                            ) {
                                                Text(
                                                    text = "Cota na viagem",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = Formatters.currency(bal.shareCents, trip.currencyCode),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                        if (bal.settledOutCents > 0L || bal.settledInCents > 0L) {
                                            val parts = buildList {
                                                if (bal.settledOutCents > 0L) {
                                                    add("Enviou ${Formatters.currency(bal.settledOutCents, trip.currencyCode)} em acertos")
                                                }
                                                if (bal.settledInCents > 0L) {
                                                    add("Recebeu ${Formatters.currency(bal.settledInCents, trip.currencyCode)} em acertos")
                                                }
                                            }
                                            Text(
                                                text = parts.joinToString(" · "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (state.recordedSettlements.isNotEmpty()) {
                        item {
                            MinimalCard {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.History,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Text(
                                        text = "Histórico de acertos (${state.recordedSettlements.size})",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    state.recordedSettlements.forEach { record ->
                                        val fromName = participantById[record.fromParticipantId]?.name ?: "Participante"
                                        val toName = participantById[record.toParticipantId]?.name ?: "Participante"
                                        val canUndo = ExpensePermissions.canDeleteSettlement(record, trip, localDeviceId)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                                .padding(start = 12.dp, end = if (canUndo) 4.dp else 12.dp, top = 10.dp, bottom = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "$fromName → $toName",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val meta = listOfNotNull(
                                                    record.note.takeIf { it.isNotBlank() },
                                                    Formatters.dateTime(record.settledAt)
                                                ).joinToString(" · ")
                                                Text(
                                                    text = meta,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = Formatters.currency(record.amountCents, trip.currencyCode),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = positiveColor,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            if (canUndo) {
                                                IconButton(
                                                    onClick = { settlementToDelete = record },
                                                    modifier = Modifier.size(34.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DeleteOutline,
                                                        contentDescription = "Desfazer acerto",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp)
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

                2 -> {
                    // Route Tab (Partida, Cidades de passagem, Destino, Ida e Volta)
                    item {
                        TripRouteSection(
                            tripDestinationHint = trip.destination,
                            savedRoute = trip.route,
                            onSaveRoute = onSaveRoute
                        )
                    }
                }

                3 -> {
                    // Participants Tab
                    item {
                        ParticipantsSection(
                            participants = state.participants,
                            sharedExpenses = state.expenses.filter { it.visibility == ExpenseVisibility.SHARED },
                            recordedSettlements = state.recordedSettlements,
                            onAddParticipant = onAddParticipant,
                            onRemoveParticipant = onRemoveParticipant,
                            onSetCurrentUser = onSetCurrentUser,
                            onCopyPixKey = ::copyPixKey
                        )
                    }
                }
            }
        }
    }

    if (showEditTripDialog && canEditTrip) {
        EditTripDialog(
            initialName = trip.name,
            initialDestination = trip.destination,
            initialCurrency = trip.currencyCode,
            onDismiss = { showEditTripDialog = false },
            onSave = { name, destination, currency ->
                showEditTripDialog = false
                onEditTripDetails(name, destination, currency)
            }
        )
    }

    if (showDeleteTripDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteTripDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Excluir viagem?") },
            text = {
                Text("Isso remove \"${trip.name}\" e todos os gastos salvos neste aparelho.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteTripDialog = false
                        onDeleteTrip()
                    }
                ) {
                    Text("Excluir")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteTripDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    pendingSettlementPreset?.let { preset ->
        RecordSettlementDialog(
            currencyCode = trip.currencyCode,
            participants = state.participants,
            initialFromId = preset.from.id,
            initialToId = preset.to.id,
            initialAmountCents = preset.amountCents,
            onDismiss = { pendingSettlementPreset = null },
            onConfirm = { fromId, toId, cents, note ->
                pendingSettlementPreset = null
                onRecordSettlement(fromId, toId, cents, note)
            }
        )
    }

    if (showCustomSettlementDialog) {
        RecordSettlementDialog(
            currencyCode = trip.currencyCode,
            participants = state.participants,
            onDismiss = { showCustomSettlementDialog = false },
            onConfirm = { fromId, toId, cents, note ->
                showCustomSettlementDialog = false
                onRecordSettlement(fromId, toId, cents, note)
            }
        )
    }

    if (showFullSettlementDialog && state.summary.settlements.isNotEmpty()) {
        ConfirmFullSettlementDialog(
            currencyCode = trip.currencyCode,
            transfers = state.summary.settlements,
            onDismiss = { showFullSettlementDialog = false },
            onConfirm = { note ->
                val transfersToSettle = state.summary.settlements
                showFullSettlementDialog = false
                onRecordFullSettlement(transfersToSettle, note)
            }
        )
    }

    settlementToDelete?.let { record ->
        val fromName = participantById[record.fromParticipantId]?.name ?: "Participante"
        val toName = participantById[record.toParticipantId]?.name ?: "Participante"
        AlertDialog(
            onDismissRequest = { settlementToDelete = null },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Desfazer acerto?") },
            text = {
                Text(
                    "Deseja remover o acerto de ${Formatters.currency(record.amountCents, trip.currencyCode)} ($fromName → $toName)? O saldo voltará a ser recalculado automaticamente."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val id = record.id
                        settlementToDelete = null
                        onDeleteSettlement(id)
                    }
                ) {
                    Text("Remover")
                }
            },
            dismissButton = {
                TextButton(onClick = { settlementToDelete = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showExportPdfDialog) {
        val privateExpensesCount = remember(state.expenses) {
            state.expenses.count { it.visibility == ExpenseVisibility.PRIVATE }
        }
        AlertDialog(
            onDismissRequest = {
                if (!isExportingPdf) {
                    showExportPdfDialog = false
                }
            },
            shape = RoundedCornerShape(24.dp),
            icon = {
                Icon(
                    imageVector = Icons.Rounded.PictureAsPdf,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Relatório completo em PDF") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Gera um documento A4 offline com resumo financeiro, gráficos por categoria e por dia, roteiro, saldos, acertos e extrato completo com itens, combustível e links SEFAZ.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (privateExpensesCount > 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .clickable(enabled = !isExportingPdf) {
                                    includePrivateInPdf = !includePrivateInPdf
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Incluir gastos particulares ($privateExpensesCount)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Desativado por padrão para enviar ao grupo sem expor gastos pessoais.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = includePrivateInPdf,
                                onCheckedChange = { includePrivateInPdf = it },
                                enabled = !isExportingPdf
                            )
                        }
                    }
                    if (!pdfExportError.isNullOrBlank()) {
                        Text(
                            text = pdfExportError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isExportingPdf,
                    onClick = {
                        coroutineScope.launch {
                            isExportingPdf = true
                            pdfExportError = null
                            val report = TripReportBuilder.build(
                                trip = trip,
                                participants = state.participants,
                                expenses = state.expenses,
                                recordedSettlements = state.recordedSettlements,
                                includePrivate = includePrivateInPdf
                            )
                            val genResult = TripPdfGenerator.generatePdf(context, report)
                            isExportingPdf = false
                            genResult.fold(
                                onSuccess = { pdfFile ->
                                    val shareResult = TripPdfGenerator.sharePdf(
                                        context = context,
                                        pdfFile = pdfFile,
                                        tripName = trip.name
                                    )
                                    if (shareResult.isSuccess) {
                                        showExportPdfDialog = false
                                    } else {
                                        pdfExportError = shareResult.exceptionOrNull()?.message
                                            ?: "Não foi possível abrir o menu de compartilhamento."
                                    }
                                },
                                onFailure = { err ->
                                    pdfExportError = err.message ?: "Não foi possível gerar o PDF."
                                }
                            )
                        }
                    }
                ) {
                    if (isExportingPdf) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Gerando...")
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Gerar e compartilhar")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isExportingPdf,
                    onClick = { showExportPdfDialog = false }
                ) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun DayGroupHeaderRow(
    label: String,
    count: Int,
    totalFormatted: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "$count ${if (count == 1) "gasto" else "gastos"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = totalFormatted,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun ExpenseRowCard(
    expense: Expense,
    currencyCode: String,
    payerName: String,
    activeSplitCount: Int,
    highlightToken: Long?,
    onHighlightFinished: (Long) -> Unit,
    onClick: () -> Unit
) {
    val tint = expense.category.tintColor()
    val highlightAccent = MaterialTheme.colorScheme.primary
    MinimalCard(
        onClick = onClick,
        modifier = Modifier.rotatingSavedBorder(
            highlightToken = highlightToken,
            accentColor = highlightAccent,
            onAnimationFinished = onHighlightFinished
        )
    ) {
        // Row 1: Category Icon + Title + Crisp Non-Wrapping Amount
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = expense.category.icon(),
                    contentDescription = expense.category.labelPt,
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = expense.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (expense.title != expense.category.labelPt) {
                    Text(
                        text = expense.category.labelPt,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = Formatters.currency(expense.amountCents, currencyCode),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }

        if (expense.notes.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = expense.notes,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        val receiptUrl = expense.receiptUrl
        val fuelLog = expense.fuelLog
        val hasReceiptMeta = !expense.receiptImagePath.isNullOrBlank() || expense.receiptItems.isNotEmpty()
        if (hasReceiptMeta || !receiptUrl.isNullOrBlank() || fuelLog != null) {
            Spacer(modifier = Modifier.height(8.dp))
            val uriHandler = LocalUriHandler.current
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (fuelLog != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalGasStation,
                            contentDescription = null,
                            tint = ExpenseCategory.FUEL.tintColor(),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = FuelCostCalculator.formatCompactBadge(fuelLog),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (hasReceiptMeta) {
                    val receiptSummary = buildList {
                        if (!expense.receiptImagePath.isNullOrBlank()) add("Nota anexada")
                        if (expense.receiptItems.isNotEmpty()) {
                            val count = expense.receiptItems.size
                            add("$count ${if (count == 1) "item" else "itens"}")
                        }
                    }.joinToString(" · ")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = receiptSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!receiptUrl.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                            .clickable { runCatching { uriHandler.openUri(receiptUrl) } }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Nota SEFAZ",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
        Spacer(modifier = Modifier.height(9.dp))

        // Row 2: Full-width spacious footer (Visibility badge + Payer/Split + Date)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                VisibilityBadge(visibility = expense.visibility)
                Spacer(modifier = Modifier.width(8.dp))
                val isPaidByAll = expense.visibility == ExpenseVisibility.SHARED &&
                    ExpensePayer.isPaidByAllEqually(expense.paidByParticipantId)
                if (isPaidByAll) {
                    Icon(
                        imageVector = Icons.Rounded.DoneAll,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                val detail = when {
                    isPaidByAll -> {
                        val count = activeSplitCount.coerceAtLeast(2)
                        if (count == 2) "Ambos pagaram · Quitado" else "Todos pagaram ($count) · Quitado"
                    }
                    expense.visibility == ExpenseVisibility.SHARED -> {
                        val count = activeSplitCount.coerceAtLeast(1)
                        "$payerName · $count ${if (count == 1) "pessoa" else "pessoas"}"
                    }
                    else -> "Só neste aparelho"
                }
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isPaidByAll) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (isPaidByAll) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = Formatters.shortDate(expense.spentAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun ParticipantsSection(
    participants: List<Participant>,
    sharedExpenses: List<Expense>,
    recordedSettlements: List<SettlementRecord>,
    onAddParticipant: (String) -> Unit,
    onRemoveParticipant: (String) -> Unit,
    onSetCurrentUser: (String) -> Unit,
    onCopyPixKey: (pixKey: String, ownerName: String) -> Unit = { _, _ -> }
) {
    var newName by remember { mutableStateOf("") }
    var blockedRemoveParticipant by remember { mutableStateOf<Pair<Participant, Int>?>(null) }

    fun submit() {
        val clean = newName.trim()
        if (clean.isNotBlank()) {
            onAddParticipant(clean)
            newName = ""
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MinimalCard {
            Text(
                text = "Adicionar participante",
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text("Nome do amigo") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = ::submit,
                    enabled = newName.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(54.dp)
                ) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = "Adicionar")
                }
            }
        }

        MinimalCard {
            Text(
                text = "Participantes (${participants.size})",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Toque em \"Sou eu\" para definir qual participante representa você neste aparelho.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                participants.forEach { person ->
                    val linkedCount = sharedExpenses.count { exp ->
                        exp.paidByParticipantId == person.id || person.id in exp.splitParticipantIds
                    } + recordedSettlements.count { rec ->
                        rec.fromParticipantId == person.id || rec.toParticipantId == person.id
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            ParticipantAvatar(person.name, person.colorIndex, 36.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = person.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (person.isCurrentUser) {
                                    Text(
                                        text = "Você neste aparelho",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (person.pixKey.isNotBlank()) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { onCopyPixKey(person.pixKey, person.name) }
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "PIX: ${person.pixKey}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Copiar chave PIX",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!person.isCurrentUser) {
                                OutlinedButton(
                                    onClick = { onSetCurrentUser(person.id) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Sou eu", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            if (participants.size > 1) {
                                IconButton(
                                    onClick = {
                                        if (linkedCount > 0) {
                                            blockedRemoveParticipant = person to linkedCount
                                        } else {
                                            onRemoveParticipant(person.id)
                                        }
                                    }
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Remover",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    blockedRemoveParticipant?.let { (person, count) ->
        AlertDialog(
            onDismissRequest = { blockedRemoveParticipant = null },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Participante com registros") },
            text = {
                Text(
                    "${person.name} está vinculado a $count ${if (count == 1) "registro compartilhado" else "registros compartilhados"} (gastos ou acertos). " +
                        "Edite ou exclua esses registros antes de remover este participante para manter os cálculos corretos."
                )
            },
            confirmButton = {
                Button(onClick = { blockedRemoveParticipant = null }) {
                    Text("Entendi")
                }
            }
        )
    }
}
