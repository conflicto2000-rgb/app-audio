package com.example.data.pdf

/**
 * Cambio ortográfico individual aplicado durante la modernización para lectura TTS.
 */
data class NormalizationChange(
    val original: String,
    val normalized: String,
    val rule: String,
    val count: Int
)

/**
 * Resultado completo de normalización histórica, preservando siempre el texto original.
 */
data class NormalizationResult(
    val originalText: String,
    val modernText: String,
    val changes: List<NormalizationChange>
)

/**
 * Normalizador ortográfico histórico con preservación dual:
 * - El texto ORIGINAL conserva la grafía reconocida/corregida (p. ej. "dixo", "ſecreto", "vniuerso").
 * - El texto LECTURA MODERNA adapta la ortografía arcaica únicamente para mejorar la narración TTS.
 */
object HistoricalOrthographyNormalizer {

    private data class WordRule(
        val regex: Regex,
        val replacement: String,
        val label: String,
        val preserveCase: Boolean = true
    )

    // Exenciones modernas/latinas que no deben alterarse por reglas de 'x' -> 'j' o 'v' -> 'u'
    private val MODERN_EXEMPTIONS = setOf(
        "exacto", "exacta", "exactos", "exactas", "exactamente",
        "texto", "textos", "textual", "textualmente", "contexto", "pretexto",
        "próximo", "próxima", "próximos", "próximas", "proximo", "proxima",
        "examen", "exámenes", "examenes", "examinar",
        "máximo", "máxima", "máximos", "máximas", "maximo", "maxima",
        "fénix", "fenix", "exilio", "existir", "existe", "existen", "existencia",
        "éxito", "exito", "reflexión", "reflexion", "sexto", "sexta", "sexta",
        "mixto", "mixta", "mixtos", "mixtas", "anexo", "conexión", "conexion",
        "tóxico", "toxico", "auxilio", "auxiliar", "auxiliares", "fijo", "fija",
        "dixi", "dixit", "dixerunt", "vnum", "vna", "vnus", "universum", "explicar"
    )

