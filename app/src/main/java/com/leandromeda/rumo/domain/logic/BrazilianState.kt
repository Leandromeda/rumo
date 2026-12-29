package com.leandromeda.rumo.domain.logic

import com.leandromeda.rumo.domain.model.Trip
import java.text.Normalizer
import java.util.Locale

enum class BrazilianState(val uf: String, val fullName: String) {
    AC("AC", "Acre"),
    AL("AL", "Alagoas"),
    AP("AP", "Amapá"),
    AM("AM", "Amazonas"),
    BA("BA", "Bahia"),
    CE("CE", "Ceará"),
    DF("DF", "Distrito Federal"),
    ES("ES", "Espírito Santo"),
    GO("GO", "Goiás"),
    MA("MA", "Maranhão"),
    MT("MT", "Mato Grosso"),
    MS("MS", "Mato Grosso do Sul"),
    MG("MG", "Minas Gerais"),
    PA("PA", "Pará"),
    PB("PB", "Paraíba"),
    PR("PR", "Paraná"),
    PE("PE", "Pernambuco"),
    PI("PI", "Piauí"),
    RJ("RJ", "Rio de Janeiro"),
    RN("RN", "Rio Grande do Norte"),
    RS("RS", "Rio Grande do Sul"),
    RO("RO", "Rondônia"),
    RR("RR", "Roraima"),
    SC("SC", "Santa Catarina"),
    SP("SP", "São Paulo"),
    SE("SE", "Sergipe"),
    TO("TO", "Tocantins")
}

/**
 * Offline resolver that identifies a trip's Brazilian destination state (UF) from
 * route destination metadata, trip destination field, or trip title.
 */
object BrazilianStateResolver {

    private val byUf: Map<String, BrazilianState> =
        BrazilianState.entries.associateBy { it.uf }

    // Ordered longest-first so "mato grosso do sul" matches before "mato grosso", etc.
    private val normalizedStateNames: List<Pair<String, BrazilianState>> =
        BrazilianState.entries
            .map { normalize(it.fullName) to it }
            .sortedByDescending { it.first.length }

