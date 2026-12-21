package com.example.data.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Estrategias de preprocesamiento adaptativo para documentos modernos, escaneos
 * y libros históricos deteriorados.
 */
enum class PreprocessingMode(
    val id: String,
    val displayName: String,
    val description: String
) {
    STANDARD(
        id = "standard",
        displayName = "Estándar",
        description = "Escala de grises con realce equilibrado para páginas nítidas."
    ),
    VINTAGE_BOOK(
        id = "vintage_book",
        displayName = "Libro antiguo",
        description = "Compensa papel amarillento, baja iluminación y contraste tenue."
    ),
    ADAPTIVE_BINARIZATION(
        id = "adaptive_binarization",
        displayName = "Binarización adaptativa",
        description = "Umbralización local por bloques para fondo desigual."
    ),
    SHARPEN_FINE(
        id = "sharpen_fine",
        displayName = "Trazo fino",
        description = "Máscara de enfoque suave que realza serifas y acentos delicados."
    ),
    SAUVOLA_BINARIZATION(
        id = "sauvola_binarization",
        displayName = "Sauvola",
        description = "Binarización local Sauvola (integral image) ideal para papel manchado y tinta irregular."
    ),
    NIBLACK_BINARIZATION(
        id = "niblack_binarization",
        displayName = "Niblack",
        description = "Binarización Niblack para recuperar caracteres muy desgastados o de bajo contraste."
    ),
    SHADOW_REMOVAL(
        id = "shadow_removal",
        displayName = "Quitar sombra",
        description = "Corrige sombras de lomo/encuadernación e iluminación diagonal sin dañar glifos."
    ),
    AUTO_HISTORICAL(
        id = "auto_historical",
        displayName = "Auto histórico V2",
        description = "Analiza la página y encadena automáticamente corrección de sombra, contraste, denoise y enfoque suave."
    )
}

/**
 * Resultado de corrección de inclinación (deskew).
 */
data class SkewCorrectionResult(
    val bitmap: Bitmap,
    val angleDegrees: Float
)

/**
 * Perfil visual cuantitativo de una página analizada antes del OCR.
 */
data class PageImageProfile(
    val meanLuminance: Float,
    val luminanceStdDev: Float,
    val contrastRange: Float,
    val backgroundDarkness: Float,
    val hasBindingShadow: Boolean,
    val hasLowContrast: Boolean,
    val hasYellowedPaper: Boolean,
    val estimatedNoiseLevel: Float,
    val estimatedSkewDegrees: Float,
    val estimatedColumnCount: Int,
    val orientationHintDegrees: Int,
    val isLowResolution: Boolean,
    val recommendedModes: List<PreprocessingMode>,
    val summary: String
)

/**
 * Preprocesador inteligente de imágenes V2 orientado a documentos antiguos y escaneos complejos.
 *
 * Prioriza preservar serifas, acentos, s larga (ſ) y ligaduras históricas evitando
 * binarizaciones destructivas cuando la página ya tiene contraste adecuado.
 */
object ImagePreprocessor {

    fun preprocess(
        source: Bitmap,
        mode: PreprocessingMode = PreprocessingMode.STANDARD
    ): Bitmap {
        return when (mode) {
            PreprocessingMode.STANDARD -> applyLocalContrast(toGrayscale(source), strength = 0.25f)
            PreprocessingMode.VINTAGE_BOOK -> applyVintageBookCorrection(source)
            PreprocessingMode.ADAPTIVE_BINARIZATION -> applyAdaptiveBinarization(source)
            PreprocessingMode.SHARPEN_FINE -> applyFineStrokeEnhancement(source)
            PreprocessingMode.SAUVOLA_BINARIZATION -> applySauvolaBinarization(source)
            PreprocessingMode.NIBLACK_BINARIZATION -> applyNiblackBinarization(source)
            PreprocessingMode.SHADOW_REMOVAL -> applyShadowRemoval(source)
            PreprocessingMode.AUTO_HISTORICAL -> applyAutoHistoricalPipeline(source)
        }
    }