    private val ARCHAIC_SPANISH_RULES = listOf(
        // 'x' medieval/renacentista -> 'j' moderna
        WordRule(Regex("\\bdixo\\b", RegexOption.IGNORE_CASE), "dijo", "x→j (dixo)"),
        WordRule(Regex("\\bdixeron\\b", RegexOption.IGNORE_CASE), "dijeron", "x→j (dixeron)"),
        WordRule(Regex("\\bdixose\\b", RegexOption.IGNORE_CASE), "díjose", "x→j (dixose)"),
        WordRule(Regex("\\bdixe\\b", RegexOption.IGNORE_CASE), "dije", "x→j (dixe)"),
        WordRule(Regex("\\bdixiste\\b", RegexOption.IGNORE_CASE), "dijiste", "x→j (dixiste)"),
        WordRule(Regex("\\bdiximos\\b", RegexOption.IGNORE_CASE), "dijimos", "x→j (diximos)"),
        WordRule(Regex("\\bdixere\\b", RegexOption.IGNORE_CASE), "dijere", "x→j (dixere)"),
        WordRule(Regex("\\bdexar\\b", RegexOption.IGNORE_CASE), "dejar", "x→j (dexar)"),
        WordRule(Regex("\\bdexa\\b", RegexOption.IGNORE_CASE), "deja", "x→j (dexa)"),
        WordRule(Regex("\\bdexan\\b", RegexOption.IGNORE_CASE), "dejan", "x→j (dexan)"),
        WordRule(Regex("\\bdexo\\b", RegexOption.IGNORE_CASE), "dejó", "x→j (dexo)"),
        WordRule(Regex("\\bdexó\\b", RegexOption.IGNORE_CASE), "dejó", "x→j (dexó)"),
        WordRule(Regex("\\bdexado\\b", RegexOption.IGNORE_CASE), "dejado", "x→j (dexado)"),
        WordRule(Regex("\\bdexasen\\b", RegexOption.IGNORE_CASE), "dejasen", "x→j (dexasen)"),
        WordRule(Regex("\\bdexando\\b", RegexOption.IGNORE_CASE), "dejando", "x→j (dexando)"),
        WordRule(Regex("\\bdexamos\\b", RegexOption.IGNORE_CASE), "dejamos", "x→j (dexamos)"),
        WordRule(Regex("\\btraxo\\b", RegexOption.IGNORE_CASE), "trajo", "x→j (traxo)"),
        WordRule(Regex("\\btraxeron\\b", RegexOption.IGNORE_CASE), "trajeron", "x→j (traxeron)"),
        WordRule(Regex("\\btraxe\\b", RegexOption.IGNORE_CASE), "traje", "x→j (traxe)"),
        WordRule(Regex("\\btraxiste\\b", RegexOption.IGNORE_CASE), "trajiste", "x→j (traxiste)"),
        WordRule(Regex("\\bexecución\\b", RegexOption.IGNORE_CASE), "ejecución", "x→j (execución)"),
        WordRule(Regex("\\bexemplo\\b", RegexOption.IGNORE_CASE), "ejemplo", "x→j (exemplo)"),
        WordRule(Regex("\\bexemplos\\b", RegexOption.IGNORE_CASE), "ejemplos", "x→j (exemplos)"),
        WordRule(Regex("\\bexército\\b", RegexOption.IGNORE_CASE), "ejército", "x→j (exército)"),
        WordRule(Regex("\\bexercito\\b", RegexOption.IGNORE_CASE), "ejército", "x→j (exercito)"),
        WordRule(Regex("\\bexercicio\\b", RegexOption.IGNORE_CASE), "ejercicio", "x→j (exercicio)"),
        WordRule(Regex("\\bexercicios\\b", RegexOption.IGNORE_CASE), "ejercicios", "x→j (exercicios)"),
        WordRule(Regex("\\bmexor\\b", RegexOption.IGNORE_CASE), "mejor", "x→j (mexor)"),
        WordRule(Regex("\\blexos\\b", RegexOption.IGNORE_CASE), "lejos", "x→j (lexos)"),
        WordRule(Regex("\\bbaxo\\b", RegexOption.IGNORE_CASE), "bajo", "x→j (baxo)"),
        WordRule(Regex("\\bbaxa\\b", RegexOption.IGNORE_CASE), "baja", "x→j (baxa)"),
        WordRule(Regex("\\bdebaxo\\b", RegexOption.IGNORE_CASE), "debajo", "x→j (debaxo)"),
        WordRule(Regex("\\babaxo\\b", RegexOption.IGNORE_CASE), "abajo", "x→j (abaxo)"),
        WordRule(Regex("\\bcaxa\\b", RegexOption.IGNORE_CASE), "caja", "x→j (caxa)"),
        WordRule(Regex("\\bmuxer\\b", RegexOption.IGNORE_CASE), "mujer", "x→j (muxer)"),
        WordRule(Regex("\\boxalá\\b", RegexOption.IGNORE_CASE), "ojalá", "x→j (oxalá)"),
        WordRule(Regex("\\bquexa\\b", RegexOption.IGNORE_CASE), "queja", "x→j (quexa)"),
        WordRule(Regex("\\bquexas\\b", RegexOption.IGNORE_CASE), "quejas", "x→j (quexas)"),
        WordRule(Regex("\\brexa\\b", RegexOption.IGNORE_CASE), "reja", "x→j (rexa)"),
        WordRule(Regex("\\btixera\\b", RegexOption.IGNORE_CASE), "tijera", "x→j (tixera)"),

        // 'f-' inicial arcaica -> 'h-' moderna
        WordRule(Regex("\\bfazer\\b", RegexOption.IGNORE_CASE), "hacer", "f→h (fazer)"),
        WordRule(Regex("\\bfaze\\b", RegexOption.IGNORE_CASE), "hace", "f→h (faze)"),
        WordRule(Regex("\\bfazen\\b", RegexOption.IGNORE_CASE), "hacen", "f→h (fazen)"),
        WordRule(Regex("\\bfizo\\b", RegexOption.IGNORE_CASE), "hizo", "f→h (fizo)"),
        WordRule(Regex("\\bfizieron\\b", RegexOption.IGNORE_CASE), "hicieron", "f→h (fizieron)"),
        WordRule(Regex("\\bfecho\\b", RegexOption.IGNORE_CASE), "hecho", "f→h (fecho)"),
        WordRule(Regex("\\bfechos\\b", RegexOption.IGNORE_CASE), "hechos", "f→h (fechos)"),
        WordRule(Regex("\\bfablar\\b", RegexOption.IGNORE_CASE), "hablar", "f→h (fablar)"),
        WordRule(Regex("\\bfabla\\b", RegexOption.IGNORE_CASE), "habla", "f→h (fabla)"),
        WordRule(Regex("\\bfablan\\b", RegexOption.IGNORE_CASE), "hablan", "f→h (fablan)"),
        WordRule(Regex("\\bfabló\\b", RegexOption.IGNORE_CASE), "habló", "f→h (fabló)"),
        WordRule(Regex("\\bfallar\\b", RegexOption.IGNORE_CASE), "hallar", "f→h (fallar)"),
        WordRule(Regex("\\bfalla\\b", RegexOption.IGNORE_CASE), "halla", "f→h (falla)"),
        WordRule(Regex("\\bfallan\\b", RegexOption.IGNORE_CASE), "hallan", "f→h (fallan)"),
        WordRule(Regex("\\bfalló\\b", RegexOption.IGNORE_CASE), "halló", "f→h (falló)"),
        WordRule(Regex("\\bfermoso\\b", RegexOption.IGNORE_CASE), "hermoso", "f→h (fermoso)"),
        WordRule(Regex("\\bfermosa\\b", RegexOption.IGNORE_CASE), "hermosa", "f→h (fermosa)"),
        WordRule(Regex("\\bfambre\\b", RegexOption.IGNORE_CASE), "hambre", "f→h (fambre)"),

        // 'v' inicial / 'u' intervocálica en formas de uno/universo/unidad (corrige antiguo bug no-op)
        WordRule(Regex("\\bvniuerso\\b", RegexOption.IGNORE_CASE), "universo", "v/u histórica (vniuerso)"),
        WordRule(Regex("\\bvniuersal\\b", RegexOption.IGNORE_CASE), "universal", "v/u histórica (vniuersal)"),
        WordRule(Regex("\\bvniverso\\b", RegexOption.IGNORE_CASE), "universo", "v→u (vniverso)"),
        WordRule(Regex("\\bvniversal\\b", RegexOption.IGNORE_CASE), "universal", "v→u (vniversal)"),
        WordRule(Regex("\\bvniversidad\\b", RegexOption.IGNORE_CASE), "universidad", "v→u (vniversidad)"),
        WordRule(Regex("\\bvnidad\\b", RegexOption.IGNORE_CASE), "unidad", "v→u (vnidad)"),
        WordRule(Regex("\\bvnión\\b", RegexOption.IGNORE_CASE), "unión", "v→u (vnión)"),
        WordRule(Regex("\\bvnico\\b", RegexOption.IGNORE_CASE), "único", "v→u (vnico)"),
        WordRule(Regex("\\bvnica\\b", RegexOption.IGNORE_CASE), "única", "v→u (vnica)"),
        WordRule(Regex("\\bvnidos\\b", RegexOption.IGNORE_CASE), "unidos", "v→u (vnidos)"),
        WordRule(Regex("\\bvnidas\\b", RegexOption.IGNORE_CASE), "unidas", "v→u (vnidas)"),
        WordRule(Regex("\\bvnido\\b", RegexOption.IGNORE_CASE), "unido", "v→u (vnido)"),
        WordRule(Regex("\\bvnida\\b", RegexOption.IGNORE_CASE), "unida", "v→u (vnida)"),
        WordRule(Regex("\\bvno\\b", RegexOption.IGNORE_CASE), "uno", "v→u (vno)"),
        WordRule(Regex("\\bvna\\b", RegexOption.IGNORE_CASE), "una", "v→u (vna)"),
        WordRule(Regex("\\bvnos\\b", RegexOption.IGNORE_CASE), "unos", "v→u (vnos)"),
        WordRule(Regex("\\bvnas\\b", RegexOption.IGNORE_CASE), "unas", "v→u (vnas)"),
        WordRule(Regex("\\bdeuemos\\b", RegexOption.IGNORE_CASE), "debemos", "u→b (deuemos)"),
        WordRule(Regex("\\bauía\\b", RegexOption.IGNORE_CASE), "había", "u→b (auía)"),
        WordRule(Regex("\\bauia\\b", RegexOption.IGNORE_CASE), "había", "u→b (auia)"),

        // Otras formas ortográficas clásicas frecuentes en impresos de los siglos XVI-XVIII
        WordRule(Regex("\\bassi\\b", RegexOption.IGNORE_CASE), "así", "ss→s (assi)"),
        WordRule(Regex("\\bassí\\b", RegexOption.IGNORE_CASE), "así", "ss→s (assí)"),
        WordRule(Regex("\\bansí\\b", RegexOption.IGNORE_CASE), "así", "ns→s (ansí)"),
        WordRule(Regex("\\bagora\\b", RegexOption.IGNORE_CASE), "ahora", "g→h (agora)"),
        WordRule(Regex("\\bmesmo\\b", RegexOption.IGNORE_CASE), "mismo", "e→i (mesmo)"),
        WordRule(Regex("\\bmesma\\b", RegexOption.IGNORE_CASE), "misma", "e→i (mesma)"),
        WordRule(Regex("\\bmesmos\\b", RegexOption.IGNORE_CASE), "mismos", "e→i (mesmos)"),
        WordRule(Regex("\\bmesmas\\b", RegexOption.IGNORE_CASE), "mismas", "e→i (mesmas)"),
        WordRule(Regex("\\bquestión\\b", RegexOption.IGNORE_CASE), "cuestión", "q→c (questión)"),
        WordRule(Regex("\\bquándo\\b", RegexOption.IGNORE_CASE), "cuándo", "q→c (quándo)"),
        WordRule(Regex("\\bquánto\\b", RegexOption.IGNORE_CASE), "cuánto", "q→c (quánto)"),
        WordRule(Regex("\\bquál\\b", RegexOption.IGNORE_CASE), "cuál", "q→c (quál)"),
        WordRule(Regex("\\bdesta\\b", RegexOption.IGNORE_CASE), "de esta", "elisión histórica (desta)"),
        WordRule(Regex("\\bdeste\\b", RegexOption.IGNORE_CASE), "de este", "elisión histórica (deste)"),
        WordRule(Regex("\\bdesto\\b", RegexOption.IGNORE_CASE), "de esto", "elisión histórica (desto)"),
        WordRule(Regex("\\bdella\\b", RegexOption.IGNORE_CASE), "de ella", "elisión histórica (della)"),
        WordRule(Regex("\\bdello\\b", RegexOption.IGNORE_CASE), "de ello", "elisión histórica (dello)"),
        WordRule(Regex("\\bdellos\\b", RegexOption.IGNORE_CASE), "de ellos", "elisión histórica (dellos)"),
        WordRule(Regex("\\bdellas\\b", RegexOption.IGNORE_CASE), "de ellas", "elisión histórica (dellas)")
    )