    // Major Brazilian capitals, cities, and popular travel destinations (normalized lowercase without accents)
    private val cityToState: List<Pair<String, BrazilianState>> = listOf(
        // Santa Catarina
        "florianopolis" to BrazilianState.SC,
        "floripa" to BrazilianState.SC,
        "balneario camboriu" to BrazilianState.SC,
        "camboriu" to BrazilianState.SC,
        "bombinhas" to BrazilianState.SC,
        "blumenau" to BrazilianState.SC,
        "joinville" to BrazilianState.SC,
        "pomerode" to BrazilianState.SC,
        "urubici" to BrazilianState.SC,
        "sao joaquim" to BrazilianState.SC,
        "garopaba" to BrazilianState.SC,
        "imbituba" to BrazilianState.SC,
        "praia do rosa" to BrazilianState.SC,
        "penha" to BrazilianState.SC,
        "beto carrero" to BrazilianState.SC,
        "itajai" to BrazilianState.SC,
        "navegantes" to BrazilianState.SC,
        "itapema" to BrazilianState.SC,
        "porto belo" to BrazilianState.SC,
        "chapeco" to BrazilianState.SC,
        "criciuma" to BrazilianState.SC,
        "lages" to BrazilianState.SC,
        "laguna" to BrazilianState.SC,
        "sao francisco do sul" to BrazilianState.SC,
        "governador celso ramos" to BrazilianState.SC,
        "guarda do embau" to BrazilianState.SC,
        "palhoca" to BrazilianState.SC,
        "sao jose" to BrazilianState.SC,
        "treze tilias" to BrazilianState.SC,
        // Rio Grande do Sul
        "porto alegre" to BrazilianState.RS,
        "gramado" to BrazilianState.RS,
        "canela" to BrazilianState.RS,
        "bento goncalves" to BrazilianState.RS,
        "garibaldi" to BrazilianState.RS,
        "caxias do sul" to BrazilianState.RS,
        "cambara do sul" to BrazilianState.RS,
        "nova petropolis" to BrazilianState.RS,
        "torres" to BrazilianState.RS,
        "capao da canoa" to BrazilianState.RS,
        "tramandai" to BrazilianState.RS,
        "pelotas" to BrazilianState.RS,
        "santa maria" to BrazilianState.RS,
        "serra gaucha" to BrazilianState.RS,
        // Paraná
        "curitiba" to BrazilianState.PR,
        "foz do iguacu" to BrazilianState.PR,
        "cataratas" to BrazilianState.PR,
        "morretes" to BrazilianState.PR,
        "antonina" to BrazilianState.PR,
        "ilha do mel" to BrazilianState.PR,
        "matinhos" to BrazilianState.PR,
        "guaratuba" to BrazilianState.PR,
        "paranagua" to BrazilianState.PR,
        "londrina" to BrazilianState.PR,
        "maringa" to BrazilianState.PR,
        "ponta grossa" to BrazilianState.PR,
        "cascavel" to BrazilianState.PR,
        // São Paulo
        "sao paulo" to BrazilianState.SP,
        "campos do jordao" to BrazilianState.SP,
        "ubatuba" to BrazilianState.SP,
        "ilhabela" to BrazilianState.SP,
        "sao sebastiao" to BrazilianState.SP,
        "maresias" to BrazilianState.SP,
        "guaruja" to BrazilianState.SP,
        "santos" to BrazilianState.SP,
        "bertioga" to BrazilianState.SP,
        "riviera de sao lourenco" to BrazilianState.SP,
        "caraguatatuba" to BrazilianState.SP,
        "praia grande" to BrazilianState.SP,
        "campinas" to BrazilianState.SP,
        "ribeirao preto" to BrazilianState.SP,
        "sorocaba" to BrazilianState.SP,
        "sao jose dos campos" to BrazilianState.SP,
        "aparecida" to BrazilianState.SP,
        "holambra" to BrazilianState.SP,
        "brotas" to BrazilianState.SP,
        "olimpia" to BrazilianState.SP,
        "atibaia" to BrazilianState.SP,
        "serra negra" to BrazilianState.SP,
        "aguas de lindoia" to BrazilianState.SP,
        "sao roque" to BrazilianState.SP,
        "cunha" to BrazilianState.SP,
        // Rio de Janeiro
        "rio de janeiro" to BrazilianState.RJ,
        "copacabana" to BrazilianState.RJ,
        "ipanema" to BrazilianState.RJ,
        "paraty" to BrazilianState.RJ,
        "buzios" to BrazilianState.RJ,
        "armacao dos buzios" to BrazilianState.RJ,
        "arraial do cabo" to BrazilianState.RJ,
        "cabo frio" to BrazilianState.RJ,
        "angra dos reis" to BrazilianState.RJ,
        "ilha grande" to BrazilianState.RJ,
        "petropolis" to BrazilianState.RJ,
        "teresopolis" to BrazilianState.RJ,
        "nova friburgo" to BrazilianState.RJ,
        "niteroi" to BrazilianState.RJ,
        "visconde de maua" to BrazilianState.RJ,
        "penedo" to BrazilianState.RJ,
        "itaipava" to BrazilianState.RJ,
        "macae" to BrazilianState.RJ,
        "rio das ostras" to BrazilianState.RJ,
        "saquarema" to BrazilianState.RJ,
        // Minas Gerais
        "belo horizonte" to BrazilianState.MG,
        "ouro preto" to BrazilianState.MG,
        "tiradentes" to BrazilianState.MG,
        "sao joao del rei" to BrazilianState.MG,
        "capitolio" to BrazilianState.MG,
        "monte verde" to BrazilianState.MG,
        "inhotim" to BrazilianState.MG,
        "brumadinho" to BrazilianState.MG,
        "diamantina" to BrazilianState.MG,
        "mariana" to BrazilianState.MG,
        "pocos de caldas" to BrazilianState.MG,
        "sao thome das letras" to BrazilianState.MG,
        "goncalves" to BrazilianState.MG,
        "uberlandia" to BrazilianState.MG,
        "juiz de fora" to BrazilianState.MG,
        "serra do cipo" to BrazilianState.MG,
        "carrancas" to BrazilianState.MG,
        // Espírito Santo
        "vitoria" to BrazilianState.ES,
        "vila velha" to BrazilianState.ES,
        "guarapari" to BrazilianState.ES,
        "domingos martins" to BrazilianState.ES,
        "pedra azul" to BrazilianState.ES,
        "itaunas" to BrazilianState.ES,
        // Bahia
        "salvador" to BrazilianState.BA,
        "porto seguro" to BrazilianState.BA,
        "trancoso" to BrazilianState.BA,
        "arraial d ajuda" to BrazilianState.BA,
        "arraial d'ajuda" to BrazilianState.BA,
        "caraiva" to BrazilianState.BA,
        "morro de sao paulo" to BrazilianState.BA,
        "boipeba" to BrazilianState.BA,
        "itacare" to BrazilianState.BA,
        "ilheus" to BrazilianState.BA,
        "praia do forte" to BrazilianState.BA,
        "chapada diamantina" to BrazilianState.BA,
        "lencois" to BrazilianState.BA,
        "imbasai" to BrazilianState.BA,
        "imbassai" to BrazilianState.BA,
        "costa do sauipe" to BrazilianState.BA,
        "barra grande" to BrazilianState.BA,
        "abrolhos" to BrazilianState.BA,
        // Pernambuco
        "recife" to BrazilianState.PE,
        "olinda" to BrazilianState.PE,
        "porto de galinhas" to BrazilianState.PE,
        "fernando de noronha" to BrazilianState.PE,
        "noronha" to BrazilianState.PE,
        "carneiros" to BrazilianState.PE,
        "tamandare" to BrazilianState.PE,
        "caruaru" to BrazilianState.PE,
        "gravata" to BrazilianState.PE,
        "petrolina" to BrazilianState.PE,
        // Alagoas
        "maceio" to BrazilianState.AL,
        "maragogi" to BrazilianState.AL,
        "sao miguel dos milagres" to BrazilianState.AL,
        "japaratinga" to BrazilianState.AL,
        "praia do frances" to BrazilianState.AL,
        // Paraíba
        "joao pessoa" to BrazilianState.PB,
        "campina grande" to BrazilianState.PB,
        "conde" to BrazilianState.PB,
        "tambaba" to BrazilianState.PB,
        // Rio Grande do Norte
        "natal" to BrazilianState.RN,
        "pipa" to BrazilianState.RN,
        "praia da pipa" to BrazilianState.RN,
        "sao miguel do gostoso" to BrazilianState.RN,
        "galinhos" to BrazilianState.RN,
        "genipabu" to BrazilianState.RN,
        // Ceará
        "fortaleza" to BrazilianState.CE,
        "jericoacoara" to BrazilianState.CE,
        "jeri" to BrazilianState.CE,
        "canoa quebrada" to BrazilianState.CE,
        "cumbuco" to BrazilianState.CE,
        "aquiraz" to BrazilianState.CE,
        "beach park" to BrazilianState.CE,
        "guaramiranga" to BrazilianState.CE,
        "flecheiras" to BrazilianState.CE,
        "icaraizinho" to BrazilianState.CE,
        // Maranhão
        "sao luis" to BrazilianState.MA,
        "lencois maranhenses" to BrazilianState.MA,
        "barreirinhas" to BrazilianState.MA,
        "atins" to BrazilianState.MA,
        "santo amaro do maranhao" to BrazilianState.MA,
        // Piauí
        "teresina" to BrazilianState.PI,
        "parnaiba" to BrazilianState.PI,
        "barra grande do piaui" to BrazilianState.PI,
        "luis correia" to BrazilianState.PI,
        "serra da capivara" to BrazilianState.PI,
        // Sergipe
        "aracaju" to BrazilianState.SE,
        "caninde de sao francisco" to BrazilianState.SE,
        "xingo" to BrazilianState.SE,
        // Distrito Federal
        "brasilia" to BrazilianState.DF,
        // Goiás
        "goiania" to BrazilianState.GO,
        "caldas novas" to BrazilianState.GO,
        "rio quente" to BrazilianState.GO,
        "pirenopolis" to BrazilianState.GO,
        "chapada dos veadeiros" to BrazilianState.GO,
        "alto paraiso" to BrazilianState.GO,
        "sao jorge" to BrazilianState.GO,
        "cidade de goias" to BrazilianState.GO,
        // Mato Grosso do Sul
        "campo grande" to BrazilianState.MS,
        "bonito" to BrazilianState.MS,
        "corumba" to BrazilianState.MS,
        "dourados" to BrazilianState.MS,
        "pantanal" to BrazilianState.MS,
        // Mato Grosso
        "cuiaba" to BrazilianState.MT,
        "chapada dos guimaraes" to BrazilianState.MT,
        "nobres" to BrazilianState.MT,
        "sinop" to BrazilianState.MT,
        // Amazonas
        "manaus" to BrazilianState.AM,
        "presidente figueiredo" to BrazilianState.AM,
        "parintins" to BrazilianState.AM,
        "novo airao" to BrazilianState.AM,
        // Pará
        "belem" to BrazilianState.PA,
        "alter do chao" to BrazilianState.PA,
        "santarem" to BrazilianState.PA,
        "ilha de marajo" to BrazilianState.PA,
        "salinopolis" to BrazilianState.PA,
        // Tocantins
        "palmas" to BrazilianState.TO,
        "jalapao" to BrazilianState.TO,
        "mateiros" to BrazilianState.TO,
        // Acre / Rondônia / Roraima / Amapá
        "rio branco" to BrazilianState.AC,
        "porto velho" to BrazilianState.RO,
        "boa vista" to BrazilianState.RR,
        "monte roraima" to BrazilianState.RR,
        "macapa" to BrazilianState.AP
    ).sortedByDescending { it.first.length }

