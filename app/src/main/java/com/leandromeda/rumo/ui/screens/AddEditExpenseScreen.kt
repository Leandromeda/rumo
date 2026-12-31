package com.leandromeda.rumo.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.leandromeda.rumo.domain.logic.ExpenseDayGrouper
import com.leandromeda.rumo.domain.logic.FuelCostCalculator
import com.leandromeda.rumo.domain.model.Expense
import com.leandromeda.rumo.domain.model.ExpenseCategory
import com.leandromeda.rumo.domain.model.ExpensePayer
import com.leandromeda.rumo.domain.model.ExpenseVisibility
import com.leandromeda.rumo.domain.model.FuelExpenseLog
import com.leandromeda.rumo.domain.model.FuelType
import com.leandromeda.rumo.domain.model.Participant
import com.leandromeda.rumo.domain.model.ReceiptItem
import com.leandromeda.rumo.domain.model.TripRoute
import com.leandromeda.rumo.receipt.NfceQrClient
import com.leandromeda.rumo.receipt.ParsedReceipt
import com.leandromeda.rumo.receipt.QrReceiptResult
import com.leandromeda.rumo.receipt.ReceiptOcrManager
import com.leandromeda.rumo.sync.SyncReceiptItemDto
import com.leandromeda.rumo.sync.TripSyncEngine
import com.leandromeda.rumo.ui.components.Formatters
import com.leandromeda.rumo.ui.components.MinimalCard
import com.leandromeda.rumo.ui.components.SefazVerificationDialog
import com.leandromeda.rumo.ui.components.icon
import com.leandromeda.rumo.ui.components.tintColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

