package com.leandromeda.rumo

import com.leandromeda.rumo.receipt.NfceQrClient
import com.leandromeda.rumo.receipt.OcrLineBox
import com.leandromeda.rumo.receipt.QrReceiptResult
import com.leandromeda.rumo.receipt.ReceiptParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptParserTest {

    @Test
    fun parseBrazilianSupermarketNfce_extractsTwoLineItemsAndProportionalFooterDiscount() {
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
        assertEquals(390L, parsed.totalDiscountCents)
        assertEquals(3, parsed.items.size)
        // Proportional discount distributed across items so they sum exactly to R$ 120,00
        assertEquals(12_000L, parsed.items.sumOf { it.amountCents })
        assertEquals(390L, parsed.items.sumOf { it.discountCents })
        assertEquals("Cerveja heineken 600ml", parsed.items[0].name)
        assertEquals("Queijo prato", parsed.items[1].name)
        assertEquals("Carvao vegetal 5kg", parsed.items[2].name)
    }

    @Test
    fun parsePerItemDiscountLines_subtractsFromImmediatelyPrecedingItem() {
        val sampleReceipt = """
            SUPERMERCADO BISTEK LTDA
            001 CERVEJA ARTESANAL 600ML  24,90
            DESCONTO ITEM  -4,90
            002 CAFE PILAO 500G  25,00
            CLUBE FIDELIDADE  -5,00
            003 PAO FRANCES  10,00
            VALOR TOTAL R$  59,90
            DESCONTO R$  9,90
            VALOR A PAGAR R$  50,00
        """.trimIndent()

        val parsed = ReceiptParser.parseFromText(sampleReceipt)

        assertEquals(5_000L, parsed.totalCents)
        assertEquals(3, parsed.items.size)
        assertEquals(2_000L, parsed.items[0].amountCents)
        assertEquals(490L, parsed.items[0].discountCents)
        assertEquals(2_000L, parsed.items[1].amountCents)
        assertEquals(500L, parsed.items[1].discountCents)
        assertEquals(1_000L, parsed.items[2].amountCents)
        assertEquals(0L, parsed.items[2].discountCents)
        // Must NOT double-subtract footer discount since per-item discounts already applied
        assertEquals(5_000L, parsed.items.sumOf { it.amountCents })
    }

    @Test
    fun parseInlineDiscount_handlesTrailingDescAndAlreadyNetTotal() {
        val sampleReceipt = """
            FARMACIA CENTRAL
            001 PROTETOR SOLAR FPS50  80,00  DESC 10,00
            002 VITAMINA C
            2 UN X 15,00  DESC 3,00  27,00
            003 SHAMPOO PROMO  25,00  DESC 5,00
            VALOR A PAGAR R$  117,00
        """.trimIndent()

        val parsed = ReceiptParser.parseFromText(sampleReceipt)

        assertEquals(11_700L, parsed.totalCents)
        assertEquals(3, parsed.items.size)
        assertEquals(7_000L, parsed.items[0].amountCents)
        assertEquals(1_000L, parsed.items[0].discountCents)
        assertEquals(2_700L, parsed.items[1].amountCents)
        assertEquals(300L, parsed.items[1].discountCents)
        assertEquals(2_000L, parsed.items[2].amountCents)
        assertEquals(500L, parsed.items[2].discountCents)
    }

    @Test
    fun parseFromSpatialBoxes_reconstructsSplitLeftAndRightColumns() {
        val boxes = listOf(
            OcrLineBox("PICANHA NA CHAPA", left = 20, top = 100, right = 300, bottom = 130),
            OcrLineBox("149,90", left = 480, top = 102, right = 580, bottom = 132),
            OcrLineBox("SUCO DE LARANJA", left = 22, top = 150, right = 290, bottom = 180),
            OcrLineBox("14,00", left = 490, top = 148, right = 580, bottom = 178),
            OcrLineBox("TOTAL A PAGAR", left = 20, top = 210, right = 260, bottom = 242),
            OcrLineBox("R$ 163,90", left = 450, top = 212, right = 580, bottom = 242)
        )

        val parsed = ReceiptParser.parseFromBoxes(boxes)
        assertEquals(16_390L, parsed.totalCents)
        assertEquals(2, parsed.items.size)
        assertTrue(parsed.items.any { it.name == "Picanha na chapa" && it.amountCents == 14_990L })
        assertTrue(parsed.items.any { it.name == "Suco de laranja" && it.amountCents == 1_400L })
    }

    @Test
    fun nfceHtmlParser_parsesStandardSefazHtmlWithDiscountAndDate() {
        val sampleHtml = """
            <html><body>
              <div id="u20" class="txtTopo">SUPERMERCADO ROSA MAR LTDA</div>
              <table id="tabResult">
                <tr id="Item + 1">
                  <td><span class="txtTit">AGUA MINERAL 1,5L</span></td>
                  <td><span class="valor">6,00</span></td>
                </tr>
                <tr id="Item + 2">
                  <td><span class="txtTit">PICANHA BOVINA KG</span></td>
                  <td><span class="valor">94,00</span></td>
                </tr>
              </table>
              <div id="totalNota">
                <div id="linhaTotal"><label>Valor total R$:</label><span class="totalNumb">100,00</span></div>
                <div id="linhaTotal"><label>Descontos R$:</label><span class="totalNumb">10,00</span></div>
                <div id="linhaTotal"><label>Valor a pagar R$:</label><span class="totalNumb txtMax">90,00</span></div>
              </div>
              <div>Emissão: 26/12/2026 18:45:00</div>
            </body></html>
        """.trimIndent()

        val result = NfceQrClient.parseNfceHtml(sampleHtml)
        assertTrue(result is QrReceiptResult.Success)
        val receipt = (result as QrReceiptResult.Success).receipt

        assertEquals("Supermercado rosa mar ltda", receipt.merchantName)
        assertEquals(9_000L, receipt.totalCents)
        assertEquals(1_000L, receipt.totalDiscountCents)
        assertEquals(2, receipt.items.size)
        assertEquals(9_000L, receipt.items.sumOf { it.amountCents })
        assertNotNull(receipt.spentAtMillis)
    }

    @Test
    fun satPipeQr_parsesOfflineTotalAndDate() {
        val qr = "35261212345678000199590001234567890123456789|20261227193000|148.50|12345678901|abc123sig=="
        val parsed = NfceQrClient.parseSatPipeQr(qr)
        assertNotNull(parsed)
        assertEquals(14_850L, parsed!!.totalCents)
        assertNotNull(parsed.spentAtMillis)
    }

    @Test
    fun nfceHtmlParser_detectsCaptchaCleanlyWithoutBypass() {
        val captchaHtml = """<html><body><div class="g-recaptcha"></div><p>Não sou um robô</p></body></html>"""
        val result = NfceQrClient.parseNfceHtml(captchaHtml)
        assertTrue(result is QrReceiptResult.CaptchaRequired)
    }
}