    /**
     * Analiza iluminación, sombra de encuadernación, contraste, tonalidad del papel,
     * ruido estimado, inclinación, orientación y columnas probables.
     */
    fun analyzePageProfile(source: Bitmap): PageImageProfile {
        val sampleMax = 240
        val scale = min(1f, sampleMax.toFloat() / max(source.width, source.height).coerceAtLeast(1))
        val sw = (source.width * scale).toInt().coerceAtLeast(16)
        val sh = (source.height * scale).toInt().coerceAtLeast(16)
        val sample = if (source.width != sw || source.height != sh) {
            Bitmap.createScaledBitmap(source, sw, sh, true)
        } else {
            source
        }

        try {
            val pixels = IntArray(sw * sh)
            sample.getPixels(pixels, 0, sw, 0, 0, sw, sh)
            val luma = FloatArray(pixels.size)
            var sum = 0.0
            var rMinusBSum = 0.0
            var brightCount = 0

            val histogram = IntArray(256)
            for (i in pixels.indices) {
                val p = pixels[i]
                val r = Color.red(p)
                val g = Color.green(p)
                val b = Color.blue(p)
                val y = (0.299f * r + 0.587f * g + 0.114f * b).coerceIn(0f, 255f)
                luma[i] = y
                sum += y
                histogram[y.toInt().coerceIn(0, 255)]++
                if (y > 140f) {
                    rMinusBSum += (r - b)
                    brightCount++
                }
            }

            val mean = (sum / luma.size).toFloat()
            var varSum = 0.0
            for (y in luma) {
                val d = y - mean
                varSum += d * d
            }
            val stdDev = sqrt(varSum / luma.size).toFloat()

            val p05 = percentileFromHistogram(histogram, luma.size, 0.05f)
            val p95 = percentileFromHistogram(histogram, luma.size, 0.95f)
            val contrastRange = (p95 - p05).coerceAtLeast(0f)
            val backgroundDarkness = (1f - (p95 / 255f)).coerceIn(0f, 1f)

            // Detectar sombra de lomo / iluminación desigual comparando bandas izquierda, centro y derecha
            val bandW = (sw / 5).coerceAtLeast(1)
            val leftMean = bandMean(luma, sw, sh, 0, bandW)
            val centerMean = bandMean(luma, sw, sh, (sw - bandW) / 2, (sw + bandW) / 2)
            val rightMean = bandMean(luma, sw, sh, sw - bandW, sw)
            val edgeMin = min(leftMean, rightMean)
            val maxGradient = max(abs(centerMean - leftMean), abs(centerMean - rightMean))
            val hasBindingShadow = maxGradient > 28f || (centerMean - edgeMin) > 26f

            val hasLowContrast = contrastRange < 115f || stdDev < 42f
            val avgRMinusB = if (brightCount > 0) (rMinusBSum / brightCount).toFloat() else 0f
            val hasYellowedPaper = avgRMinusB > 18f && p95 < 245f

            // Estimar ruido de alta frecuencia mediante diferencia promedio con vecinos inmediatos
            var noiseAccum = 0.0
            var noiseSamples = 0
            for (y in 1 until sh - 1) {
                val row = y * sw
                for (x in 1 until sw - 1) {
                    val c = luma[row + x]
                    val avgNeighbors = (
                        luma[row + x - 1] + luma[row + x + 1] +
                            luma[row - sw + x] + luma[row + sw + x]
                        ) * 0.25f
                    val diff = abs(c - avgNeighbors)
                    if (diff in 2f..35f) {
                        noiseAccum += diff
                    }
                    noiseSamples++
                }
            }
            val estimatedNoise = if (noiseSamples > 0) {
                ((noiseAccum / noiseSamples) / 20.0).toFloat().coerceIn(0f, 1f)
            } else {
                0f
            }

            val skew = estimateSkewAngle(sample)
            val columns = estimateColumnCount(sample)
            val orientation = detectOrientationHint(sample)
            val isLowRes = max(source.width, source.height) < 1100

            val tempProfile = PageImageProfile(
                meanLuminance = mean,
                luminanceStdDev = stdDev,
                contrastRange = contrastRange,
                backgroundDarkness = backgroundDarkness,
                hasBindingShadow = hasBindingShadow,
                hasLowContrast = hasLowContrast,
                hasYellowedPaper = hasYellowedPaper,
                estimatedNoiseLevel = estimatedNoise,
                estimatedSkewDegrees = skew,
                estimatedColumnCount = columns,
                orientationHintDegrees = orientation,
                isLowResolution = isLowRes,
                recommendedModes = emptyList(),
                summary = ""
            )

            val recommended = selectRecommendedModes(tempProfile)
            val flags = mutableListOf<String>()
            if (hasBindingShadow) flags.add("sombra de lomo")
            if (hasLowContrast) flags.add("bajo contraste")
            if (hasYellowedPaper) flags.add("papel amarillento")
            if (estimatedNoise > 0.22f) flags.add("ruido moderado")
            if (abs(skew) >= 0.7f) flags.add("inclinación %.1f°".format(skew))
            if (columns >= 2) flags.add("$columns columnas")
            if (isLowRes) flags.add("baja resolución")
            if (orientation != 0) flags.add("rotación sugerida ${orientation}°")

            val summary = if (flags.isEmpty()) {
                "Página nítida y equilibrada"
            } else {
                "Detectado: ${flags.joinToString(", ")}"
            }

            return tempProfile.copy(recommendedModes = recommended, summary = summary)
        } finally {
            if (sample !== source) {
                sample.recycle()
            }
        }
    }