    private val GENERIC_VN_LEADING_REGEX = Regex("\\b([vV])n([a-zñáéíóúüA-ZÑÁÉÍÓÚÜ]{1,14})\\b")

    /**
     * Limpia únicamente glifos tipográficos de presentación (s larga, ligaduras, abreviaturas
     * con virgulilla, guiones suaves), sin alterar la ortografía léxica de las palabras.
     */
    fun normalizeGlyphs(text: String): String {
        if (text.isEmpty()) return text
        var result = text
            .replace("\u00AD", "")
            .replace("ﬅ", "st")
            .replace("ﬆ", "st")
            .replace("ﬀ", "ff")
            .replace("ﬁ", "fi")
            .replace("ﬂ", "fl")
            .replace("ﬃ", "ffi")
            .replace("ﬄ", "ffl")
            .replace("ſ", "s")
            .replace("ẛ", "s")
            .replace("‘", "'")
            .replace("’", "'")
            .replace("“", "\"")
            .replace("”", "\"")

        // Expansión básica de abreviaturas históricas con virgulilla combinada
        result = result
            .replace("q̃", "que")
            .replace("Q̃", "Que")
            .replace("q\u0303", "que")
            .replace("Q\u0303", "Que")
            .replace("p̃", "por")
            .replace("P̃", "Por")
            .replace("p\u0303", "por")
            .replace("d̃", "de")
            .replace("d\u0303", "de")
        return result
    }

