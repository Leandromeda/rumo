package com.leandromeda.rumo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.leandromeda.rumo.domain.model.Expense
import com.leandromeda.rumo.domain.model.ExpenseCategory
import com.leandromeda.rumo.domain.model.ExpenseVisibility
import com.leandromeda.rumo.domain.model.Participant
import com.leandromeda.rumo.ui.components.Formatters
import com.leandromeda.rumo.ui.components.icon

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditExpenseSheet(
    currencyCode: String,
    participants: List<Participant>,
    editingExpense: Expense?,
    onDismiss: () -> Unit,
    onSave: (
        expenseId: String?,
        title: String,
        amountCents: Long,
        category: ExpenseCategory,
        visibility: ExpenseVisibility,
        paidById: String,
        splitIds: List<String>,
        notes: String,
        spentAt: Long
    ) -> Unit,
    onDelete: ((Expense) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val defaultSelf = participants.firstOrNull { it.isCurrentUser } ?: participants.firstOrNull()

    // Default visibility is ALWAYS SHARED (padrão) when adding a new expense
    var visibility by remember(editingExpense) {
        mutableStateOf(editingExpense?.visibility ?: ExpenseVisibility.SHARED)
    }
    var title by remember(editingExpense) {
        mutableStateOf(editingExpense?.title.orEmpty())
    }
    var amountText by remember(editingExpense) {
        mutableStateOf(editingExpense?.let { Formatters.centsToEditableString(it.amountCents) }.orEmpty())
    }
    var category by remember(editingExpense) {
        mutableStateOf(editingExpense?.category ?: ExpenseCategory.FOOD)
    }
    var paidById by remember(editingExpense, participants) {
        mutableStateOf(editingExpense?.paidByParticipantId ?: defaultSelf?.id.orEmpty())
    }
    val selectedSplitIds = remember(editingExpense, participants) {
        mutableStateListOf<String>().apply {
            val initial = editingExpense?.splitParticipantIds
                ?.filter { id -> participants.any { it.id == id } }
                ?.takeIf { it.isNotEmpty() }
                ?: participants.map { it.id }
            addAll(initial)
        }
    }
    var notes by remember(editingExpense) {
        mutableStateOf(editingExpense?.notes.orEmpty())
    }

    val parsedCents = Formatters.parseAmountToCents(amountText)
    val canSave = title.isNotBlank() && parsedCents != null && parsedCents > 0L &&
        (visibility == ExpenseVisibility.PRIVATE || (paidById.isNotBlank() && selectedSplitIds.isNotEmpty()))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (editingExpense == null) "Novo gasto" else "Editar gasto",
                    style = MaterialTheme.typography.headlineSmall
                )
                if (editingExpense != null && onDelete != null) {
                    IconButton(onClick = { onDelete(editingExpense) }) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Excluir gasto",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Segmented toggle: SHARED (default) vs PRIVATE
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = visibility == ExpenseVisibility.SHARED,
                    onClick = { visibility = ExpenseVisibility.SHARED },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                ) {
                    Text("Compartilhado")
                }
                SegmentedButton(
                    selected = visibility == ExpenseVisibility.PRIVATE,
                    onClick = { visibility = ExpenseVisibility.PRIVATE },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                ) {
                    Text("Particular")
                }
            }

            if (visibility == ExpenseVisibility.PRIVATE) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Monitoramento individual · Salvo apenas neste aparelho e nunca sincronizado.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { input ->
                    if (input.all { it.isDigit() || it == ',' || it == '.' }) {
                        amountText = input
                    }
                },
                label = { Text("Valor ($currencyCode)") },
                placeholder = { Text("0,00") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                textStyle = MaterialTheme.typography.headlineSmall,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Descrição") },
                placeholder = { Text("Ex.: Jantar na praia, Pedágio, Souvenir...") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Categories
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Categoria",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ExpenseCategory.entries.forEach { item ->
                        FilterChip(
                            selected = category == item,
                            onClick = { category = item },
                            leadingIcon = {
                                Icon(
                                    imageVector = item.icon(),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(item.labelPt) }
                        )
                    }
                }
            }

            // Shared split controls
            if (visibility == ExpenseVisibility.SHARED && participants.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Pago por",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        participants.forEach { person ->
                            FilterChip(
                                selected = paidById == person.id,
                                onClick = { paidById = person.id },
                                label = {
                                    Text(if (person.isCurrentUser) "${person.name} (você)" else person.name)
                                }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Dividir entre (${selectedSplitIds.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (parsedCents != null && selectedSplitIds.isNotEmpty()) {
                            val perPerson = parsedCents / selectedSplitIds.size
                            Text(
                                text = "${Formatters.currency(perPerson, currencyCode)} / pessoa",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        participants.forEach { person ->
                            val isSelected = person.id in selectedSplitIds
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    if (isSelected) {
                                        if (selectedSplitIds.size > 1) {
                                            selectedSplitIds.remove(person.id)
                                        }
                                    } else {
                                        selectedSplitIds.add(person.id)
                                    }
                                },
                                leadingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                label = { Text(person.name) }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Observação (opcional)") },
                placeholder = { Text("Detalhes, local, número do pedido...") },
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    val cents = parsedCents ?: return@Button
                    val effectivePayer = if (visibility == ExpenseVisibility.PRIVATE) {
                        defaultSelf?.id.orEmpty()
                    } else {
                        paidById.ifBlank { defaultSelf?.id.orEmpty() }
                    }
                    onSave(
                        editingExpense?.id,
                        title.trim(),
                        cents,
                        category,
                        visibility,
                        effectivePayer,
                        if (visibility == ExpenseVisibility.SHARED) selectedSplitIds.toList() else emptyList(),
                        notes.trim(),
                        editingExpense?.spentAt ?: System.currentTimeMillis()
                    )
                },
                enabled = canSave,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(if (editingExpense == null) "Salvar gasto" else "Atualizar gasto")
            }
        }
    }
}