    /**
     * Selecciona el orden óptimo de filtros según las características físicas de la página.
     */
    fun selectRecommendedModes(profile: PageImageProfile): List<PreprocessingMode> {
        val list = linkedSetOf<PreprocessingMode>()
        if (profile.hasBindingShadow) {
            list.add(PreprocessingMode.SHADOW_REMOVAL)
            list.add(PreprocessingMode.SAUVOLA_BINARIZATION)
        }
        if (profile.hasYellowedPaper) {
            list.add(PreprocessingMode.VINTAGE_BOOK)
        }
        if (profile.hasLowContrast) {
            list.add(PreprocessingMode.SAUVOLA_BINARIZATION)
            list.add(PreprocessingMode.NIBLACK_BINARIZATION)
        }
        if (profile.estimatedNoiseLevel > 0.2f || profile.isLowResolution) {
            list.add(PreprocessingMode.AUTO_HISTORICAL)
        }
        list.add(PreprocessingMode.STANDARD)
        list.add(PreprocessingMode.SHARPEN_FINE)
        if (list.size < 4) {
            list.add(PreprocessingMode.SAUVOLA_BINARIZATION)
            list.add(PreprocessingMode.ADAPTIVE_BINARIZATION)
        }
        return list.toList()
    }

    /**
     * Canalización automática para libros históricos: upscale si hace falta,
     * eliminación de sombras, contraste local, denoise moderado y enfoque fino suave.
     */
    private fun applyAutoHistoricalPipeline(source: Bitmap): Bitmap {
        val profile = analyzePageProfile(source)
        var current = upscaleIfNeeded(source, minDimension = 1400, maxDimension = 2600)
        var ownsCurrent = current !== source

        fun replace(next: Bitmap) {
            if (ownsCurrent && current !== next && current !== source) {
                current.recycle()
            }
            current = next
            ownsCurrent = next !== source
        }

        if (profile.hasBindingShadow || profile.backgroundDarkness > 0.22f) {
            replace(applyShadowRemoval(current))
        } else if (profile.hasYellowedPaper) {
            replace(applyVintageBookCorrection(current))
        } else {
            replace(toGrayscale(current))
        }

        replace(applyLocalContrast(current, strength = if (profile.hasLowContrast) 0.72f else 0.42f))

        if (profile.estimatedNoiseLevel > 0.16f) {
            replace(applyModerateDenoise(current))
        }

        replace(applyFineStrokeEnhancement(current))
        return current
    }

    /**
     * Compensa papel amarillento o envejecido estirando niveles y preservando matices de tinta.
     */
    fun applyVintageBookCorrection(source: Bitmap): Bitmap {
        val gray = toGrayscale(source)
        val contrasted = applyLocalContrast(gray, strength = 0.65f)
        if (contrasted !== gray) gray.recycle()
        return contrasted
    }

    /**
     * Binarización adaptativa por bloques (conservada por compatibilidad con V1).
     */
    fun applyAdaptiveBinarization(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        val luma = IntArray(pixels.size)
        for (i in pixels.indices) {
            val p = pixels[i]
            luma[i] = (0.299f * Color.red(p) + 0.587f * Color.green(p) + 0.114f * Color.blue(p)).toInt()
        }

        val gridCols = 8
        val gridRows = 8
        val cellW = (width + gridCols - 1) / gridCols
        val cellH = (height + gridRows - 1) / gridRows
        val blockMeans = Array(gridRows) { IntArray(gridCols) }

        for (gr in 0 until gridRows) {
            val yStart = gr * cellH
            val yEnd = min(height, yStart + cellH)
            for (gc in 0 until gridCols) {
                val xStart = gc * cellW
                val xEnd = min(width, xStart + cellW)
                var sum = 0L
                var count = 0
                for (y in yStart until yEnd) {
                    val row = y * width
                    for (x in xStart until xEnd) {
                        sum += luma[row + x]
                        count++
                    }
                }
                blockMeans[gr][gc] = if (count > 0) (sum / count).toInt() else 128
            }
        }

        val outPixels = IntArray(pixels.size)
        for (y in 0 until height) {
            val gr = (y / cellH).coerceIn(0, gridRows - 1)
            val row = y * width
            for (x in 0 until width) {
                val gc = (x / cellW).coerceIn(0, gridCols - 1)
                val threshold = (blockMeans[gr][gc] * 0.84f).toInt().coerceIn(50, 215)
                val v = if (luma[row + x] < threshold) 0 else 255
                outPixels[row + x] = Color.rgb(v, v, v)
            }
        }

        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        output.setPixels(outPixels, 0, width, 0, 0, width, height)
        return output
    }

