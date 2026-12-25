package com.redstar.ai.feature.model3d

import android.graphics.Bitmap
import com.redstar.ai.domain.model.MaterialType
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Generates real seamless 256x256 procedural PBR albedo textures per part
 * (materialType + base color + secondary color).
 * Used simultaneously by:
 * 1) The real-time Z-buffer viewport software renderer (IntArray sampling)
 * 2) The glTF 2.0 Binary (.glb) exporter (embedded PNG baseColorTexture)
 */
object ProceduralTextures {

    const val TEX_SIZE = 128 // crisp, fast to generate & compact inside .glb

    data class TextureBuffer(
        val width: Int,
        val height: Int,
        val pixels: IntArray // ARGB_8888
    ) {
        fun sample(u: Float, v: Float): Int {
            var uu = u - floor(u)
            var vv = v - floor(v)
            if (uu < 0f) uu += 1f
            if (vv < 0f) vv += 1f
            val x = (uu * (width - 1)).toInt().coerceIn(0, width - 1)
            val y = ((1f - vv) * (height - 1)).toInt().coerceIn(0, height - 1)
            return pixels[y * width + x]
        }

        fun toPngBytes(): ByteArray {
            val bmp = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
            return try {
                val out = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.PNG, 92, out)
                out.toByteArray()
            } finally {
                bmp.recycle()
            }
        }
    }

    private val cache = ConcurrentHashMap<String, TextureBuffer>()

    fun getOrCreate(
        materialType: MaterialType,
        primaryHex: String,
        secondaryHex: String,
        size: Int = TEX_SIZE
    ): TextureBuffer {
        val key = "${materialType.id}|${primaryHex.uppercase()}|${secondaryHex.uppercase()}|$size"
        return cache.getOrPut(key) {
            generate(materialType, primaryHex, secondaryHex, size)
        }
    }

    fun clearCache() {
        cache.clear()
    }

    private fun generate(
        type: MaterialType,
        primaryHex: String,
        secondaryHex: String,
        size: Int
    ): TextureBuffer {
        val c1 = parseHexRgbF(primaryHex)
        val c2 = parseHexRgbF(secondaryHex)
        val pixels = IntArray(size * size)
        val inv = 1f / size

        for (y in 0 until size) {
            val v = y * inv
            for (x in 0 until size) {
                val u = x * inv
                val n1 = tileNoise(u * 8f, v * 8f, 8f)
                val n2 = tileNoise(u * 20f, v * 20f, 20f)
                val nFine = tileNoise(u * 40f, v * 40f, 40f)
                val fbm = n1 * 0.55f + n2 * 0.30f + nFine * 0.15f

                // Compute blend factor t (0 = primary, 1 = secondary) and value modulation
                var t = 0f
                var shade = 1f

                when (type) {
                    MaterialType.PAINTED_METAL -> {
                        // Subtle metallic flake + delicate panel seam lines near borders
                        val seam = if (u < 0.025f || u > 0.975f || v < 0.025f || v > 0.975f) 0.16f else 0f
                        t = (fbm * 0.16f + seam).coerceIn(0f, 1f)
                        shade = 0.94f + nFine * 0.09f - seam * 0.55f
                    }
                    MaterialType.BRUSHED_STEEL -> {
                        val streak = tileNoise(u * 3f, v * 48f, 48f)
                        val micro = tileNoise(u * 6f, v * 64f, 64f)
                        t = (streak * 0.35f + micro * 0.15f).coerceIn(0f, 1f)
                        shade = 0.88f + streak * 0.22f
                    }
                    MaterialType.GOLD_ORNATE -> {
                        val patina = fbm
                        val bevel = if (v < 0.08f || v > 0.92f) 0.32f else 0f
                        val fil = (sin(u * 12f * PI.toFloat()) * cos(v * 6f * PI.toFloat()) * 0.5f + 0.5f)
                        t = ((1f - patina) * 0.22f + bevel + if (fil > 0.85f && (v in 0.08f..0.22f || v in 0.78f..0.92f)) 0.35f else 0f).coerceIn(0f, 1f)
                        shade = 0.92f + patina * 0.16f
                    }
                    MaterialType.CARBON_FIBER -> {
                        val gx = floor(u * 24f).toInt()
                        val gy = floor(v * 24f).toInt()
                        val lx = (u * 24f) - gx
                        val ly = (v * 24f) - gy
                        val diag = ((gx + gy) and 1) == 0
                        val weave = if (diag) sin(lx * PI.toFloat()) else sin(ly * PI.toFloat())
                        t = if (diag) (0.2f + (1f - weave) * 0.55f) else (0.55f + (1f - weave) * 0.35f)
                        shade = 0.82f + weave * 0.32f
                    }
                    MaterialType.MATTE_PLASTIC -> {
                        t = (fbm * 0.14f).coerceIn(0f, 1f)
                        shade = 0.94f + nFine * 0.08f
                    }
                    MaterialType.CERAMIC -> {
                        val glaze = fbm * 0.10f
                        t = glaze.coerceIn(0f, 1f)
                        shade = 0.97f + n1 * 0.05f
                    }
                    MaterialType.WOOD -> {
                        val warp = n1 * 0.35f + n2 * 0.1f
                        val ring = sin(((u * 6f + warp) * 2f * PI.toFloat())) * 0.5f + 0.5f
                        val fiber = tileNoise(u * 40f, v * 4f, 40f)
                        t = (ring * 0.65f + fiber * 0.25f).coerceIn(0f, 1f)
                        shade = 0.86f + ring * 0.18f
                    }
                    MaterialType.STONE -> {
                        val crack = abs(n1 - 0.5f) * 2f
                        val vein = if (crack < 0.08f) 0.55f else 0f
                        t = (fbm * 0.52f + vein).coerceIn(0f, 1f)
                        shade = 0.78f + fbm * 0.32f - vein * 0.3f
                    }
                    MaterialType.LEATHER -> {
                        val pebble = abs(sin(u * 30f * PI.toFloat() + n1 * 3f) * cos(v * 30f * PI.toFloat() + n2 * 3f))
                        t = (fbm * 0.35f + (1f - pebble) * 0.25f).coerceIn(0f, 1f)
                        shade = 0.84f + pebble * 0.22f
                    }
                    MaterialType.FABRIC -> {
                        val warp = abs(sin(u * 36f * PI.toFloat()))
                        val weft = abs(sin(v * 36f * PI.toFloat()))
                        val weave = (warp * 0.5f + weft * 0.5f)
                        t = (1f - weave) * 0.45f + fbm * 0.18f
                        shade = 0.85f + weave * 0.22f
                    }
                    MaterialType.CRYSTAL -> {
                        val facet = ((floor(u * 6f + v * 3f) + floor(v * 5f - u * 2f)).toInt() and 3) / 3f
                        val edge = abs(sin((u * 6f + v * 4f) * PI.toFloat()))
                        t = (facet * 0.48f + (1f - edge) * 0.25f).coerceIn(0f, 1f)
                        shade = 0.90f + facet * 0.24f
                    }
                    MaterialType.EMISSIVE_NEON -> {
                        val pulse = sin(v * PI.toFloat())
                        t = ((1f - pulse) * 0.38f + n2 * 0.12f).coerceIn(0f, 1f)
                        shade = 0.95f + pulse * 0.18f
                    }
                    MaterialType.SKIN -> {
                        val blush = tileNoise(u * 5f, v * 5f, 5f)
                        t = (blush * 0.24f + nFine * 0.08f).coerceIn(0f, 1f)
                        shade = 0.95f + n2 * 0.07f
                    }
                    MaterialType.RUBBER -> {
                        val tread = if ((floor(v * 18f).toInt() and 1) == 0 && (u in 0.15f..0.85f)) 0.3f else 0f
                        t = (fbm * 0.18f + tread).coerceIn(0f, 1f)
                        shade = 0.84f + nFine * 0.14f - tread * 0.4f
                    }
                }

                // Subtle vertical ambient grounding gradient inside each part UV
                val vGrad = 0.92f + 0.12f * v
                val r = ((c1[0] * (1f - t) + c2[0] * t) * shade * vGrad).coerceIn(0f, 1f)
                val g = ((c1[1] * (1f - t) + c2[1] * t) * shade * vGrad).coerceIn(0f, 1f)
                val b = ((c1[2] * (1f - t) + c2[2] * t) * shade * vGrad).coerceIn(0f, 1f)

                pixels[y * size + x] = (0xFF shl 24) or
                    ((r * 255f).toInt().coerceIn(0, 255) shl 16) or
                    ((g * 255f).toInt().coerceIn(0, 255) shl 8) or
                    (b * 255f).toInt().coerceIn(0, 255)
            }
        }
        return TextureBuffer(size, size, pixels)
    }

    /** Periodic 2D smooth value noise so textures tile seamlessly across curved UVs. */
    private fun tileNoise(x: Float, y: Float, period: Float): Float {
        val ix = floor(x).toInt()
        val iy = floor(y).toInt()
        val fx = x - ix
        val fy = y - iy
        val sx = fx * fx * (3f - 2f * fx)
        val sy = fy * fy * (3f - 2f * fy)
        val p = period.toInt().coerceAtLeast(1)

        fun h(px: Int, py: Int): Float {
            val wx = ((px % p) + p) % p
            val wy = ((py % p) + p) % p
            var n = wx * 374761393 + wy * 668265263
            n = (n xor (n shr 13)) * 1274126177
            return ((n xor (n shr 16)) and 0xFFFF) / 65535f
        }

        val v00 = h(ix, iy)
        val v10 = h(ix + 1, iy)
        val v01 = h(ix, iy + 1)
        val v11 = h(ix + 1, iy + 1)
        val nx0 = v00 + (v10 - v00) * sx
        val nx1 = v01 + (v11 - v01) * sx
        return nx0 + (nx1 - nx0) * sy
    }

    fun parseHexRgbF(hex: String): FloatArray {
        val clean = hex.trim().removePrefix("#")
        val parsed = if (clean.length == 6) clean.toLongOrNull(16) ?: 0xCBD5E1L else 0xCBD5E1L
        return floatArrayOf(
            ((parsed shr 16) and 0xFF) / 255f,
            ((parsed shr 8) and 0xFF) / 255f,
            (parsed and 0xFF) / 255f
        )
    }
}
