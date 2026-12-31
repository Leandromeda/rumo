package com.leandromeda.rumo.pdf

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.leandromeda.rumo.domain.logic.FuelCostCalculator
import com.leandromeda.rumo.domain.logic.TripReportBuilder
import com.leandromeda.rumo.domain.logic.TripReportData
import com.leandromeda.rumo.domain.model.Expense
import com.leandromeda.rumo.domain.model.ExpenseCategory
import com.leandromeda.rumo.domain.model.ExpensePayer
import com.leandromeda.rumo.domain.model.ExpenseVisibility
import com.leandromeda.rumo.route.TripRouteClient
import com.leandromeda.rumo.ui.components.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Generates a clean, multi-page A4 PDF report for a Rumo trip using Android's native
 * [PdfDocument] (100% offline, vector crisp typography & charts) and shares it via FileProvider.
 */
object TripPdfGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN * 2f
    private const val FOOTER_Y = PAGE_HEIGHT - 24f
    private const val SAFE_BOTTOM = PAGE_HEIGHT - 46f

    private val COLOR_PRIMARY = Color.parseColor("#0F6E64")
    private val COLOR_PRIMARY_SOFT = Color.parseColor("#E6F2F0")
    private val COLOR_SURFACE = Color.parseColor("#F6F3EC")
    private val COLOR_BORDER = Color.parseColor("#DED9CE")
    private val COLOR_INK = Color.parseColor("#162220")
    private val COLOR_MUTED = Color.parseColor("#5B6965")
    private val COLOR_POSITIVE = Color.parseColor("#1B7A56")
    private val COLOR_NEGATIVE = Color.parseColor("#B8423A")
    private val COLOR_ACCENT = Color.parseColor("#C65D3B")
    private val COLOR_WHITE = Color.WHITE

    private val ptBr = Locale("pt", "BR")
    private val fullDateTimeFmt = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm", ptBr)
    private val shortDayFmt = DateTimeFormatter.ofPattern("dd/MM", ptBr)

    suspend fun generatePdf(
        context: Context,
        report: TripReportData
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
            // Keep cache tidy by removing older generated PDFs
            reportsDir.listFiles()?.forEach { old -> runCatching { old.delete() } }

            val fileName = TripReportBuilder.buildSafeFileName(
                tripName = report.trip.name,
                generatedAtMillis = report.generatedAtMillis
            )
            val outputFile = File(reportsDir, fileName)

            val document = PdfDocument()
            try {
                val renderer = ReportRenderer(document, report)
                renderer.renderAll()
                FileOutputStream(outputFile).use { fos ->
                    document.writeTo(fos)
                }
            } finally {
                document.close()
            }
            outputFile
        }
    }

    fun sharePdf(context: Context, pdfFile: File, tripName: String): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Relatório da viagem: $tripName")
            putExtra(Intent.EXTRA_TEXT, "Segue o relatório completo da viagem \"$tripName\" gerado pelo Rumo.")
            clipData = ClipData.newRawUri("Relatório da viagem", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, "Compartilhar relatório em PDF").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    }

    private fun categoryColorInt(category: ExpenseCategory): Int = when (category) {
        ExpenseCategory.FOOD -> Color.parseColor("#B85D3B")
        ExpenseCategory.DRINKS -> Color.parseColor("#0E7C9E")
        ExpenseCategory.LODGING -> Color.parseColor("#3A5F7D")
        ExpenseCategory.TRANSPORT -> Color.parseColor("#2A7268")
        ExpenseCategory.FUEL -> Color.parseColor("#9C7228")
        ExpenseCategory.ENTERTAINMENT -> Color.parseColor("#B5486A")
        ExpenseCategory.GROCERIES -> Color.parseColor("#5D703B")
        ExpenseCategory.SHOPPING -> Color.parseColor("#7B4E7D")
        ExpenseCategory.OTHER -> Color.parseColor("#5E6866")
    }

    private class ReportRenderer(
        private val document: PdfDocument,
        private val report: TripReportData
    ) {
        private val currency = report.trip.currencyCode
        private val generatedDateLabel: String = Instant.ofEpochMilli(report.generatedAtMillis)
            .atZone(ZoneId.systemDefault())
            .format(fullDateTimeFmt)

        private var pageNumber = 0
        private var currentPage: PdfDocument.Page? = null
        private var canvas: Canvas? = null
        private var y = MARGIN

        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        private fun textPaint(
            size: Float,
            color: Int = COLOR_INK,
            bold: Boolean = false,
            align: Paint.Align = Paint.Align.LEFT
        ): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
            textAlign = align
        }

        fun renderAll() {
            startPage(isCover = true)
            drawCoverBanner()
            drawKpiRow()
            drawCategoryChart()
            drawDailyChart()
            drawRouteSection()
            drawParticipantBalancesTable()
            drawSettlementsSection()
            drawRecordedSettlementsHistory()
            drawExpensesLedger()
            finishCurrentPage()
        }

        private fun startPage(isCover: Boolean = false) {
            finishCurrentPage()
            pageNumber++
            val info = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            val page = document.startPage(info)
            currentPage = page
            canvas = page.canvas
            y = MARGIN

            if (!isCover) {
                val c = page.canvas
                c.drawText(
                    "Rumo · ${report.trip.name}",
                    MARGIN,
                    y + 9f,
                    textPaint(9f, COLOR_PRIMARY, bold = true)
                )
                c.drawText(
                    "Relatório da viagem",
                    PAGE_WIDTH - MARGIN,
                    y + 9f,
                    textPaint(8.5f, COLOR_MUTED, align = Paint.Align.RIGHT)
                )
                strokePaint.color = COLOR_BORDER
                strokePaint.strokeWidth = 0.8f
                c.drawLine(MARGIN, y + 15f, PAGE_WIDTH - MARGIN, y + 15f, strokePaint)
                y += 28f
            }
        }

        private fun finishCurrentPage() {
            val page = currentPage ?: return
            val c = page.canvas
            strokePaint.color = COLOR_BORDER
            strokePaint.strokeWidth = 0.7f
            c.drawLine(MARGIN, FOOTER_Y - 12f, PAGE_WIDTH - MARGIN, FOOTER_Y - 12f, strokePaint)
            c.drawText(
                "Gerado pelo Rumo (leandromeda.github.io/rumo) · $generatedDateLabel",
                MARGIN,
                FOOTER_Y,
                textPaint(7.8f, COLOR_MUTED)
            )
            c.drawText(
                "Página $pageNumber",
                PAGE_WIDTH - MARGIN,
                FOOTER_Y,
                textPaint(7.8f, COLOR_MUTED, bold = true, align = Paint.Align.RIGHT)
            )
            document.finishPage(page)
            currentPage = null
            canvas = null
        }

        private fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > SAFE_BOTTOM) {
                startPage(isCover = false)
            }
        }

        private fun drawSectionHeader(title: String, subtitle: String? = null) {
            ensureSpace(if (subtitle != null) 42f else 28f)
            val c = canvas!!
            fillPaint.color = COLOR_PRIMARY
            c.drawRoundRect(RectF(MARGIN, y + 2f, MARGIN + 3.5f, y + 16f), 2f, 2f, fillPaint)
            c.drawText(title, MARGIN + 10f, y + 13.5f, textPaint(13f, COLOR_INK, bold = true))
            y += 19f
            if (!subtitle.isNullOrBlank()) {
                c.drawText(subtitle, MARGIN + 10f, y + 7f, textPaint(8.8f, COLOR_MUTED))
                y += 13f
            }
            y += 5f
        }

        private fun drawCoverBanner() {
            val c = canvas!!
            val trip = report.trip
            val bannerHeight = 104f
            val rect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + bannerHeight)
            fillPaint.color = COLOR_PRIMARY
            c.drawRoundRect(rect, 14f, 14f, fillPaint)

            // Top line: Brand + Scope pill
            c.drawText("RUMO · RELATÓRIO DA VIAGEM", MARGIN + 18f, y + 22f, textPaint(8.5f, Color.parseColor("#CBE8E4"), bold = true))
            val scopeLabel = if (report.includePrivate) "Completo (inclui particulares)" else "Relatório compartilhado"
            c.drawText(scopeLabel, PAGE_WIDTH - MARGIN - 18f, y + 22f, textPaint(8.5f, Color.parseColor("#CBE8E4"), align = Paint.Align.RIGHT))

            // Trip Title
            val titleLines = wrapText(trip.name, textPaint(20f, COLOR_WHITE, bold = true), CONTENT_WIDTH - 36f).take(1)
            c.drawText(titleLines.firstOrNull() ?: trip.name, MARGIN + 18f, y + 50f, textPaint(20f, COLOR_WHITE, bold = true))

            // Destination + State + Period
            val destPart = buildList {
                if (trip.destination.isNotBlank()) add(trip.destination)
                val uf = report.destinationState?.uf
                if (uf != null && !trip.destination.contains(uf, ignoreCase = true)) {
                    add(uf)
                }
            }.joinToString(" · ")

            val periodPart = report.dateRange?.let { r ->
                val d = if (r.totalDays == 1) "1 dia" else "${r.totalDays} dias"
                "${r.label} ($d)"
            }

            val metaLine = listOfNotNull(
                destPart.takeIf { it.isNotBlank() },
                periodPart,
                "${report.participants.size} ${if (report.participants.size == 1) "pessoa" else "pessoas"}"
            ).joinToString("  •  ")

            c.drawText(
                truncateToWidth(metaLine, textPaint(9.5f, Color.parseColor("#E3F4F1")), CONTENT_WIDTH - 36f),
                MARGIN + 18f,
                y + 70f,
                textPaint(9.5f, Color.parseColor("#E3F4F1"))
            )

            // Sync code & Currency footer inside banner
            c.drawText(
                "Código: ${trip.syncCode}  ·  Moeda: ${trip.currencyCode}",
                MARGIN + 18f,
                y + 89f,
                textPaint(8.5f, Color.parseColor("#B5DDD8"))
            )
            c.drawText(
                "Emitido em $generatedDateLabel",
                PAGE_WIDTH - MARGIN - 18f,
                y + 89f,
                textPaint(8.5f, Color.parseColor("#B5DDD8"), align = Paint.Align.RIGHT)
            )

            y += bannerHeight + 14f
        }

        private fun drawKpiRow() {
            ensureSpace(64f)
            val c = canvas!!
            val summary = report.summary
            val pendingTotal = summary.settlements.sumOf { it.amountCents }

            val tiles: List<Triple<String, String, Int>> = if (report.includePrivate) {
                val netLabel = when {
                    summary.myNetBalanceCents > 0L -> "+${Formatters.currency(summary.myNetBalanceCents, currency)}"
                    summary.myNetBalanceCents < 0L -> Formatters.currency(summary.myNetBalanceCents, currency)
                    else -> "Quitado"
                }
                val netColor = when {
                    summary.myNetBalanceCents > 0L -> COLOR_POSITIVE
                    summary.myNetBalanceCents < 0L -> COLOR_NEGATIVE
                    else -> COLOR_PRIMARY
                }
                listOf(
                    Triple("Compartilhados", Formatters.currency(summary.sharedTotalCents, currency), COLOR_INK),
                    Triple("Particulares", Formatters.currency(summary.privateTotalCents, currency), COLOR_ACCENT),
                    Triple("Meu custo total", Formatters.currency(summary.myTotalTripCostCents, currency), COLOR_PRIMARY),
                    Triple("Meu saldo", netLabel, netColor)
                )
            } else {
                val statusValue = if (pendingTotal == 0L) "Tudo quitado" else Formatters.currency(pendingTotal, currency)
                val statusColor = if (pendingTotal == 0L) COLOR_POSITIVE else COLOR_ACCENT
                listOf(
                    Triple("Total compartilhado", Formatters.currency(summary.sharedTotalCents, currency), COLOR_PRIMARY),
                    Triple("Gastos lançados", "${report.includedExpenses.size}", COLOR_INK),
                    Triple("Participantes", "${report.participants.size}", COLOR_INK),
                    Triple(if (pendingTotal == 0L) "Status" else "A acertar", statusValue, statusColor)
                )
            }

            val gap = 8f
            val cardW = (CONTENT_WIDTH - gap * (tiles.size - 1)) / tiles.size
            val cardH = 52f

            tiles.forEachIndexed { idx, (label, value, valueColor) ->
                val left = MARGIN + idx * (cardW + gap)
                val rect = RectF(left, y, left + cardW, y + cardH)
                fillPaint.color = COLOR_SURFACE
                c.drawRoundRect(rect, 10f, 10f, fillPaint)
                strokePaint.color = COLOR_BORDER
                strokePaint.strokeWidth = 0.7f
                c.drawRoundRect(rect, 10f, 10f, strokePaint)

                c.drawText(label, left + 10f, y + 18f, textPaint(8.2f, COLOR_MUTED))
                val valPaint = textPaint(12.2f, valueColor, bold = true)
                c.drawText(truncateToWidth(value, valPaint, cardW - 20f), left + 10f, y + 38f, valPaint)
            }

            y += cardH + 18f
        }

        private fun drawCategoryChart() {
            val slices = report.categoryBreakdown
            if (slices.isEmpty()) return

            drawSectionHeader(
                title = "Gastos por categoria",
                subtitle = "${slices.size} ${if (slices.size == 1) "categoria" else "categorias"} · Total ${Formatters.currency(report.includedTotalCents, currency)}"
            )

            val rowH = 22f
            val needed = slices.size * rowH + 16f
            ensureSpace(minOf(needed, 160f))

            val labelW = 115f
            val amountW = 108f
            val barLeft = MARGIN + labelW
            val barMaxW = CONTENT_WIDTH - labelW - amountW - 12f

            slices.forEach { slice ->
                ensureSpace(rowH + 4f)
                val c = canvas!!
                val catColor = categoryColorInt(slice.category)
                val pct = (slice.fraction * 100f).roundToInt().coerceAtLeast(1)

                // Color dot + category label
                fillPaint.color = catColor
                c.drawCircle(MARGIN + 6f, y + 8f, 4f, fillPaint)
                c.drawText(
                    truncateToWidth(slice.category.labelPt, textPaint(9.2f, COLOR_INK, bold = true), labelW - 18f),
                    MARGIN + 15f,
                    y + 11.5f,
                    textPaint(9.2f, COLOR_INK, bold = true)
                )

                // Bar track + colored bar
                val trackRect = RectF(barLeft, y + 4f, barLeft + barMaxW, y + 13f)
                fillPaint.color = COLOR_SURFACE
                c.drawRoundRect(trackRect, 4.5f, 4.5f, fillPaint)

                val fillW = max(barMaxW * slice.fraction, 5f)
                fillPaint.color = catColor
                c.drawRoundRect(RectF(barLeft, y + 4f, barLeft + fillW, y + 13f), 4.5f, 4.5f, fillPaint)

                // Right-aligned amount + percentage
                val amountStr = "${Formatters.currency(slice.totalCents, currency)} ($pct%)"
                c.drawText(
                    amountStr,
                    PAGE_WIDTH - MARGIN,
                    y + 11.5f,
                    textPaint(8.8f, COLOR_INK, bold = true, align = Paint.Align.RIGHT)
                )

                y += rowH
            }
            y += 10f
        }

        private fun drawDailyChart() {
            val groups = report.dayGroups.takeLast(10)
            if (groups.size < 2) return

            val chartBlockH = 128f
            ensureSpace(chartBlockH + 34f)
            drawSectionHeader(
                title = "Evolução diária",
                subtitle = if (report.dayGroups.size > 10) "Últimos 10 dias com gastos" else "${groups.size} dias com gastos"
            )

            val c = canvas!!
            val boxRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + chartBlockH)
            fillPaint.color = COLOR_SURFACE
            c.drawRoundRect(boxRect, 10f, 10f, fillPaint)
            strokePaint.color = COLOR_BORDER
            strokePaint.strokeWidth = 0.7f
            c.drawRoundRect(boxRect, 10f, 10f, strokePaint)

            val maxDay = groups.maxOf { it.totalCents }.coerceAtLeast(1L)
            val innerLeft = MARGIN + 14f
            val innerW = CONTENT_WIDTH - 28f
            val slotW = innerW / groups.size
            val barW = minOf(slotW * 0.56f, 34f)
            val barBottom = y + chartBlockH - 24f
            val barMaxH = 74f

            groups.forEachIndexed { idx, group ->
                val cx = innerLeft + idx * slotW + slotW / 2f
                val ratio = group.totalCents.toFloat() / maxDay.toFloat()
                val h = max(barMaxH * ratio, 5f)
                val isPeak = group.totalCents == maxDay

                fillPaint.color = if (isPeak) COLOR_PRIMARY else Color.parseColor("#7EB7AE")
                c.drawRoundRect(
                    RectF(cx - barW / 2f, barBottom - h, cx + barW / 2f, barBottom),
                    4f,
                    4f,
                    fillPaint
                )

                val valLabel = compactMoney(group.totalCents)
                c.drawText(
                    valLabel,
                    cx,
                    barBottom - h - 5f,
                    textPaint(7.6f, if (isPeak) COLOR_PRIMARY else COLOR_MUTED, bold = isPeak, align = Paint.Align.CENTER)
                )

                c.drawText(
                    group.date.format(shortDayFmt),
                    cx,
                    y + chartBlockH - 9f,
                    textPaint(8f, COLOR_MUTED, align = Paint.Align.CENTER)
                )
            }

            y += chartBlockH + 16f
        }

        private fun drawRouteSection() {
            val route = report.trip.route
            if (!route.hasAnyPoint) return

            val lines = buildList {
                val outboundPoints = buildList {
                    route.origin?.let { add(it.name) }
                    route.outboundStops.forEach { add(it.name) }
                    route.destination?.let { add(it.name) }
                }
                if (outboundPoints.isNotEmpty()) {
                    add("Ida: ${outboundPoints.joinToString(" → ")}")
                }
                if (route.isRoundTrip && route.hasCompleteRoute) {
                    val returnPoints = buildList {
                        route.destination?.let { add(it.name) }
                        route.effectiveReturnStops.forEach { add(it.name) }
                        route.origin?.let { add(it.name) }
                    }
                    add("Volta: ${returnPoints.joinToString(" → ")}")
                }
                val metrics = buildList {
                    route.totalDistanceMeters?.let { add("Distância total: ${TripRouteClient.formatDistance(it)}") }
                    route.totalDurationSeconds?.let { add("Tempo estimado: ${TripRouteClient.formatDuration(it)}") }
                }
                if (metrics.isNotEmpty()) add(metrics.joinToString("  ·  "))
            }
            if (lines.isEmpty()) return

            val p = textPaint(9.2f, COLOR_INK)
            val wrappedAll = lines.flatMap { wrapText(it, p, CONTENT_WIDTH - 24f) }
            val boxH = wrappedAll.size * 14f + 20f

            ensureSpace(boxH + 38f)
            drawSectionHeader(
                title = "Roteiro da viagem",
                subtitle = if (route.isRoundTrip) "Trajeto de ida e volta" else "Trajeto somente ida"
            )

            val c = canvas!!
            val rect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + boxH)
            fillPaint.color = COLOR_SURFACE
            c.drawRoundRect(rect, 10f, 10f, fillPaint)
            strokePaint.color = COLOR_BORDER
            strokePaint.strokeWidth = 0.7f
            c.drawRoundRect(rect, 10f, 10f, strokePaint)

            var ly = y + 17f
            wrappedAll.forEachIndexed { idx, line ->
                val isLastMetrics = idx == wrappedAll.lastIndex && line.startsWith("Distância total")
                c.drawText(
                    line,
                    MARGIN + 12f,
                    ly,
                    textPaint(9.2f, if (isLastMetrics) COLOR_PRIMARY else COLOR_INK, bold = isLastMetrics)
                )
                ly += 14f
            }
            y += boxH + 16f
        }

        private fun drawParticipantBalancesTable() {
            val balances = report.summary.participantBalances
            if (balances.isEmpty()) return

            ensureSpace(64f)
            drawSectionHeader("Saldo por participante")

            val colName = MARGIN + 10f
            val colPaid = MARGIN + 245f
            val colShare = MARGIN + 335f
            val colSettled = MARGIN + 425f
            val colNet = PAGE_WIDTH - MARGIN - 10f

            // Table header
            val c = canvas!!
            fillPaint.color = COLOR_PRIMARY_SOFT
            c.drawRoundRect(RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 22f), 6f, 6f, fillPaint)
            val hp = textPaint(8.5f, COLOR_PRIMARY, bold = true)
            val hpR = textPaint(8.5f, COLOR_PRIMARY, bold = true, align = Paint.Align.RIGHT)
            c.drawText("Participante", colName, y + 14.5f, hp)
            c.drawText("Pagou", colPaid, y + 14.5f, hpR)
            c.drawText("Cota", colShare, y + 14.5f, hpR)
            c.drawText("Acertos", colSettled, y + 14.5f, hpR)
            c.drawText("Saldo", colNet, y + 14.5f, hpR)
            y += 24f

            balances.forEachIndexed { idx, bal ->
                ensureSpace(24f)
                val rc = canvas!!
                if (idx % 2 == 1) {
                    fillPaint.color = COLOR_SURFACE
                    rc.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 22f, fillPaint)
                }
                val nameStr = if (bal.participant.isCurrentUser) "${bal.participant.name} (você)" else bal.participant.name
                val namePaint = textPaint(9.2f, COLOR_INK, bold = bal.participant.isCurrentUser)
                rc.drawText(truncateToWidth(nameStr, namePaint, 140f), colName, y + 14.5f, namePaint)

                val numR = textPaint(9f, COLOR_INK, align = Paint.Align.RIGHT)
                rc.drawText(Formatters.currency(bal.paidCents, currency), colPaid, y + 14.5f, numR)
                rc.drawText(Formatters.currency(bal.shareCents, currency), colShare, y + 14.5f, numR)

                val settledNet = bal.settledOutCents - bal.settledInCents
                val settledStr = if (settledNet == 0L) "—" else Formatters.currency(settledNet, currency, showPlusSign = true)
                rc.drawText(settledStr, colSettled, y + 14.5f, textPaint(8.8f, COLOR_MUTED, align = Paint.Align.RIGHT))

                val netColor = when {
                    bal.netCents > 0L -> COLOR_POSITIVE
                    bal.netCents < 0L -> COLOR_NEGATIVE
                    else -> COLOR_MUTED
                }
                rc.drawText(
                    Formatters.currency(bal.netCents, currency, showPlusSign = true),
                    colNet,
                    y + 14.5f,
                    textPaint(9.2f, netColor, bold = true, align = Paint.Align.RIGHT)
                )
                y += 22f
            }

            strokePaint.color = COLOR_BORDER
            strokePaint.strokeWidth = 0.7f
            canvas!!.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, strokePaint)
            y += 16f
        }

        private fun drawSettlementsSection() {
            val transfers = report.summary.settlements
            ensureSpace(58f)
            drawSectionHeader("Acerto de contas (Quem paga quem)")

            if (transfers.isEmpty()) {
                val c = canvas!!
                val rect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 32f)
                fillPaint.color = COLOR_PRIMARY_SOFT
                c.drawRoundRect(rect, 8f, 8f, fillPaint)
                c.drawText(
                    "✓  Todas as contas compartilhadas estão equilibradas.",
                    MARGIN + 14f,
                    y + 19.5f,
                    textPaint(9.8f, COLOR_POSITIVE, bold = true)
                )
                y += 46f
                return
            }

            transfers.forEach { t ->
                val hasPix = t.to.pixKey.isNotBlank()
                val boxH = if (hasPix) 40f else 26f
                ensureSpace(boxH + 6f)
                val c = canvas!!
                val rect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + boxH)
                fillPaint.color = COLOR_SURFACE
                c.drawRoundRect(rect, 8f, 8f, fillPaint)
                strokePaint.color = COLOR_BORDER
                strokePaint.strokeWidth = 0.7f
                c.drawRoundRect(rect, 8f, 8f, strokePaint)

                c.drawText(
                    "${t.from.name}  →  ${t.to.name}",
                    MARGIN + 12f,
                    y + 16.5f,
                    textPaint(9.6f, COLOR_INK, bold = true)
                )
                c.drawText(
                    Formatters.currency(t.amountCents, currency),
                    PAGE_WIDTH - MARGIN - 12f,
                    y + 16.5f,
                    textPaint(10f, COLOR_PRIMARY, bold = true, align = Paint.Align.RIGHT)
                )
                if (hasPix) {
                    val pixType = com.leandromeda.rumo.domain.logic.PixKeyHelper.typeLabelPt(t.to.pixKey)
                    val pixPaint = textPaint(8.3f, COLOR_MUTED)
                    c.drawText(
                        truncateToWidth("Chave PIX ($pixType): ${t.to.pixKey}", pixPaint, CONTENT_WIDTH - 24f),
                        MARGIN + 12f,
                        y + 31.5f,
                        pixPaint
                    )
                }
                y += boxH + 5f
            }
            y += 10f
        }

        private fun drawRecordedSettlementsHistory() {
            val records = report.recordedSettlements
            if (records.isEmpty()) return

            ensureSpace(56f)
            drawSectionHeader(
                title = "Histórico de acertos registrados (${records.size})",
                subtitle = "Pagamentos (PIX / acertos) já abatidos dos saldos acima"
            )

            records.forEach { rec ->
                ensureSpace(26f)
                val c = canvas!!
                val fromName = report.participantById[rec.fromParticipantId]?.name ?: "Participante"
                val toName = report.participantById[rec.toParticipantId]?.name ?: "Participante"
                val meta = listOfNotNull(
                    rec.note.takeIf { it.isNotBlank() },
                    Formatters.dateTime(rec.settledAt)
                ).joinToString(" · ")

                c.drawText("$fromName → $toName", MARGIN + 8f, y + 11f, textPaint(9.2f, COLOR_INK, bold = true))
                c.drawText(meta, MARGIN + 8f, y + 21f, textPaint(8f, COLOR_MUTED))
                c.drawText(
                    Formatters.currency(rec.amountCents, currency),
                    PAGE_WIDTH - MARGIN - 8f,
                    y + 14f,
                    textPaint(9.4f, COLOR_POSITIVE, bold = true, align = Paint.Align.RIGHT)
                )
                strokePaint.color = COLOR_BORDER
                strokePaint.strokeWidth = 0.5f
                c.drawLine(MARGIN, y + 25f, PAGE_WIDTH - MARGIN, y + 25f, strokePaint)
                y += 28f
            }
            y += 12f
        }

        private fun drawExpensesLedger() {
            if (report.dayGroups.isEmpty()) return

            ensureSpace(64f)
            drawSectionHeader(
                title = "Extrato detalhado de gastos",
                subtitle = "${report.includedExpenses.size} ${if (report.includedExpenses.size == 1) "lançamento" else "lançamentos"} organizados por dia"
            )

            report.dayGroups.forEach { group ->
                ensureSpace(56f)
                val c = canvas!!
                // Day header bar
                val barRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 22f)
                fillPaint.color = COLOR_PRIMARY_SOFT
                c.drawRoundRect(barRect, 6f, 6f, fillPaint)
                val countLabel = "${group.expenses.size} ${if (group.expenses.size == 1) "gasto" else "gastos"}"
                c.drawText(
                    "${group.label}  ·  $countLabel",
                    MARGIN + 10f,
                    y + 14.5f,
                    textPaint(9.2f, COLOR_PRIMARY, bold = true)
                )
                c.drawText(
                    Formatters.currency(group.totalCents, currency),
                    PAGE_WIDTH - MARGIN - 10f,
                    y + 14.5f,
                    textPaint(9.2f, COLOR_PRIMARY, bold = true, align = Paint.Align.RIGHT)
                )
                y += 27f

                group.expenses.forEach { exp ->
                    drawExpenseBlock(exp)
                }
                y += 8f
            }
        }

        private fun drawExpenseBlock(exp: Expense) {
            val titlePaint = textPaint(9.8f, COLOR_INK, bold = true)
            val subPaint = textPaint(8.3f, COLOR_MUTED)
            val detailPaint = textPaint(8.2f, COLOR_INK)

            val payerMeta = buildPayerSummary(exp)
            val fuelLine = exp.fuelLog?.let { log ->
                val units = FuelCostCalculator.formatUnitsPt(BigDecimal.valueOf(log.estimatedUnits), log.fuelType)
                val price = Formatters.currency(log.fuelPriceCentsPerUnit, currency)
                "Combustível: ${FuelCostCalculator.formatCompactBadge(log)} · $price/${log.fuelType.unitLabel} · $units"
            }
            val noteLines = if (exp.notes.isNotBlank()) {
                wrapText("Obs.: ${exp.notes}", subPaint, CONTENT_WIDTH - 24f)
            } else emptyList()

            val receiptUrlLines = if (!exp.receiptUrl.isNullOrBlank()) {
                wrapText("Nota SEFAZ: ${exp.receiptUrl}", subPaint, CONTENT_WIDTH - 24f).take(2)
            } else emptyList()

            val itemLines = exp.receiptItems.map { item ->
                val discSuffix = if (item.discountCents > 0L) {
                    " (desc. -${Formatters.currency(item.discountCents, currency)})"
                } else ""
                "• ${item.name}$discSuffix" to Formatters.currency(item.amountCents, currency)
            }

            // Compute exact block height to avoid awkward mid-expense page splits
            val baseH = 30f +
                (if (fuelLine != null) 13f else 0f) +
                noteLines.size * 11.5f +
                receiptUrlLines.size * 11.5f +
                itemLines.size * 12f +
                (if (itemLines.isNotEmpty()) 5f else 0f) +
                8f

            if (baseH < SAFE_BOTTOM - MARGIN - 40f) {
                ensureSpace(baseH)
            } else {
                ensureSpace(46f)
            }

            val c = canvas!!
            val catColor = categoryColorInt(exp.category)

            // Category dot + Title + Amount
            fillPaint.color = catColor
            c.drawCircle(MARGIN + 6f, y + 8f, 3.6f, fillPaint)

            val visTag = if (exp.visibility == ExpenseVisibility.PRIVATE) " [Particular]" else ""
            val titleDisplay = "${exp.title}$visTag"
            c.drawText(
                truncateToWidth(titleDisplay, titlePaint, CONTENT_WIDTH - 108f),
                MARGIN + 15f,
                y + 11f,
                titlePaint
            )
            c.drawText(
                Formatters.currency(exp.amountCents, currency),
                PAGE_WIDTH - MARGIN - 6f,
                y + 11f,
                textPaint(10f, if (exp.visibility == ExpenseVisibility.PRIVATE) COLOR_ACCENT else COLOR_INK, bold = true, align = Paint.Align.RIGHT)
            )

            // Category + payer/split + time
            val subLine = "${exp.category.labelPt} · $payerMeta · ${Formatters.dateTime(exp.spentAt)}"
            c.drawText(
                truncateToWidth(subLine, subPaint, CONTENT_WIDTH - 22f),
                MARGIN + 15f,
                y + 23f,
                subPaint
            )
            y += 28f

            if (fuelLine != null) {
                ensureSpace(14f)
                canvas!!.drawText(
                    truncateToWidth(fuelLine, detailPaint, CONTENT_WIDTH - 24f),
                    MARGIN + 15f,
                    y + 8f,
                    textPaint(8.2f, COLOR_PRIMARY)
                )
                y += 13f
            }

            noteLines.forEach { line ->
                ensureSpace(13f)
                canvas!!.drawText(line, MARGIN + 15f, y + 8f, subPaint)
                y += 11.5f
            }

            if (itemLines.isNotEmpty()) {
                y += 2f
                itemLines.forEach { (leftText, rightPrice) ->
                    ensureSpace(13f)
                    val ic = canvas!!
                    ic.drawText(
                        truncateToWidth(leftText, detailPaint, CONTENT_WIDTH - 95f),
                        MARGIN + 22f,
                        y + 8.5f,
                        detailPaint
                    )
                    ic.drawText(
                        rightPrice,
                        PAGE_WIDTH - MARGIN - 10f,
                        y + 8.5f,
                        textPaint(8.2f, COLOR_MUTED, align = Paint.Align.RIGHT)
                    )
                    y += 12f
                }
                y += 2f
            }

            receiptUrlLines.forEach { line ->
                ensureSpace(13f)
                canvas!!.drawText(line, MARGIN + 15f, y + 8f, textPaint(7.6f, COLOR_PRIMARY))
                y += 11.5f
            }

            strokePaint.color = COLOR_BORDER
            strokePaint.strokeWidth = 0.5f
            canvas!!.drawLine(MARGIN + 12f, y + 3f, PAGE_WIDTH - MARGIN, y + 3f, strokePaint)
            y += 8f
        }

        private fun buildPayerSummary(exp: Expense): String {
            if (exp.visibility == ExpenseVisibility.PRIVATE) return "Gasto particular"
            val activeSplitCount = exp.splitParticipantIds
                .count { it in report.participantById }
                .takeIf { it > 0 }
                ?: report.participants.size.coerceAtLeast(1)

            if (ExpensePayer.isPaidByAllEqually(exp.paidByParticipantId)) {
                return if (activeSplitCount <= 2) "Ambos pagaram · Quitado" else "Todos pagaram ($activeSplitCount) · Quitado"
            }
            val payerName = report.participantById[exp.paidByParticipantId]?.name ?: "Participante"
            val peopleLabel = if (activeSplitCount == 1) "1 pessoa" else "$activeSplitCount pessoas"
            return "Pago por $payerName · $peopleLabel"
        }

        private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
            val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) return emptyList()
            val lines = mutableListOf<String>()
            var current = StringBuilder()
            for (word in words) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = StringBuilder(candidate)
                } else {
                    if (current.isNotEmpty()) {
                        lines += current.toString()
                        current = StringBuilder()
                    }
                    if (paint.measureText(word) <= maxWidth) {
                        current.append(word)
                    } else {
                        // Break very long tokens (e.g. SEFAZ URLs) cleanly across lines
                        var chunk = StringBuilder()
                        for (ch in word) {
                            if (paint.measureText(chunk.toString() + ch) > maxWidth && chunk.isNotEmpty()) {
                                lines += chunk.toString()
                                chunk = StringBuilder()
                            }
                            chunk.append(ch)
                        }
                        if (chunk.isNotEmpty()) current = chunk
                    }
                }
            }
            if (current.isNotEmpty()) lines += current.toString()
            return lines
        }

        private fun truncateToWidth(text: String, paint: Paint, maxWidth: Float): String {
            if (paint.measureText(text) <= maxWidth) return text
            val ellipsis = "…"
            var end = text.length
            while (end > 1 && paint.measureText(text.substring(0, end) + ellipsis) > maxWidth) {
                end--
            }
            return text.substring(0, end) + ellipsis
        }

        private fun compactMoney(cents: Long): String {
            val units = cents / 100.0
            return when {
                units >= 1000.0 -> String.format(ptBr, "%.1fk", units / 1000.0)
                else -> String.format(ptBr, "%.0f", units)
            }
        }
    }
}