    /**
     * Binarización local de Sauvola usando imágenes integrales O(W×H).
     * T(x, y) = m(x, y) * (1 + k * (s(x, y) / R - 1))
     */
    fun applySauvolaBinarization(
        source: Bitmap,
        windowRadius: Int = 12,
        k: Float = 0.25f,
        r: Float = 128f
    ): Bitmap {
        val width = source.width
        val height = source.height
        val radius = windowRadius.coerceIn(2, max(2, min(width, height) / 2))
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        val luma = IntArray(pixels.size)
        for (i in pixels.indices) {
            val p = pixels[i]
            luma[i] = (0.299f * Color.red(p) + 0.587f * Color.green(p) + 0.114f * Color.blue(p)).toInt()
        }

        val stride = width + 1
        val integral = LongArray(stride * (height + 1))
        val integralSq = LongArray(stride * (height + 1))
        buildIntegralImages(luma, width, height, integral, integralSq)

        val outPixels = IntArray(pixels.size)
        val safeR = r.coerceAtLeast(1f)
        for (y in 0 until height) {
            val y1 = max(0, y - radius)
            val y2 = min(height - 1, y + radius)
            val row = y * width
            for (x in 0 until width) {
                val x1 = max(0, x - radius)
                val x2 = min(width - 1, x + radius)
                val count = ((x2 - x1 + 1) * (y2 - y1 + 1)).toFloat()

                val sum = rectSum(integral, stride, x1, y1, x2, y2).toFloat()
                val sumSq = rectSum(integralSq, stride, x1, y1, x2, y2).toFloat()
                val mean = sum / count
                val variance = (sumSq / count - mean * mean).coerceAtLeast(0f)
                val stdDev = sqrt(variance)

                val threshold = mean * (1f + k * (stdDev / safeR - 1f))
                val v = if (luma[row + x] <= threshold) 0 else 255
                outPixels[row + x] = Color.rgb(v, v, v)
            }
        }

        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        output.setPixels(outPixels, 0, width, 0, 0, width, height)
        return output
    }

    /**
     * Binarización local de Niblack usando imágenes integrales O(W×H).
     * T(x, y) = m(x, y) + k * s(x, y)
     */
    fun applyNiblackBinarization(
        source: Bitmap,
        windowRadius: Int = 12,
        k: Float = -0.2f
    ): Bitmap {
        val width = source.width
        val height = source.height
        val radius = windowRadius.coerceIn(2, max(2, min(width, height) / 2))
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        val luma = IntArray(pixels.size)
        for (i in pixels.indices) {
            val p = pixels[i]
            luma[i] = (0.299f * Color.red(p) + 0.587f * Color.green(p) + 0.114f * Color.blue(p)).toInt()
        }

        val stride = width + 1
        val integral = LongArray(stride * (height + 1))
        val integralSq = LongArray(stride * (height + 1))
        buildIntegralImages(luma, width, height, integral, integralSq)

        val outPixels = IntArray(pixels.size)
        for (y in 0 until height) {
            val y1 = max(0, y - radius)
            val y2 = min(height - 1, y + radius)
            val row = y * width
            for (x in 0 until width) {
                val x1 = max(0, x - radius)
                val x2 = min(width - 1, x + radius)
                val count = ((x2 - x1 + 1) * (y2 - y1 + 1)).toFloat()

                val sum = rectSum(integral, stride, x1, y1, x2, y2).toFloat()
                val sumSq = rectSum(integralSq, stride, x1, y1, x2, y2).toFloat()
                val mean = sum / count
                val variance = (sumSq / count - mean * mean).coerceAtLeast(0f)
                val stdDev = sqrt(variance)

                val threshold = mean + k * stdDev
                val v = if (luma[row + x] <= threshold) 0 else 255
                outPixels[row + x] = Color.rgb(v, v, v)
            }
        }

        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        output.setPixels(outPixels, 0, width, 0, 0, width, height)
        return output
    }