/**
 * Full-screen expense entry / edit form with optional receipt attachment, offline OCR,
 * and mileage-based fuel cost calculator:
 * - Attach receipt from Camera or Gallery; offline ML Kit OCR extracts total + line items.
 * - Line items can be added or excluded individually with automatic total recalculation.
 * - Optional "Calcular por km rodado" calculates exact fuel cost from km, fuel type, price, and car autonomy.
 * - Preserves every field across SHARED <-> PRIVATE switches and camera return via rememberSaveable.
 * - Optional description defaults to the selected category label when blank.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditExpenseScreen(
    currencyCode: String,
    participants: List<Participant>,
    editingExpenseId: String?,
    editingExpense: Expense?,
    tripRoute: TripRoute? = null,
    defaultFuelType: FuelType = FuelType.GASOLINE,
    defaultFuelPriceText: String = "",
    defaultVehicleAutonomyText: String = "",
    defaultVehicleName: String = "",
    onSaveFuelDefaults: (fuelType: FuelType, priceText: String, autonomyText: String, vehicleName: String) -> Unit = { _, _, _, _ -> },
    canEdit: Boolean = true,
    onBack: () -> Unit,
    onSave: (
        expenseId: String?,
        title: String,
        amountCents: Long,
        category: ExpenseCategory,
        visibility: ExpenseVisibility,
        paidById: String,
        splitIds: List<String>,
        notes: String,
        spentAt: Long,
        receiptImagePath: String?,
        receiptUrl: String?,
        receiptItems: List<ReceiptItem>,
        fuelLog: FuelExpenseLog?
    ) -> Unit,
    onDelete: ((Expense) -> Unit)? = null
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val defaultSelf = remember(participants) {
        participants.firstOrNull { it.isCurrentUser } ?: participants.firstOrNull()
    }

    // Track whether we already hydrated state from editingExpense once it loads from Room
    var hydratedForId by rememberSaveable(editingExpenseId) {
        mutableStateOf<String?>(null)
    }

    var visibilityName by rememberSaveable(editingExpenseId) {
        mutableStateOf(ExpenseVisibility.SHARED.name)
    }
    var amountText by rememberSaveable(editingExpenseId) {
        mutableStateOf("")
    }
    var title by rememberSaveable(editingExpenseId) {
        mutableStateOf("")
    }
    var categoryName by rememberSaveable(editingExpenseId) {
        mutableStateOf(ExpenseCategory.FOOD.name)
    }
    var paidById by rememberSaveable(editingExpenseId) {
        mutableStateOf("")
    }
    var selectedSplitIds by rememberSaveable(editingExpenseId) {
        mutableStateOf<List<String>>(emptyList())
    }
    var notes by rememberSaveable(editingExpenseId) {
        mutableStateOf("")
    }
    var receiptImagePath by rememberSaveable(editingExpenseId) {
        mutableStateOf<String?>(null)
    }
    var receiptUrl by rememberSaveable(editingExpenseId) {
        mutableStateOf<String?>(null)
    }
    var pendingCameraFilePath by rememberSaveable(editingExpenseId) {
        mutableStateOf<String?>(null)
    }
    var receiptItemsJson by rememberSaveable(editingExpenseId) {
        mutableStateOf("[]")
    }
    // Optional date: defaults silently to today (current time) — user never has to set it
    var spentAtMillis by rememberSaveable(editingExpenseId) {
        mutableStateOf<Long?>(null)
    }

    // Optional KM-driven fuel calculator state
    var useKmCalculator by rememberSaveable(editingExpenseId) {
        mutableStateOf(false)
    }
    var distanceKmText by rememberSaveable(editingExpenseId) {
        mutableStateOf("")
    }
    var fuelTypeName by rememberSaveable(editingExpenseId) {
        mutableStateOf(defaultFuelType.name)
    }
    var fuelPriceText by rememberSaveable(editingExpenseId) {
        mutableStateOf(defaultFuelPriceText)
    }
    var vehicleAutonomyText by rememberSaveable(editingExpenseId) {
        mutableStateOf(defaultVehicleAutonomyText)
    }
    var vehicleNameText by rememberSaveable(editingExpenseId) {
        mutableStateOf(defaultVehicleName)
    }

    var isScanningReceipt by remember { mutableStateOf(false) }
    var ocrStatusMessage by remember { mutableStateOf<String?>(null) }
    var showFullReceiptDialog by remember { mutableStateOf(false) }
    var showAddManualItemDialog by remember { mutableStateOf(false) }
    var showDatePickerDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var pendingSefazUrl by remember { mutableStateOf<String?>(null) }

    val receiptItems = remember(receiptItemsJson) { decodeItems(receiptItemsJson) }
    fun setReceiptItems(items: List<ReceiptItem>) {
        receiptItemsJson = encodeItems(items)
    }

    // Load preview bitmap off main thread
    val receiptThumbnail by produceState<Bitmap?>(initialValue = null, receiptImagePath) {
        value = receiptImagePath?.let { path ->
            withContext(Dispatchers.IO) { ReceiptOcrManager.loadDisplayBitmap(path, maxDim = 900) }
        }
    }

    fun applyParsedReceipt(parsed: ParsedReceipt, sourceLabel: String) {
        val foundTotal = parsed.totalCents
        if (foundTotal != null && foundTotal > 0L) {
            amountText = Formatters.centsToEditableString(foundTotal)
        }
        if (parsed.items.isNotEmpty()) {
            setReceiptItems(parsed.items)
        }
        if (title.isBlank() && !parsed.merchantName.isNullOrBlank()) {
            title = parsed.merchantName
        }
        if (parsed.spentAtMillis != null && spentAtMillis == null && editingExpense == null) {
            spentAtMillis = parsed.spentAtMillis
        }

        val summaryParts = buildList {
            if (foundTotal != null) add(Formatters.currency(foundTotal, currencyCode))
            if (parsed.items.isNotEmpty()) {
                add("${parsed.items.size} ${if (parsed.items.size == 1) "item" else "itens"}")
            }
            if (parsed.totalDiscountCents > 0L) {
                add("desc. -${Formatters.currency(parsed.totalDiscountCents, currencyCode)}")
            }
        }
        ocrStatusMessage = if (summaryParts.isNotEmpty()) {
            "$sourceLabel: ${summaryParts.joinToString(" · ")}"
        } else {
            "$sourceLabel · Não foi possível ler valores automaticamente"
        }
    }

    fun runReceiptOcr(filePath: String) {
        scope.launch {
            isScanningReceipt = true
            ocrStatusMessage = null
            val result = ReceiptOcrManager.recognizeReceipt(filePath)
            isScanningReceipt = false
            result.fold(
                onSuccess = { parsed -> applyParsedReceipt(parsed, "OCR da foto") },
                onFailure = {
                    ocrStatusMessage = "Foto anexada · Preencha os valores manualmente"
                }
            )
        }
    }

    fun launchQrScanner() {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .enableAutoZoom()
            .build()
        val scanner = GmsBarcodeScanning.getClient(context, options)
        scanner.startScan()
            .addOnSuccessListener { barcode ->
                val raw = barcode.rawValue.orEmpty().trim()
                if (raw.isNotBlank()) {
                    if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
                        receiptUrl = raw
                    }
                    scope.launch {
                        isScanningReceipt = true
                        ocrStatusMessage = null
                        val qrResult = NfceQrClient.resolveQrContent(raw)
                        isScanningReceipt = false
                        when (qrResult) {
                            is QrReceiptResult.Success -> applyParsedReceipt(qrResult.receipt, qrResult.sourceLabel)
                            is QrReceiptResult.VerificationRequired -> {
                                ocrStatusMessage = qrResult.message
                                pendingSefazUrl = qrResult.url
                            }
                            is QrReceiptResult.Error -> ocrStatusMessage = qrResult.message
                        }
                    }
                }
            }
            .addOnFailureListener {
                ocrStatusMessage = "Leitor de QR Code indisponível neste aparelho. Use Câmera ou Galeria."
            }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val path = pendingCameraFilePath
        pendingCameraFilePath = null
        if (success && !path.isNullOrBlank()) {
            scope.launch {
                val normalized = ReceiptOcrManager.normalizeCapturedFile(File(path))
                normalized.onSuccess { cleanPath ->
                    receiptImagePath = cleanPath
                    runReceiptOcr(cleanPath)
                }
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val copied = ReceiptOcrManager.copyAndNormalizeGalleryImage(context, uri)
                copied.onSuccess { cleanPath ->
                    receiptImagePath = cleanPath
                    runReceiptOcr(cleanPath)
                }
            }
        }
    }

    // Hydrate once when editing an existing expense
    LaunchedEffect(editingExpense) {
        if (editingExpense != null && hydratedForId != editingExpense.id) {
            visibilityName = editingExpense.visibility.name
            amountText = Formatters.centsToEditableString(editingExpense.amountCents)
            title = editingExpense.title
            categoryName = editingExpense.category.name
            paidById = editingExpense.paidByParticipantId
            selectedSplitIds = editingExpense.splitParticipantIds
            notes = editingExpense.notes
            receiptImagePath = editingExpense.receiptImagePath
            receiptUrl = editingExpense.receiptUrl
            setReceiptItems(editingExpense.receiptItems)
            spentAtMillis = editingExpense.spentAt
            val existingFuel = editingExpense.fuelLog
            if (existingFuel != null) {
                useKmCalculator = true
                distanceKmText = FuelCostCalculator.formatDecimalPt(existingFuel.distanceKm, 1)
                fuelTypeName = existingFuel.fuelType.name
                fuelPriceText = Formatters.centsToEditableString(existingFuel.fuelPriceCentsPerUnit)
                vehicleAutonomyText = FuelCostCalculator.formatDecimalPt(existingFuel.autonomyKmPerUnit, 1)
                vehicleNameText = existingFuel.vehicleName
            }
            hydratedForId = editingExpense.id
        }
    }

    // Fill default payer / splits ONLY if still empty (never overwrites user selections)
    LaunchedEffect(participants) {
        if (participants.isNotEmpty()) {
            val validIds = participants.map { it.id }.toSet()
            if (paidById.isBlank() || (paidById !in validIds && !ExpensePayer.isPaidByAllEqually(paidById))) {
                paidById = defaultSelf?.id ?: participants.first().id
            }
            val stillValidSplits = selectedSplitIds.filter { it in validIds }
            if (stillValidSplits.isEmpty()) {
                selectedSplitIds = participants.map { it.id }
            } else if (stillValidSplits.size != selectedSplitIds.size) {
                selectedSplitIds = stillValidSplits
            }
        }
    }

    val visibility = runCatching { ExpenseVisibility.valueOf(visibilityName) }
        .getOrDefault(ExpenseVisibility.SHARED)
    val category = ExpenseCategory.fromNameOrDefault(categoryName)
    val fuelType = FuelType.fromNameOrDefault(fuelTypeName)

    val fuelCalc = remember(distanceKmText, vehicleAutonomyText, fuelPriceText) {
        FuelCostCalculator.calculateFromInputs(
            distanceRaw = distanceKmText,
            autonomyRaw = vehicleAutonomyText,
            priceRaw = fuelPriceText
        )
    }

    fun applyKmCalculation(
        dist: String = distanceKmText,
        auto: String = vehicleAutonomyText,
        price: String = fuelPriceText
    ) {
        val calc = FuelCostCalculator.calculateFromInputs(dist, auto, price)
        if (calc != null) {
            amountText = Formatters.centsToEditableString(calc.totalCostCents)
        }
    }

    val parsedCents = Formatters.parseAmountToCents(amountText)
    val itemsSumCents = remember(receiptItems) { receiptItems.sumOf { it.amountCents } }

    val canSave = parsedCents != null && parsedCents > 0L &&
        (visibility == ExpenseVisibility.PRIVATE || (paidById.isNotBlank() && selectedSplitIds.isNotEmpty()))

    val currentFuelLog: FuelExpenseLog? = if (useKmCalculator && fuelCalc != null) {
        FuelExpenseLog(
            distanceKm = fuelCalc.distanceKm.toDouble(),
            fuelType = fuelType,
            fuelPriceCentsPerUnit = fuelCalc.fuelPricePerUnit
                .setScale(2, java.math.RoundingMode.HALF_UP)
                .movePointRight(2)
                .longValueExact(),
            autonomyKmPerUnit = fuelCalc.autonomyKmPerUnit.toDouble(),
            vehicleName = vehicleNameText.trim()
        )
    } else null

    val hasUnsavedChanges = if (editingExpense == null) {
        amountText.isNotBlank() || title.isNotBlank() || notes.isNotBlank() ||
            receiptImagePath != null || receiptUrl != null || receiptItems.isNotEmpty() ||
            spentAtMillis != null || distanceKmText.isNotBlank()
    } else {
        amountText != Formatters.centsToEditableString(editingExpense.amountCents) ||
            title != editingExpense.title ||
            notes != editingExpense.notes ||
            visibility != editingExpense.visibility ||
            category != editingExpense.category ||
            paidById != editingExpense.paidByParticipantId ||
            selectedSplitIds.toSet() != editingExpense.splitParticipantIds.toSet() ||
            receiptImagePath != editingExpense.receiptImagePath ||
            receiptUrl != editingExpense.receiptUrl ||
            receiptItems != editingExpense.receiptItems ||
            currentFuelLog != editingExpense.fuelLog ||
            (spentAtMillis != null && spentAtMillis != editingExpense.spentAt)
    }

    fun requestExit() {
        if (canEdit && hasUnsavedChanges) {
            showDiscardDialog = true
        } else {
            onBack()
        }
    }

    fun removeReceiptItem(item: ReceiptItem) {
        if (!canEdit) return
        val updated = receiptItems.filterNot { it.id == item.id }
        setReceiptItems(updated)
        val newSum = updated.sumOf { it.amountCents }
        val current = parsedCents
        when {
            current != null && current > item.amountCents -> {
                amountText = Formatters.centsToEditableString(current - item.amountCents)
            }
            newSum > 0L -> {
                amountText = Formatters.centsToEditableString(newSum)
            }
            updated.isEmpty() && current == item.amountCents -> {
                amountText = ""
            }
        }
    }

    BackHandler(enabled = pendingSefazUrl == null) { requestExit() }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = ::requestExit) {
                        Icon(Icons.Rounded.Close, contentDescription = "Fechar")
                    }
                },
                title = {
                    Text(
                        text = when {
                            !canEdit -> "Detalhes do gasto"
                            editingExpenseId == null -> "Novo gasto"
                            else -> "Editar gasto"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                actions = {
                    if (canEdit && editingExpense != null && onDelete != null) {
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Excluir gasto",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (canEdit) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        Button(
                            onClick = {
                                val cents = parsedCents ?: return@Button
                                val resolvedTitle = resolveExpenseTitle(title, category)
                                val effectivePayer = if (visibility == ExpenseVisibility.PRIVATE) {
                                    defaultSelf?.id.orEmpty()
                                } else {
                                    paidById.ifBlank { defaultSelf?.id.orEmpty() }
                                }
                                if (currentFuelLog != null) {
                                    onSaveFuelDefaults(
                                        fuelType,
                                        fuelPriceText,
                                        vehicleAutonomyText,
                                        vehicleNameText
                                    )
                                }
                                onSave(
                                    editingExpense?.id,
                                    resolvedTitle,
                                    cents,
                                    category,
                                    visibility,
                                    effectivePayer,
                                    if (visibility == ExpenseVisibility.SHARED) selectedSplitIds else emptyList(),
                                    notes.trim(),
                                    spentAtMillis ?: editingExpense?.spentAt ?: System.currentTimeMillis(),
                                    receiptImagePath,
                                    receiptUrl,
                                    receiptItems,
                                    currentFuelLog
                                )
                            },
                            enabled = canSave,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .height(52.dp)
                        ) {
                            Text(if (editingExpenseId == null) "Salvar gasto" else "Atualizar gasto")
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!canEdit) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Somente leitura · Apenas quem registrou este gasto ou quem criou a viagem pode editar ou excluir.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Segmented toggle: SHARED (default) vs PRIVATE
            if (canEdit) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = visibility == ExpenseVisibility.SHARED,
                        onClick = { visibilityName = ExpenseVisibility.SHARED.name },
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
                        onClick = { visibilityName = ExpenseVisibility.PRIVATE.name },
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
            }

            // Stable AnimatedVisibility slot — never shifts or resets text fields below
            AnimatedVisibility(
                visible = visibility == ExpenseVisibility.PRIVATE,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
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

            // Optional Receipt Attachment + Offline OCR Card (in read-only mode, show only if a link or photo exists)
            if (canEdit || !receiptUrl.isNullOrBlank() || receiptImagePath != null) {
                MinimalCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (canEdit) "Nota fiscal (opcional)" else "Nota fiscal",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (canEdit) {
                                        "QR Code (link SEFAZ) ou foto com OCR offline"
                                    } else {
                                        "Link oficial da SEFAZ ou foto anexada"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (canEdit) {
                        Spacer(modifier = Modifier.height(12.dp))

                        // Fast NFC-e / SAT QR Code button (always accessible even if photo is attached)
                        OutlinedButton(
                            onClick = ::launchQrScanner,
                            enabled = !isScanningReceipt,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Ler QR Code da nota (NFC-e / SAT)")
                        }
                    }

                    val savedUrl = receiptUrl
                    if (!savedUrl.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val hostLabel = remember(savedUrl) {
                            runCatching { java.net.URI(savedUrl).host?.removePrefix("www.") }.getOrNull()
                                ?: "Portal da SEFAZ"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                                .clickable { runCatching { uriHandler.openUri(savedUrl) } }
                                .padding(start = 12.dp, end = if (canEdit) 4.dp else 12.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Link oficial da nota salvo",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "$hostLabel · Toque para abrir a fonte original",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (canEdit) {
                                IconButton(
                                    onClick = { receiptUrl = null },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remover link da nota",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (receiptImagePath == null) {
                        if (canEdit) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val (file, uri) = ReceiptOcrManager.createCameraCaptureTarget(context)
                                        pendingCameraFilePath = file.absolutePath
                                        cameraLauncher.launch(uri)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Câmera")
                                }
                                OutlinedButton(
                                    onClick = {
                                        galleryLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Galeria")
                                }
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 64.dp, height = 82.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { showFullReceiptDialog = true },
                                contentAlignment = Alignment.Center
                            ) {
                                val bmp = receiptThumbnail
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Nota fiscal anexada",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Toque na foto para ampliar",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (canEdit) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { receiptImagePath?.let(::runReceiptOcr) },
                                            enabled = !isScanningReceipt,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.DocumentScanner,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("Ler nota", style = MaterialTheme.typography.labelSmall)
                                        }
                                        TextButton(
                                            onClick = {
                                                receiptImagePath = null
                                                ocrStatusMessage = null
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "Remover",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (isScanningReceipt) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = "Reconhecendo valor e itens da nota...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else if (!ocrStatusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = ocrStatusMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { input ->
                    if (canEdit && input.all { it.isDigit() || it == ',' || it == '.' }) {
                        amountText = input
                    }
                },
                readOnly = !canEdit,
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

            // Optional KM-based Fuel Cost Calculator Card
            if (canEdit || editingExpense?.fuelLog != null) {
                MinimalCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = canEdit) {
                                val next = !useKmCalculator
                                useKmCalculator = next
                                if (next) {
                                    categoryName = ExpenseCategory.FUEL.name
                                    applyKmCalculation()
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocalGasStation,
                                contentDescription = null,
                                tint = ExpenseCategory.FUEL.tintColor(),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (canEdit) "Calcular por km rodado" else "Cálculo por km rodado",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (useKmCalculator) {
                                        "Calculado por km, combustível e autonomia"
                                    } else {
                                        "Distância, combustível, preço e autonomia"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (canEdit) {
                            Icon(
                                imageVector = if (useKmCalculator) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (useKmCalculator) "Recolher" else "Expandir",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = useKmCalculator,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(
                            modifier = Modifier.padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Fuel type compact single-line pills
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(
                                    text = "Tipo de combustível",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FuelType.entries.forEach { ft ->
                                        val selected = fuelType == ft
                                        val enabled = canEdit || selected
                                        val tint = ExpenseCategory.FUEL.tintColor()
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (selected) tint.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(
                                                width = if (selected) 1.25.dp else 1.dp,
                                                color = if (selected) tint else MaterialTheme.colorScheme.outline.copy(alpha = if (enabled) 0.7f else 0.35f)
                                            ),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable(enabled = enabled) {
                                                    if (canEdit) {
                                                        fuelTypeName = ft.name
                                                        categoryName = ExpenseCategory.FUEL.name
                                                        applyKmCalculation()
                                                    }
                                                }
                                        ) {
                                            Text(
                                                text = ft.shortLabelPt,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                color = when {
                                                    selected -> MaterialTheme.colorScheme.onSurface
                                                    enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                                },
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // 1-tap shortcut from Trip Route distance on a single line
                            val routeTotalKm = tripRoute?.totalDistanceMeters?.let { it / 1000.0 }
                            val routeOutboundKm = tripRoute?.outboundDistanceMeters?.let { it / 1000.0 }
                            if (canEdit && (routeTotalKm != null || routeOutboundKm != null)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (routeTotalKm != null) {
                                        val kmStr = FuelCostCalculator.formatDecimalPt(routeTotalKm, 1)
                                        val isPicked = distanceKmText == kmStr
                                        val primary = MaterialTheme.colorScheme.primary
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isPicked) primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(
                                                width = if (isPicked) 1.25.dp else 1.dp,
                                                color = if (isPicked) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                                            ),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    distanceKmText = kmStr
                                                    categoryName = ExpenseCategory.FUEL.name
                                                    applyKmCalculation(dist = kmStr)
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Route,
                                                    contentDescription = null,
                                                    tint = primary,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = if (tripRoute.isRoundTrip) "Ida e volta · $kmStr km" else "Rota · $kmStr km",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (isPicked) FontWeight.SemiBold else FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                    if (tripRoute.isRoundTrip && routeOutboundKm != null) {
                                        val outStr = FuelCostCalculator.formatDecimalPt(routeOutboundKm, 1)
                                        val isPicked = distanceKmText == outStr
                                        val primary = MaterialTheme.colorScheme.primary
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isPicked) primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(
                                                width = if (isPicked) 1.25.dp else 1.dp,
                                                color = if (isPicked) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                                            ),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    distanceKmText = outStr
                                                    categoryName = ExpenseCategory.FUEL.name
                                                    applyKmCalculation(dist = outStr)
                                                }
                                        ) {
                                            Text(
                                                text = "Só ida · $outStr km",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (isPicked) FontWeight.SemiBold else FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = distanceKmText,
                                onValueChange = { input ->
                                    if (canEdit && input.all { it.isDigit() || it == ',' || it == '.' }) {
                                        distanceKmText = input
                                        categoryName = ExpenseCategory.FUEL.name
                                        applyKmCalculation(dist = input)
                                    }
                                },
                                readOnly = !canEdit,
                                label = { Text("Distância percorrida (km)") },
                                placeholder = { Text("Ex.: 250") },
                                suffix = { Text("km") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = fuelPriceText,
                                    onValueChange = { input ->
                                        if (canEdit && input.all { it.isDigit() || it == ',' || it == '.' }) {
                                            fuelPriceText = input
                                            categoryName = ExpenseCategory.FUEL.name
                                            applyKmCalculation(price = input)
                                        }
                                    },
                                    readOnly = !canEdit,
                                    label = { Text("Preço/${fuelType.unitLabel}", maxLines = 1) },
                                    placeholder = { Text("6,19") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Decimal,
                                        imeAction = ImeAction.Next
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = vehicleAutonomyText,
                                    onValueChange = { input ->
                                        if (canEdit && input.all { it.isDigit() || it == ',' || it == '.' }) {
                                            vehicleAutonomyText = input
                                            categoryName = ExpenseCategory.FUEL.name
                                            applyKmCalculation(auto = input)
                                        }
                                    },
                                    readOnly = !canEdit,
                                    label = { Text("Autonomia", maxLines = 1) },
                                    placeholder = { Text("12,5") },
                                    suffix = { Text("km/${fuelType.unitLabel}", style = MaterialTheme.typography.labelSmall) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Decimal,
                                        imeAction = ImeAction.Next
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            OutlinedTextField(
                                value = vehicleNameText,
                                onValueChange = { if (canEdit) vehicleNameText = it },
                                readOnly = !canEdit,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.DirectionsCar,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                label = { Text("Carro usado (opcional)") },
                                placeholder = { Text("Ex.: Onix 1.0, HB20...") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Words,
                                    imeAction = ImeAction.Next
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (fuelCalc != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${FuelCostCalculator.formatUnitsPt(fuelCalc.unitsNeeded, fuelType)} de ${fuelType.labelPt}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = "${Formatters.currency(fuelCalc.costPerKmCents, currencyCode)} / km",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        )
                                    }
                                    Text(
                                        text = Formatters.currency(fuelCalc.totalCostCents, currencyCode),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Itemized Receipt Breakdown (shown when items exist or receipt attached while editing)
            AnimatedVisibility(
                visible = receiptItems.isNotEmpty() || (canEdit && receiptImagePath != null),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                MinimalCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Itens da nota (${receiptItems.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (itemsSumCents > 0L) {
                                Text(
                                    text = "Soma dos itens: ${Formatters.currency(itemsSumCents, currencyCode)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (canEdit) {
                            TextButton(
                                onClick = { showAddManualItemDialog = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Item", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    if (receiptItems.isEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Nenhum item listado. Você pode adicionar itens manualmente se quiser detalhar a nota.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            receiptItems.forEach { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                        .padding(start = 12.dp, end = if (canEdit) 4.dp else 12.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.discountCents > 0L) {
                                            Text(
                                                text = "Desconto aplicado: -${Formatters.currency(item.discountCents, currencyCode)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = Formatters.currency(item.amountCents, currencyCode),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    if (canEdit) {
                                        IconButton(
                                            onClick = { removeReceiptItem(item) },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Excluir item",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (canEdit && itemsSumCents > 0L && parsedCents != itemsSumCents) {
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = {
                                    amountText = Formatters.centsToEditableString(itemsSumCents)
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Usar soma dos itens (${Formatters.currency(itemsSumCents, currencyCode)})",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }

            // Categories (compact pills so more options fit in fewer rows)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Categoria",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ExpenseCategory.entries.forEach { item ->
                        val isSelected = category == item
                        val enabled = canEdit || isSelected
                        val itemTint = item.tintColor()
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = when {
                                isSelected -> itemTint.copy(alpha = 0.16f)
                                else -> MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                width = if (isSelected) 1.25.dp else 1.dp,
                                color = when {
                                    isSelected -> itemTint
                                    else -> MaterialTheme.colorScheme.outline.copy(alpha = if (enabled) 0.7f else 0.35f)
                                }
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = enabled) {
                                    if (canEdit) categoryName = item.name
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = item.icon(),
                                    contentDescription = null,
                                    tint = when {
                                        isSelected -> itemTint
                                        enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                    },
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = item.labelPt,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = when {
                                        isSelected -> MaterialTheme.colorScheme.onSurface
                                        enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                    },
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { if (canEdit) title = it },
                readOnly = !canEdit,
                label = { Text("Descrição (opcional)") },
                placeholder = { Text("Se vazio, usa \"${category.labelPt}\"") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Shared split controls in stable AnimatedVisibility slot
            AnimatedVisibility(
                visible = visibility == ExpenseVisibility.SHARED && participants.isNotEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Pago por",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val isPaidByAll = ExpensePayer.isPaidByAllEqually(paidById)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            participants.forEach { person ->
                                FilterChip(
                                    selected = paidById == person.id,
                                    onClick = { if (canEdit) paidById = person.id },
                                    enabled = canEdit || paidById == person.id,
                                    label = {
                                        Text(if (person.isCurrentUser) "${person.name} (você)" else person.name)
                                    }
                                )
                            }
                            if (participants.size >= 2) {
                                val settledLabel = if (selectedSplitIds.size <= 2) {
                                    "Ambos pagaram (quitado)"
                                } else {
                                    "Todos pagaram (quitado)"
                                }
                                FilterChip(
                                    selected = isPaidByAll,
                                    onClick = { if (canEdit) paidById = ExpensePayer.SPLIT_SETTLED_ALL },
                                    enabled = canEdit || isPaidByAll,
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.DoneAll,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(settledLabel) }
                                )
                            }
                        }
                        if (isPaidByAll) {
                            Text(
                                text = "Dividido igualmente entre os selecionados e já quitado — entra no total e nos gráficos sem gerar saldo pendente nos acertos.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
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
                                val hasRemainder = parsedCents % selectedSplitIds.size != 0L
                                val prefix = if (hasRemainder) "~" else ""
                                Text(
                                    text = "$prefix${Formatters.currency(perPerson, currencyCode)} / pessoa",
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
                                        if (!canEdit) return@FilterChip
                                        if (isSelected) {
                                            if (selectedSplitIds.size > 1) {
                                                selectedSplitIds = selectedSplitIds - person.id
                                            }
                                        } else {
                                            selectedSplitIds = selectedSplitIds + person.id
                                        }
                                    },
                                    enabled = canEdit || isSelected,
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
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { if (canEdit) notes = it },
                readOnly = !canEdit,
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

            // Optional date pill — defaults automatically to Today; tap only to adjust if desired
            val effectiveMillis = spentAtMillis ?: editingExpense?.spentAt ?: System.currentTimeMillis()
            val selectedLocalDate = remember(effectiveMillis) {
                Instant.ofEpochMilli(effectiveMillis).atZone(ZoneId.systemDefault()).toLocalDate()
            }
            val dateLabel = remember(selectedLocalDate) {
                ExpenseDayGrouper.formatDayLabel(selectedLocalDate, LocalDate.now())
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (canEdit) "Data do gasto (opcional)" else "Data do gasto",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilterChip(
                    selected = spentAtMillis != null && editingExpense == null,
                    onClick = { if (canEdit) showDatePickerDialog = true },
                    enabled = canEdit,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    label = { Text(dateLabel) }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showDatePickerDialog) {
        val initialMillis = spentAtMillis ?: editingExpense?.spentAt ?: System.currentTimeMillis()
        val initialUtcMidnight = Instant.ofEpochMilli(initialMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMidnight)
        DatePickerDialog(
            onDismissRequest = { showDatePickerDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedUtc = datePickerState.selectedDateMillis
                        if (pickedUtc != null) {
                            val pickedDate = Instant.ofEpochMilli(pickedUtc)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            // Store at local noon so timezone offsets never shift the calendar day
                            spentAtMillis = pickedDate.atTime(12, 0)
                                .atZone(ZoneId.systemDefault())
                                .toInstant()
                                .toEpochMilli()
                        }
                        showDatePickerDialog = false
                    }
                ) {
                    Text("Confirmar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePickerDialog = false }) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showAddManualItemDialog) {
        AddReceiptItemDialog(
            currencyCode = currencyCode,
            onDismiss = { showAddManualItemDialog = false },
            onAdd = { itemName, itemCents ->
                showAddManualItemDialog = false
                val updated = receiptItems + ReceiptItem(
                    id = UUID.randomUUID().toString(),
                    name = itemName,
                    amountCents = itemCents
                )
                setReceiptItems(updated)
                val current = parsedCents
                if (current == null || current == 0L) {
                    amountText = Formatters.centsToEditableString(updated.sumOf { it.amountCents })
                }
            }
        )
    }

    if (showFullReceiptDialog && receiptThumbnail != null) {
        Dialog(
            onDismissRequest = { showFullReceiptDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.92f))
                    .clickable { showFullReceiptDialog = false }
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = receiptThumbnail!!.asImageBitmap(),
                    contentDescription = "Nota fiscal ampliada",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                IconButton(
                    onClick = { showFullReceiptDialog = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Fechar",
                        tint = Color.White
                    )
                }
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Descartar gasto?") },
            text = { Text("As informações preenchidas ainda não foram salvas.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardDialog = false
                        onBack()
                    }
                ) {
                    Text("Descartar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("Continuar editando")
                }
            }
        )
    }

    if (showDeleteDialog && editingExpense != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Excluir gasto?") },
            text = { Text("Deseja remover \"${editingExpense.title}\" desta viagem?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        onDelete(editingExpense)
                    }
                ) {
                    Text("Excluir")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    pendingSefazUrl?.let { sefazUrl ->
        SefazVerificationDialog(
            url = sefazUrl,
            onDismiss = { pendingSefazUrl = null },
            onReceiptExtracted = { parsed ->
                pendingSefazUrl = null
                applyParsedReceipt(parsed, "QR Code (SEFAZ)")
            }
        )
    }
    }
}

@Composable
private fun AddReceiptItemDialog(
    currencyCode: String,
    onDismiss: () -> Unit,
    onAdd: (name: String, amountCents: Long) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    val parsed = Formatters.parseAmountToCents(amount)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Adicionar item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Item") },
                    placeholder = { Text("Ex.: Água mineral") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { input ->
                        if (input.all { it.isDigit() || it == ',' || it == '.' }) amount = input
                    },
                    label = { Text("Valor ($currencyCode)") },
                    placeholder = { Text("0,00") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cents = parsed ?: return@Button
                    onAdd(name.trim(), cents)
                },
                enabled = name.isNotBlank() && parsed != null && parsed > 0L
            ) {
                Text("Adicionar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

private fun encodeItems(items: List<ReceiptItem>): String {
    if (items.isEmpty()) return "[]"
    val dtos = items.map { SyncReceiptItemDto(it.id, it.name, it.amountCents, it.discountCents) }
    return TripSyncEngine.json.encodeToString(dtos)
}

private fun decodeItems(rawJson: String): List<ReceiptItem> {
    if (rawJson.isBlank() || rawJson == "[]") return emptyList()
    return runCatching {
        TripSyncEngine.json.decodeFromString<List<SyncReceiptItemDto>>(rawJson).map {
            ReceiptItem(id = it.id, name = it.name, amountCents = it.amountCents, discountCents = it.discountCents)
        }
    }.getOrDefault(emptyList())
}

internal fun resolveExpenseTitle(rawTitle: String, category: ExpenseCategory): String =
    rawTitle.trim().ifBlank { category.labelPt }