    /**
     * Devuelve el texto adaptado para narración TTS según el idioma indicado.
     */
    fun normalizeForNarration(text: String, language: OcrLanguage = OcrLanguage.SPANISH): String {
        return normalizeWithReport(text, language).modernText
    }

    /**
     * Moderniza el texto para narración TTS y genera un informe detallado de cambios aplicados.
     * Nunca muta ni sobrescribe el texto original.
     */
    fun normalizeWithReport(
        text: String,
        language: OcrLanguage = OcrLanguage.SPANISH
    ): NormalizationResult {
        if (text.isEmpty()) {
            return NormalizationResult(text, text, emptyList())
        }

        val changesMap = linkedMapOf<String, NormalizationChange>()
        fun record(original: String, normalized: String, rule: String) {
            if (original == normalized) return
            val key = "$rule|$original->$normalized"
            val existing = changesMap[key]
            changesMap[key] = if (existing == null) {
                NormalizationChange(original, normalized, rule, 1)
            } else {
                existing.copy(count = existing.count + 1)
            }
        }

        var working = text

        // 1. S larga (ſ / ẛ) -> s
        val longSCount = working.count { it == 'ſ' || it == 'ẛ' }
        if (longSCount > 0) {
            working = working.replace('ſ', 's').replace('ẛ', 's')
            changesMap["ſ->s"] = NormalizationChange("ſ", "s", "S larga histórica", longSCount)
        }

        // 2. Ligaduras tipográficas
        val ligatures = listOf(
            "ﬅ" to "st", "ﬆ" to "st",
            "ﬀ" to "ff", "ﬁ" to "fi", "ﬂ" to "fl", "ﬃ" to "ffi", "ﬄ" to "ffl",
            "Æ" to "Ae", "æ" to "ae", "Œ" to "Oe", "œ" to "oe"
        )
        for ((from, to) in ligatures) {
            if (working.contains(from)) {
                val count = working.windowed(from.length).count { it == from }
                working = working.replace(from, to)
                if (count > 0) {
                    changesMap["lig|$from"] = NormalizationChange(from, to, "Ligadura tipográfica", count)
                }
            }
        }

        // 3. Abreviaturas con virgulilla (q̃, p̃, d̃) y limpieza de guion suave
        working = working.replace("\u00AD", "")
            .replace("‘", "'")
            .replace("’", "'")
            .replace("“", "\"")
            .replace("”", "\"")

        val abbrevs = listOf(
            "q̃" to "que", "Q̃" to "Que", "q\u0303" to "que", "Q\u0303" to "Que",
            "p̃" to "por", "P̃" to "Por", "p\u0303" to "por",
            "d̃" to "de", "d\u0303" to "de"
        )
        for ((from, to) in abbrevs) {
            if (working.contains(from)) {
                val count = working.windowed(from.length).count { it == from }
                working = working.replace(from, to)
                if (count > 0) {
                    changesMap["abbr|$from"] = NormalizationChange(from, to, "Abreviatura histórica", count)
                }
            }
        }

        // En latín preservamos la ortografía latina clásica (solo expandimos glifos/ligaduras)
        if (language == OcrLanguage.LATIN || language == OcrLanguage.ENGLISH ||
            language == OcrLanguage.FRENCH || language == OcrLanguage.GERMAN
        ) {
            return NormalizationResult(
                originalText = text,
                modernText = working,
                changes = changesMap.values.toList()
            )
        }

        // 4. Reglas específicas de ortografía española histórica (respetando exenciones modernas)
        for (rule in ARCHAIC_SPANISH_RULES) {
            working = rule.regex.replace(working) { match ->
                val matched = match.value
                if (matched.lowercase() in MODERN_EXEMPTIONS && matched.lowercase() != "vna") {
                    matched
                } else {
                    val replaced = if (rule.preserveCase) applyCasePattern(matched, rule.replacement) else rule.replacement
                    record(matched, replaced, rule.label)
                    replaced
                }
            }
        }

        // 5. Fallback general para cualquier forma residual 'vn-' -> 'un-' (preservando mayúscula)
        working = GENERIC_VN_LEADING_REGEX.replace(working) { match ->
            val matched = match.value
            val lower = matched.lowercase()
            // Evitar alterar nombres o abreviaturas raras de 2 letras
            if (lower in MODERN_EXEMPTIONS || lower.length < 3) {
                matched
            } else {
                val first = if (match.groupValues[1][0].isUpperCase()) 'U' else 'u'
                val rest = match.groupValues[2]
                val replaced = "$first" + "n$rest"
                record(matched, replaced, "v→u inicial (vn-)")
                replaced
            }
        }

        return NormalizationResult(
            originalText = text,
            modernText = working,
            changes = changesMap.values.toList()
        )
    }

    private fun applyCasePattern(source: String, target: String): String {
        if (source.isEmpty() || target.isEmpty()) return target
        val allUpper = source.all { !it.isLetter() || it.isUpperCase() }
        if (allUpper && source.length > 1) return target.uppercase()
        if (source[0].isUpperCase()) {
            return target.replaceFirstChar { it.uppercaseChar() }
        }
        return target
    }
}