    // Matches explicit uppercase UF code (e.g. "SC", "RS") or delimiter-prefixed UF (", sc", "- sc", "/sc", "(sc)")
    private val delimitedUfRegex = Regex("(?:[,\\-/(]\\s*)([A-Za-z]{2})(?:\\s*[),/\\-]|\\s*$)")
    private val uppercaseUfWordRegex = Regex("\\b([A-Z]{2})\\b")

    fun resolveForTrip(trip: Trip): BrazilianState? {
        val candidates = listOfNotNull(
            trip.route.destination?.subtitle?.takeIf { it.isNotBlank() },
            trip.route.destination?.name?.takeIf { it.isNotBlank() },
            trip.destination.takeIf { it.isNotBlank() },
            trip.name.takeIf { it.isNotBlank() }
        )
        for (text in candidates) {
            resolveFromText(text)?.let { return it }
        }
        return null
    }

    fun resolveFromText(raw: String): BrazilianState? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null

        // 1. Exact 2-letter UF (case-insensitive when the entire field is just the UF, e.g. "SC" or "sc")
        if (trimmed.length == 2) {
            byUf[trimmed.uppercase(Locale.ROOT)]?.let { return it }
        }

        val normalized = normalize(trimmed)

        // 2. Full state name match (word-bounded)
        for ((stateNorm, state) in normalizedStateNames) {
            if (containsWholePhrase(normalized, stateNorm)) {
                return state
            }
        }