    /**
     * Corrige sombras de encuadernación e iluminación diagonal dividiendo la luminancia
     * por una estimación suave del fondo en una rejilla de baja resolución.
     */
    fun applyShadowRemoval(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        val luma = IntArray(pixels.size)
        for (i in pixels.indices) {
            val p = pixels[i]
            luma[i] = (0.299f * Color.red(p) + 0.587f * Color.green(p) + 0.114f * Color.blue(p)).toInt()
        }

        val gridCols = 16.coerceAtMost(width)
        val gridRows = 16.coerceAtMost(height)
        val cellW = max(1, (width + gridCols - 1) / gridCols)
        val cellH = max(1, (height + gridRows - 1) / gridRows)
        val bgGrid = FloatArray(gridRows * gridCols)

        // Usar el percentil 88 de cada celda para estimar el color real del papel ignorando la tinta
        for (gr in 0 until gridRows) {
            val yStart = gr * cellH
            val yEnd = min(height, yStart + cellH)
            for (gc in 0 until gridCols) {
                val xStart = gc * cellW
                val xEnd = min(width, xStart + cellW)
                val hist = IntArray(256)
                var count = 0
                for (y in yStart until yEnd) {
                    val row = y * width
                    for (x in xStart until xEnd) {
                        hist[luma[row + x].coerceIn(0, 255)]++
                        count++
                    }
                }
                bgGrid[gr * gridCols + gc] = if (count > 0) {
                    percentileFromHistogram(hist, count, 0.88f).coerceAtLeast(80f)
                } else {
                    245f
                }
            }
        }

        // Suavizado 3x3 del campo de fondo
        val smoothBg = FloatArray(bgGrid.size)
        for (gr in 0 until gridRows) {
            for (gc in 0 until gridCols) {
                var sum = 0f
                var count = 0
                for (dy in -1..1) {
                    val ny = gr + dy
                    if (ny !in 0 until gridRows) continue
                    for (dx in -1..1) {
                        val nx = gc + dx
                        if (nx !in 0 until gridCols) continue
                        sum += bgGrid[ny * gridCols + nx]
                        count++
                    }
                }
                smoothBg[gr * gridCols + gc] = if (count > 0) sum / count else 245f
            }
        }

        val outPixels = IntArray(pixels.size)
        for (y in 0 until height) {
            val fy = (y.toFloat() / max(1, height - 1)) * (gridRows - 1)
            val gy0 = fy.toInt().coerceIn(0, gridRows - 1)
            val gy1 = min(gridRows - 1, gy0 + 1)
            val wy = fy - gy0
            val row = y * width
            for (x in 0 until width) {
                val fx = (x.toFloat() / max(1, width - 1)) * (gridCols - 1)
                val gx0 = fx.toInt().coerceIn(0, gridCols - 1)
                val gx1 = min(gridCols - 1, gx0 + 1)
                val wx = fx - gx0

                val top = smoothBg[gy0 * gridCols + gx0] * (1f - wx) + smoothBg[gy0 * gridCols + gx1] * wx
                val bot = smoothBg[gy1 * gridCols + gx0] * (1f - wx) + smoothBg[gy1 * gridCols + gx1] * wx
                val localBg = (top * (1f - wy) + bot * wy).coerceAtLeast(60f)

                val normalized = ((luma[row + x] / localBg) * 246f).toInt().coerceIn(0, 255)
                outPixels[row + x] = Color.rgb(normalized, normalized, normalized)
            }
        }

        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        output.setPixels(outPixels, 0, width, 0, 0, width, height)
        return output
    }

    /**
     * Contraste local suave basado en estiramiento por percentiles para evitar perder trazos finos.
     */
    fun applyLocalContrast(source: Bitmap, strength: Float = 0.6f): Bitmap {
        val width = source.width
        val height = source.height
        val s = strength.coerceIn(0f, 1f)
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        val luma = IntArray(pixels.size)
        val hist = IntArray(256)
        for (i in pixels.indices) {
            val p = pixels[i]
            val y = (0.299f * Color.red(p) + 0.587f * Color.green(p) + 0.114f * Color.blue(p)).toInt().coerceIn(0, 255)
            luma[i] = y
            hist[y]++
        }

        val low = percentileFromHistogram(hist, luma.size, 0.02f)
        val high = percentileFromHistogram(hist, luma.size, 0.96f)
        val span = (high - low).coerceAtLeast(30f)

        val outPixels = IntArray(pixels.size)
        for (i in pixels.indices) {
            val orig = luma[i].toFloat()
            val stretched = (((orig - low) / span) * 255f).coerceIn(0f, 255f)
            val blended = (orig * (1f - s) + stretched * s).toInt().coerceIn(0, 255)
            outPixels[i] = Color.rgb(blended, blended, blended)
        }

        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        output.setPixels(outPixels, 0, width, 0, 0, width, height)
        return output
    }

