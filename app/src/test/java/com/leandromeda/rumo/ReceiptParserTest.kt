package com.leandromeda.rumo

import com.leandromeda.rumo.receipt.OcrLineBox
import com.leandromeda.rumo.receipt.ReceiptParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptParserTest {

    @Test
    fun parseBrazilianSupermarketNfce_extractsTwoLineItemsAndTotal() {
        val sampleReceipt = """
            SUPERMERCADO PRAIA DO ROSA LTDA
            CNPJ: 12.345.678/0001-99
            DANFE NFC-E - DOCUMENTO AUXILIAR
            001 7891234567890 CERVEJA HEINEKEN 600ML
            6 UN X 12,50  75,00
            002 7899876543210 QUEIJO PRATO KG
            0,400 KG X 50,00  20,00
            003 CARVAO VEGETAL 5KG  28,90
            QTD. TOTAL DE ITENS  3
            VALOR TOTAL R$  123,90
            DESCONTO R$  3,90
            VALOR A PAGAR R$  120,00
            CARTAO DE CREDITO  120,00
            TRIB. APROX R$ 18,50
        """.trimIndent()

        val parsed = ReceiptParser.parseFromText(sampleReceipt)

        assertEquals(12_000L, parsed.totalCents)
        assertEquals(3, parsed.items.size)
        assertEquals("Cerveja heineken 600ml", parsed.items[0].name)
        assertEquals(7_500L, parsed.items[0].amountCents)
        assertEquals("Queijo prato", parsed.items[1].name)
        assertEquals(2_000L, parsed.items[1].amountCents)
        assertEquals("Carvao vegetal 5kg", parsed.items[2].name)
        assertEquals(2_890L, parsed.items[2].amountCents)
    }

    @Test
    fun parseFromSpatialBoxes_reconstructsSplitLeftAndRightColumns() {
        val boxes = listOf(
            // Row 1: split into left and right columns
            OcrLineBox("PICANHA NA CHAPA", left = 20, top = 100, right = 300, bottom = 130),
            OcrLineBox("149,90", left = 480, top = 102, right = 580, bottom = 132),
            // Row 2
            OcrLineBox("SUCO DE LARANJA", left = 22, top = 150, right = 290, bottom = 180),
            OcrLineBox("14,00", left = 490, top = 148, right = 580, bottom = 178),
            // Total Row
            OcrLineBox("TOTAL A PAGAR", left = 20, top = 210, right = 260, bottom = 242),
            OcrLineBox("R$ 163,90", left = 450, top = 212, right = 580, bottom = 242)
        )

        val parsed = ReceiptParser.parseFromBoxes(boxes)
        assertEquals(16_390L, parsed.totalCents)
        assertEquals(2, parsed.items.size)
        assertTrue(parsed.items.any { it.name == "Picanha na chapa" && it.amountCents == 14_990L })
        assertTrue(parsed.items.any { it.name == "Suco de laranja" && it.amountCents == 1_400L })
    }
}
