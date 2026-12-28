package com.leandromeda.rumo

import com.leandromeda.rumo.receipt.NfceQrClient
import com.leandromeda.rumo.receipt.OcrLineBox
import com.leandromeda.rumo.receipt.QrReceiptResult
import com.leandromeda.rumo.receipt.ReceiptParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptParserTest {

    @Test
    fun parseBrazilianSupermarketNfce_keepsOriginalItemsAndPayableTotalWithoutProportionalFooterDiscount() {
        val sampleReceipt = """
            SUPERMERCADO PRAIA SUL LTDA
            CNPJ: 12.345.678/0001-99
            DANFE NFC-e - Documento Auxiliar
            001 7891000100103 AGUA MINERAL 1,5L
            2 UN X 3,50                 7,00
            002 7894900011517 REFRIGERANTE LATA
            3 UN X 4,50                13,50
            003 QUEIJO PRATO 0,450 KG  29,50
            QTD. TOTAL DE ITENS            3
            VALOR TOTAL R$             50,00
            DESCONTO R$                -5,00
            VALOR A PAGAR R$           45,00
            CARTAO DE CREDITO          45,00
            Tributos Totais Incidentes: 8,12
        """.trimIndent()

        val parsed = ReceiptParser.parseFromText(sampleReceipt)

        // Payable total is R$ 45,00, while each item keeps its exact original receipt price (no proportional spread)
        assertEquals(4_500L, parsed.totalCents)
        assertEquals(0L, parsed.totalDiscountCents)
        assertEquals(3, parsed.items.size)
        assertEquals("Agua mineral 1,5l", parsed.items[0].name)
        assertEquals(700L, parsed.items[0].amountCents)
        assertEquals(0L, parsed.items[0].discountCents)
        assertEquals("Refrigerante lata", parsed.items[1].name)
        assertEquals(1_350L, parsed.items[1].amountCents)
        assertEquals(0L, parsed.items[1].discountCents)
        assertEquals("Queijo prato", parsed.items[2].name)
        assertEquals(2_950L, parsed.items[2].amountCents)
        assertEquals(0L, parsed.items[2].discountCents)
    }

    @Test
    fun ocrDiscount_onlyAppliesMinusPrecededValuesAndNeverUsesNetTotalAsDiscount() {
        val sampleReceipt = """
            MERCADO SANTA CATARINA LTDA
            001 CAFE TORRADO 500G          24,90
            DESCONTO ITEM         -4,90    20,00
            002 LEITE INTEGRAL 1L          25,00
            CLUBE FIDELIDADE               -5,00
            003 QUEIJO MINAS               18,00
            DESCONTO SEM SINAL              3,00
            004 PAO FRANCES                10,00
            -1,50                           8,50
            VALOR A PAGAR R$               66,50
        """.trimIndent()

        val parsed = ReceiptParser.parseFromText(sampleReceipt)

        assertEquals(6_650L, parsed.totalCents)
        assertEquals(4, parsed.items.size)
        // Item 1: discount is -4,90, net is 20,00 (must NOT treat 20,00 as discount!)
        assertEquals(2_000L, parsed.items[0].amountCents)
        assertEquals(490L, parsed.items[0].discountCents)
        // Item 2: discount is -5,00 -> net 20,00
        assertEquals(2_000L, parsed.items[1].amountCents)
        assertEquals(500L, parsed.items[1].discountCents)
        // Item 3: "DESCONTO SEM SINAL 3,00" has NO minus sign -> NOT applied as discount
        assertEquals(1_800L, parsed.items[2].amountCents)
        assertEquals(0L, parsed.items[2].discountCents)
        // Item 4: "-1,50  8,50" -> discount 1,50, net 8,50
        assertEquals(850L, parsed.items[3].amountCents)
        assertEquals(150L, parsed.items[3].discountCents)
        assertEquals(6_650L, parsed.items.sumOf { it.amountCents })
    }

    @Test
    fun ocrInlineDiscount_handlesMinusBeforeNetAndTrailingMinus() {
        val sampleReceipt = """
            FARMACIA CENTRAL
            001 PROTETOR SOLAR FPS50  80,00  -10,00  70,00
            002 VITAMINA C
            2 UN X 15,00  DESC -3,00  27,00
            003 SHAMPOO PROMO  25,00  -5,00
            004 SABONETE  12,00  −2,00
            VALOR A PAGAR R$  127,00
        """.trimIndent()

        val parsed = ReceiptParser.parseFromText(sampleReceipt)

        assertEquals(12_700L, parsed.totalCents)
        assertEquals(4, parsed.items.size)
        assertEquals(7_000L, parsed.items[0].amountCents)
        assertEquals(1_000L, parsed.items[0].discountCents)
        assertEquals(2_700L, parsed.items[1].amountCents)
        assertEquals(300L, parsed.items[1].discountCents)
        assertEquals(2_000L, parsed.items[2].amountCents)
        assertEquals(500L, parsed.items[2].discountCents)
        // Unicode minus sign (−) also recognized
        assertEquals(1_000L, parsed.items[3].amountCents)
        assertEquals(200L, parsed.items[3].discountCents)
    }

    @Test
    fun ocrDiscount_alreadyNetItemLines_doesNotDoubleSubtractAgainstExplicitTotal() {
        val sampleReceipt = """
            MERCADO CENTRAL
            001 CARNE BOVINA   40,00
            DESCONTO           -5,00
            002 REFRIGERANTE   10,00
            VALOR A PAGAR R$   50,00
        """.trimIndent()

        val parsed = ReceiptParser.parseFromText(sampleReceipt)

        // Because 40,00 + 10,00 already matches explicit total 50,00, 40,00 was already net
        assertEquals(5_000L, parsed.totalCents)
        assertEquals(4_000L, parsed.items[0].amountCents)
        assertEquals(500L, parsed.items[0].discountCents)
        assertEquals(1_000L, parsed.items[1].amountCents)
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
    fun satPipeQr_rejectsNfceUrlAndDoesNotReturnOneReal() {
        val scNfceUrl = "https://sat.sef.sc.gov.br/nfce/consulta?p=42261212345678000199650010000123451123456789|2|1|1|A1B2C3D4E5F6"
        assertNull(NfceQrClient.parseSatPipeQr(scNfceUrl))
    }

    @Test
    fun nfceHtmlParser_ignoresItemCountOneInTotalNotaAndParsesRealTotal() {
        val sampleHtml = """
            <html><body>
              <div id="u20" class="txtTopo">SUPERMERCADO ROSA MAR LTDA</div>
              <table id="tabResult">
                <tr id="Item + 1">
                  <td><span class="txtTit">AGUA MINERAL 1,5L</span></td>
                  <td><span class="valor">6,00</span></td>
                </tr>
                <tr id="Item + 2">
                  <td><span class="txtTit">QUEIJO MINAS FRESCAL</span></td>
                  <td><span class="valor">24,00</span></td>
                </tr>
              </table>
              <div id="totalNota">
                <div id="linhaTotal"><label>Qtd. total de itens:</label><span class="totalNumb">1</span></div>
                <div id="linhaTotal"><label>Valor total R$:</label><span class="totalNumb">30,00</span></div>
                <div id="linhaTotal"><label>Descontos R$:</label><span class="totalNumb">3,00</span></div>
                <div id="linhaTotal"><label>Valor a pagar R$:</label><span class="totalNumb txtMax">27,00</span></div>
              </div>
              <div>Emissão: 27/12/2026 18:45:10</div>
            </body></html>
        """.trimIndent()

        val result = NfceQrClient.parseNfceHtml(sampleHtml)
        assertTrue(result is QrReceiptResult.Success)
        val receipt = (result as QrReceiptResult.Success).receipt
        assertEquals("Supermercado rosa mar ltda", receipt.merchantName)
        // Uses actual Valor a pagar (27,00) while keeping original item prices (6,00 and 24,00) untouched
        assertEquals(2_700L, receipt.totalCents)
        assertEquals(0L, receipt.totalDiscountCents)
        assertEquals(2, receipt.items.size)
        assertEquals(600L, receipt.items[0].amountCents)
        assertEquals(0L, receipt.items[0].discountCents)
        assertEquals(2_400L, receipt.items[1].amountCents)
        assertEquals(0L, receipt.items[1].discountCents)
        assertNotNull(receipt.spentAtMillis)
    }

    @Test
    fun satOfflineQr_parsesExactTotalAndTimestamp() {
        val qr = "35261212345678000199590001234567890123456789|20261227193000|148.50|12345678901|abc123=="
        val parsed = NfceQrClient.parseSatPipeQr(qr)
        assertNotNull(parsed)
        assertEquals(14_850L, parsed!!.totalCents)
        assertNotNull(parsed.spentAtMillis)
    }

    @Test
    fun nfceHtmlParser_detectsVerificationGateEvenWithScriptNumbers() {
        val scUrl = "https://sat.sef.sc.gov.br/nfce/consulta?p=42261212345678000199650010000123451123456789|2|1|1|HASH"
        val captchaHtml = """
            <html>
              <head><style>.box { opacity: 1.00; }</style></head>
              <body>
                <script>var apiVersion = 1.00;</script>
                <div class="g-recaptcha" data-sitekey="abc"></div>
                <p>Marque Não sou um robô para consultar a nota fiscal</p>
              </body>
            </html>
        """.trimIndent()
        val result = NfceQrClient.parseNfceHtml(captchaHtml, sourceUrl = scUrl)
        assertTrue(result is QrReceiptResult.VerificationRequired)
        assertEquals(scUrl, (result as QrReceiptResult.VerificationRequired).url)
    }
}
