package com.leandromeda.rumo.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.leandromeda.rumo.domain.model.Expense
import com.leandromeda.rumo.domain.model.ExpenseCategory
import com.leandromeda.rumo.domain.model.ExpenseVisibility
import com.leandromeda.rumo.domain.model.Participant
import com.leandromeda.rumo.ui.components.Formatters
import com.leandromeda.rumo.ui.components.MinimalCard
import com.leandromeda.rumo.ui.components.ParticipantAvatar
import com.leandromeda.rumo.ui.components.VisibilityBadge
import com.leandromeda.rumo.ui.components.icon
import com.leandromeda.rumo.ui.components.rotatingSavedBorder
import com.leandromeda.rumo.ui.components.tintColor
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
    onSetCurrentUser: (String) -> Unit
) {
    val trip = state.trip ?: return
    val context = LocalContext.current
    val darkTheme = isSystemInDarkTheme()
    val positiveColor = if (darkTheme) PositiveDark else PositiveLight
    val negativeColor = if (darkTheme) NegativeDark else NegativeLight
    val listState = rememberLazyListState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var expenseFilter by remember { mutableStateOf(ExpenseFilter.ALL) }
    var showMenu by remember { mutableStateOf(false) }
    var showDeleteTripDialog by remember { mutableStateOf(false) }

    val participantById = remember(state.participants) {
        state.participants.associateBy { it.id }
    }

    val filteredExpenses = remember(state.expenses, expenseFilter) {
        when (expenseFilter) {
            ExpenseFilter.ALL -> state.expenses
            ExpenseFilter.SHARED -> state.expenses.filter { it.visibility == ExpenseVisibility.SHARED }
            ExpenseFilter.PRIVATE -> state.expenses.filter { it.visibility == ExpenseVisibility.PRIVATE }
        }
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
        val listAfterFilter = if (hiddenByFilter) state.expenses else filteredExpenses
        val expenseIdx = listAfterFilter.indexOfFirst { it.id == highlight.expenseId }
        if (expenseIdx >= 0) {
            // Keep Hero card + summary visible for newly created top items; scroll down for older edited items
            val targetIndex = if (expenseIdx == 0) 0 else expenseIdx + 3
            listState.animateScrollToItem(index = targetIndex)
        }
    }

    fun shareSummaryText() {
        val sb = StringBuilder()
        sb.appendLine("Resumo da viagem: ${trip.name}")
        if (trip.destination.isNotBlank()) sb.appendLine("Destino: ${trip.destination}")
        sb.appendLine("Código Rumo: ${trip.syncCode}")
        sb.appendLine()
        sb.appendLine("Total compartilhado: ${Formatters.currency(state.summary.sharedTotalCents, trip.currencyCode)}")
        if (state.summary.settlements.isEmpty()) {
            sb.appendLine("Acerto: Tudo quitado!")
        } else {
            sb.appendLine()
            sb.appendLine("Acerto de contas:")
            state.summary.settlements.forEach { t ->
                sb.appendLine("- ${t.from.name} -> ${t.to.name}: ${Formatters.currency(t.amountCents, trip.currencyCode)}")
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
                            DropdownMenuItem(
                                text = { Text("Compartilhar resumo") },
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
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero Financial Summary Card
            item {
                MinimalCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column {
                            Text(
                                text = "Total compartilhado",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = Formatters.currency(state.summary.sharedTotalCents, trip.currencyCode),
                                style = MaterialTheme.typography.displaySmall
                            )
                        }

                        val net = state.summary.myNetBalanceCents
                        val netLabel = when {
                            net > 0L -> "Recebe ${Formatters.currency(net, trip.currencyCode)}"
                            net < 0L -> "Deve ${Formatters.currency(-net, trip.currencyCode)}"
                            else -> "Quitado"
                        }
                        val netColor = when {
                            net > 0L -> positiveColor
                            net < 0L -> negativeColor
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(netColor.copy(alpha = 0.12f))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = netLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = netColor
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Minha cota",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = Formatters.currency(state.summary.mySharedQuotaCents, trip.currencyCode),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Meus particulares",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = Formatters.currency(state.summary.privateTotalCents, trip.currencyCode),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Meu custo total",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = Formatters.currency(state.summary.myTotalTripCostCents, trip.currencyCode),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Tab Switcher
            item {
                val tabs = listOf("Gastos", "Acerto", "Pessoas")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    tabs.forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size)
                        ) {
                            Text(label)
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    // Expense Filter Pills
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExpenseFilter.entries.forEach { filter ->
                                FilterChip(
                                    selected = expenseFilter == filter,
                                    onClick = { expenseFilter = filter },
                                    label = { Text(filter.label) }
                                )
                            }
                        }
                    }

                    if (filteredExpenses.isEmpty()) {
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
                        items(filteredExpenses, key = { it.id }) { expense ->
                            val token = savedExpenseHighlight
                                ?.takeIf { it.expenseId == expense.id }
                                ?.token
                            ExpenseRowCard(
                                expense = expense,
                                currencyCode = trip.currencyCode,
                                payerName = participantById[expense.paidByParticipantId]?.name ?: "—",
                                highlightToken = token,
                                onHighlightFinished = onClearSavedHighlight,
                                onClick = {
                                    onEditExpenseClick(expense.id)
                                }
                            )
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
                                    style = MaterialTheme.typography.titleMedium
                                )
                                TextButton(onClick = ::shareSummaryText) {
                                    Icon(
                                        Icons.Rounded.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Enviar resumo")
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            if (state.summary.settlements.isEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(vertical = 8.dp)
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
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                ParticipantAvatar(transfer.from.name, transfer.from.colorIndex, 30.dp)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = transfer.from.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                                    contentDescription = "paga para",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier
                                                        .padding(horizontal = 6.dp)
                                                        .size(16.dp)
                                                )
                                                Text(
                                                    text = transfer.to.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = Formatters.currency(transfer.amountCents, trip.currencyCode),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        MinimalCard {
                            Text(
                                text = "Saldo por participante",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                state.summary.participantBalances.forEach { bal ->
                                    val netColor = when {
                                        bal.netCents > 0L -> positiveColor
                                        bal.netCents < 0L -> negativeColor
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            ParticipantAvatar(bal.participant.name, bal.participant.colorIndex, 34.dp)
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = if (bal.participant.isCurrentUser) {
                                                        "${bal.participant.name} (você)"
                                                    } else bal.participant.name,
                                                    style = MaterialTheme.typography.titleSmall
                                                )
                                                Text(
                                                    text = "Pagou ${Formatters.currency(bal.paidCents, trip.currencyCode)} · Cota ${Formatters.currency(bal.shareCents, trip.currencyCode)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Text(
                                            text = Formatters.currency(bal.netCents, trip.currencyCode, showPlusSign = true),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = netColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // Participants Tab
                    item {
                        ParticipantsSection(
                            participants = state.participants,
                            onAddParticipant = onAddParticipant,
                            onRemoveParticipant = onRemoveParticipant,
                            onSetCurrentUser = onSetCurrentUser
                        )
                    }
                }
            }
        }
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
}

@Composable
private fun ExpenseRowCard(
    expense: Expense,
    currencyCode: String,
    payerName: String,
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = expense.category.icon(),
                    contentDescription = expense.category.labelPt,
                    tint = tint,
                    modifier = Modifier.size(21.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = expense.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                val detail = if (expense.visibility == ExpenseVisibility.SHARED) {
                    val count = expense.splitParticipantIds.size.coerceAtLeast(1)
                    "Pago por $payerName · $count ${if (count == 1) "pessoa" else "pessoas"} · ${Formatters.shortDate(expense.spentAt)}"
                } else {
                    "Só neste aparelho · ${Formatters.shortDate(expense.spentAt)}"
                }
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                VisibilityBadge(visibility = expense.visibility)
            }

            Spacer(modifier = Modifier.width(10.dp))

            Text(
                text = Formatters.currency(expense.amountCents, currencyCode),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun ParticipantsSection(
    participants: List<Participant>,
    onAddParticipant: (String) -> Unit,
    onRemoveParticipant: (String) -> Unit,
    onSetCurrentUser: (String) -> Unit
) {
    var newName by remember { mutableStateOf("") }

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
                                    style = MaterialTheme.typography.titleSmall
                                )
                                if (person.isCurrentUser) {
                                    Text(
                                        text = "Você neste aparelho",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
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
                                IconButton(onClick = { onRemoveParticipant(person.id) }) {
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
}