    /**
     * Eliminación moderada de ruido sal-y-pimienta preservando bordes y trazos finos.
     */
    fun applyModerateDenoise(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        val luma = IntArray(pixels.size)
        for (i in pixels.indices) {
            val p = pixels[i]
            luma[i] = (0.299f * Color.red(p) + 0.587f * Color.green(p) + 0.114f * Color.blue(p)).toInt()
        }

        val outPixels = IntArray(pixels.size)
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val c = luma[row + x]
                if (x == 0 || y == 0 || x == width - 1 || y == height - 1) {
                    outPixels[row + x] = Color.rgb(c, c, c)
                    continue
                }
                val neighbors = intArrayOf(
                    luma[row - width + x - 1], luma[row - width + x], luma[row - width + x + 1],
                    luma[row + x - 1], c, luma[row + x + 1],
                    luma[row + width + x - 1], luma[row + width + x], luma[row + width + x + 1]
                )
                neighbors.sort()
                val median = neighbors[4]
                // Mezclar solo cuando el píxel se desvía notoriamente como mota aislada
                val value = if (abs(c - median) > 28) median else ((c * 3 + median) / 4)
                outPixels[row + x] = Color.rgb(value, value, value)
            }
        }

        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        output.setPixels(outPixels, 0, width, 0, 0, width, height)
        return output
    }

    /**
     * Realce suave de trazos finos mediante máscara de enfoque (unsharp mask) 3×3.
     * Sustituye el kernel agresivo 5c-t-b-l-r para no quebrar serifas ni acentos.
     */
    fun applyFineStrokeEnhancement(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        val luma = IntArray(pixels.size)
        for (i in pixels.indices) {
            val p = pixels[i]
            luma[i] = (0.299f * Color.red(p) + 0.587f * Color.green(p) + 0.114f * Color.blue(p)).toInt()
        }

        val outPixels = IntArray(pixels.size)
        val amount = 0.55f
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val c = luma[row + x]
                if (x == 0 || y == 0 || x == width - 1 || y == height - 1) {
                    outPixels[row + x] = Color.rgb(c, c, c)
                    continue
                }
                val blur = (
                    luma[row - width + x - 1] + 2 * luma[row - width + x] + luma[row - width + x + 1] +
                        2 * luma[row + x - 1] + 4 * c + 2 * luma[row + x + 1] +
                        luma[row + width + x - 1] + 2 * luma[row + width + x] + luma[row + width + x + 1]
                    ) / 16f
                val sharpened = (c + amount * (c - blur)).toInt().coerceIn(0, 255)
                outPixels[row + x] = Color.rgb(sharpened, sharpened, sharpened)
            }
        }

        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        output.setPixels(outPixels, 0, width, 0, 0, width, height)
        return output
    }

    /**
     * Escala páginas pequeñas para mejorar el reconocimiento de tipografías reducidas,
     * limitando la dimensión máxima para proteger la memoria en dispositivos modestos.
     */
    fun upscaleIfNeeded(
        source: Bitmap,
        minDimension: Int = 1400,
        maxDimension: Int = 2600
    ): Bitmap {
        val currentMax = max(source.width, source.height)
        if (currentMax <= 0 || currentMax >= minDimension) return source
        val scale = (minDimension.toFloat() / currentMax.toFloat())
            .coerceAtMost(maxDimension.toFloat() / currentMax.toFloat())
            .coerceAtMost(2.2f)
        if (scale <= 1.05f) return source

        val newW = (source.width * scale).toInt().coerceAtMost(maxDimension)
        val newH = (source.height * scale).toInt().coerceAtMost(maxDimension)
        return Bitmap.createScaledBitmap(source, newW, newH, true)
    }

    /**
     * Recorta márgenes negros gruesos típicos de escáneres planos o fotografías de libro abierto.
     */
    fun trimScannerBorders(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        if (w < 64 || h < 64) return source

        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        fun isDarkPixel(p: Int): Boolean {
            val y = 0.299f * Color.red(p) + 0.587f * Color.green(p) + 0.114f * Color.blue(p)
            return y < 48f
        }

        val maxTrimX = (w * 0.12f).toInt()
        val maxTrimY = (h * 0.12f).toInt()

        var left = 0
        while (left < maxTrimX) {
            var dark = 0
            for (y in 0 until h step 4) if (isDarkPixel(pixels[y * w + left])) dark++
            if (dark.toFloat() / (h / 4f) > 0.72f) left++ else break
        }

        var right = w - 1
        while (right > w - 1 - maxTrimX) {
            var dark = 0
            for (y in 0 until h step 4) if (isDarkPixel(pixels[y * w + right])) dark++
            if (dark.toFloat() / (h / 4f) > 0.72f) right-- else break
        }

        var top = 0
        while (top < maxTrimY) {
            var dark = 0
            for (x in 0 until w step 4) if (isDarkPixel(pixels[top * w + x])) dark++
            if (dark.toFloat() / (w / 4f) > 0.72f) top++ else break
        }

        var bottom = h - 1
        while (bottom > h - 1 - maxTrimY) {
            var dark = 0
            for (x in 0 until w step 4) if (isDarkPixel(pixels[bottom * w + x])) dark++
            if (dark.toFloat() / (w / 4f) > 0.72f) bottom-- else break
        }

        val newW = right - left + 1
        val newH = bottom - top + 1
        if (newW < w * 0.7f || newH < h * 0.7f || (left == 0 && top == 0 && right == w - 1 && bottom == h - 1)) {
            return source
        }
        return Bitmap.createBitmap(source, left, top, newW, newH)
    }

    /**
     * Estima el ángulo de inclinación de las líneas de texto en el rango [-6°, +6°].
     */
    fun estimateSkewAngle(source: Bitmap): Float {
        val sampleMax = 180
        val scale = min(1f, sampleMax.toFloat() / max(source.width, source.height).coerceAtLeast(1))
        val sw = (source.width * scale).toInt().coerceAtLeast(24)
        val sh = (source.height * scale).toInt().coerceAtLeast(24)
        val sample = if (source.width != sw || source.height != sh) {
            Bitmap.createScaledBitmap(source, sw, sh, true)
        } else {
            source
        }

        try {
            val pixels = IntArray(sw * sh)
            sample.getPixels(pixels, 0, sw, 0, 0, sw, sh)
            var sum = 0L
            val luma = IntArray(pixels.size)
            for (i in pixels.indices) {
                val p = pixels[i]
                val y = (0.299f * Color.red(p) + 0.587f * Color.green(p) + 0.114f * Color.blue(p)).toInt()
                luma[i] = y
                sum += y
            }
            val threshold = ((sum / luma.size) * 0.85f).toInt().coerceIn(40, 200)

            var bestAngle = 0f
            var bestScore = -1.0
            val cx = sw / 2f
            val cy = sh / 2f

            var angle = -6.0f
            while (angle <= 6.01f) {
                val rad = Math.toRadians(angle.toDouble())
                val sinA = kotlin.math.sin(rad)
                val cosA = kotlin.math.cos(rad)
                val hist = IntArray(sh)

                for (y in 0 until sh step 2) {
                    val row = y * sw
                    val dy = y - cy
                    for (x in 0 until sw step 2) {
                        if (luma[row + x] < threshold) {
                            val dx = x - cx
                            val ry = (dx * sinA + dy * cosA + cy).toInt()
                            if (ry in 0 until sh) hist[ry]++
                        }
                    }
                }

                var score = 0.0
                for (i in 1 until sh) {
                    val diff = hist[i] - hist[i - 1]
                    score += diff * diff
                }
                if (score > bestScore) {
                    bestScore = score
                    bestAngle = angle
                }
                angle += 0.5f
            }
            return bestAngle
        } finally {
            if (sample !== source) sample.recycle()
        }
    }

    /**
     * Detecta si la página parece rotada 90° comparando varianza de proyecciones horizontal vs vertical.
     */
    fun detectOrientationHint(source: Bitmap): Int {
        val sampleMax = 160
        val scale = min(1f, sampleMax.toFloat() / max(source.width, source.height).coerceAtLeast(1))
        val sw = (source.width * scale).toInt().coerceAtLeast(24)
        val sh = (source.height * scale).toInt().coerceAtLeast(24)
        val sample = if (source.width != sw || source.height != sh) {
            Bitmap.createScaledBitmap(source, sw, sh, true)
        } else {
            source
        }

        try {
            val pixels = IntArray(sw * sh)
            sample.getPixels(pixels, 0, sw, 0, 0, sw, sh)
            val luma = IntArray(pixels.size)
            var sum = 0L
            for (i in pixels.indices) {
                val p = pixels[i]
                val y = (0.299f * Color.red(p) + 0.587f * Color.green(p) + 0.114f * Color.blue(p)).toInt()
                luma[i] = y
                sum += y
            }
            val thresh = ((sum / luma.size) * 0.82f).toInt().coerceIn(40, 205)

            val hProj = IntArray(sh)
            val vProj = IntArray(sw)
            var inkCount = 0
            for (y in 0 until sh) {
                val row = y * sw
                for (x in 0 until sw) {
                    if (luma[row + x] < thresh) {
                        hProj[y]++
                        vProj[x]++
                        inkCount++
                    }
                }
            }
            if (inkCount < (sw * sh * 0.01f)) return 0

            val hVar = normalizedProjectionVariance(hProj)
            val vVar = normalizedProjectionVariance(vProj)
            return if (vVar > hVar * 1.65f) 90 else 0
        } finally {
            if (sample !== source) sample.recycle()
        }
    }

    /**
     * Estima si el contenido principal está dispuesto en 1, 2 o 3 columnas.
     */
    fun estimateColumnCount(source: Bitmap): Int {
        val sampleMax = 200
        val scale = min(1f, sampleMax.toFloat() / max(source.width, source.height).coerceAtLeast(1))
        val sw = (source.width * scale).toInt().coerceAtLeast(32)
        val sh = (source.height * scale).toInt().coerceAtLeast(32)
        val sample = if (source.width != sw || source.height != sh) {
            Bitmap.createScaledBitmap(source, sw, sh, true)
        } else {
            source
        }

        try {
            val pixels = IntArray(sw * sh)
            sample.getPixels(pixels, 0, sw, 0, 0, sw, sh)
            var sum = 0L
            val luma = IntArray(pixels.size)
            for (i in pixels.indices) {
                val p = pixels[i]
                val y = (0.299f * Color.red(p) + 0.587f * Color.green(p) + 0.114f * Color.blue(p)).toInt()
                luma[i] = y
                sum += y
            }
            val thresh = ((sum / luma.size) * 0.85f).toInt().coerceIn(40, 205)

            // Analizar solo la banda central vertical (15%..85%) para ignorar encabezados/pies
            val yStart = (sh * 0.15f).toInt()
            val yEnd = (sh * 0.85f).toInt()
            val colInk = IntArray(sw)
            for (y in yStart until yEnd) {
                val row = y * sw
                for (x in 0 until sw) {
                    if (luma[row + x] < thresh) colInk[x]++
                }
            }

            val nonEmptyCols = colInk.filter { it > 0 }
            if (nonEmptyCols.isEmpty()) return 1
            val avgInk = nonEmptyCols.average().toFloat()
            val valleyThresh = (avgInk * 0.12f).coerceAtLeast(1f)

            // Buscar valles anchos internos con tinta significativa a ambos lados
            val leftBound = colInk.indexOfFirst { it > valleyThresh }.takeIf { it >= 0 } ?: return 1
            val rightBound = colInk.indexOfLast { it > valleyThresh }.takeIf { it > leftBound } ?: return 1
            val activeWidth = rightBound - leftBound
            if (activeWidth < sw * 0.4f) return 1

            var gutters = 0
            var inValley = false
            var valleyWidth = 0
            for (x in leftBound + (activeWidth * 0.2f).toInt() until rightBound - (activeWidth * 0.2f).toInt()) {
                if (colInk[x] <= valleyThresh) {
                    valleyWidth++
                    inValley = true
                } else {
                    if (inValley && valleyWidth >= max(3, (activeWidth * 0.035f).toInt())) {
                        gutters++
                    }
                    inValley = false
                    valleyWidth = 0
                }
            }
            return when {
                gutters >= 2 -> 3
                gutters == 1 -> 2
                else -> 1
            }
        } finally {
            if (sample !== source) sample.recycle()
        }
    }

    fun rotateBitmap(source: Bitmap, degrees: Float): Bitmap {
        if (abs(degrees) < 0.1f) return source
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    fun deskew(source: Bitmap): SkewCorrectionResult {
        val angle = estimateSkewAngle(source)
        if (abs(angle) < 0.6f) {
            return SkewCorrectionResult(bitmap = source, angleDegrees = 0f)
        }
        val rotated = rotateBitmap(source, -angle)
        return SkewCorrectionResult(bitmap = rotated, angleDegrees = -angle)
    }

    private fun toGrayscale(source: Bitmap): Bitmap {
        val output = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint().apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return output
    }

    private fun buildIntegralImages(
        luma: IntArray,
        width: Int,
        height: Int,
        integral: LongArray,
        integralSq: LongArray
    ) {
        val stride = width + 1
        for (y in 1..height) {
            var rowSum = 0L
            var rowSumSq = 0L
            val srcRow = (y - 1) * width
            val dstRow = y * stride
            val prevRow = (y - 1) * stride
            for (x in 1..width) {
                val v = luma[srcRow + x - 1].toLong()
                rowSum += v
                rowSumSq += v * v
                integral[dstRow + x] = integral[prevRow + x] + rowSum
                integralSq[dstRow + x] = integralSq[prevRow + x] + rowSumSq
            }
        }
    }

    private fun rectSum(integral: LongArray, stride: Int, x1: Int, y1: Int, x2: Int, y2: Int): Long {
        val a = integral[y1 * stride + x1]
        val b = integral[y1 * stride + (x2 + 1)]
        val c = integral[(y2 + 1) * stride + x1]
        val d = integral[(y2 + 1) * stride + (x2 + 1)]
        return d - b - c + a
    }

    private fun percentileFromHistogram(histogram: IntArray, total: Int, percentile: Float): Float {
        if (total <= 0) return 0f
        val target = (total * percentile).toInt().coerceIn(0, total - 1)
        var acc = 0
        for (i in histogram.indices) {
            acc += histogram[i]
            if (acc >= target) return i.toFloat()
        }
        return 255f
    }

    private fun bandMean(luma: FloatArray, width: Int, height: Int, xStart: Int, xEnd: Int): Float {
        var sum = 0.0
        var count = 0
        val xs = xStart.coerceIn(0, width)
        val xe = xEnd.coerceIn(xs, width)
        for (y in 0 until height) {
            val row = y * width
            for (x in xs until xe) {
                sum += luma[row + x]
                count++
            }
        }
        return if (count > 0) (sum / count).toFloat() else 0f
    }

    private fun normalizedProjectionVariance(proj: IntArray): Float {
        if (proj.isEmpty()) return 0f
        val mean = proj.average()
        if (mean <= 0.001) return 0f
        var sumSq = 0.0
        for (v in proj) {
            val d = (v - mean) / mean
            sumSq += d * d
        }
        return (sumSq / proj.size).toFloat()
    }
}