        // 3. Delimited 2-letter UF (e.g. "Florianópolis, SC", "Gramado - rs", "SP/Capital", "Praia (SC)")
        delimitedUfRegex.findAll(trimmed).forEach { match ->
            val code = match.groupValues[1].uppercase(Locale.ROOT)
            byUf[code]?.let { return it }
        }

        // 4. Standalone UPPERCASE 2-letter UF in original text (avoids matching lowercase Portuguese words like "se", "pa", "al")
        uppercaseUfWordRegex.findAll(trimmed).forEach { match ->
            val code = match.groupValues[1]
            byUf[code]?.let { return it }
        }

        // 5. Known Brazilian city / tourist destination match
        for ((cityNorm, state) in cityToState) {
            if (containsWholePhrase(normalized, cityNorm)) {
                return state
            }
        }

        return null
    }

    private fun normalize(text: String): String {
        val nfd = Normalizer.normalize(text, Normalizer.Form.NFD)
        return nfd
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9'\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun containsWholePhrase(haystack: String, needle: String): Boolean {
        val idx = haystack.indexOf(needle)
        if (idx < 0) return false
        val beforeOk = idx == 0 || haystack[idx - 1] == ' '
        val afterIdx = idx + needle.length
        val afterOk = afterIdx == haystack.length || haystack[afterIdx] == ' '
        return beforeOk && afterOk
    }
}
