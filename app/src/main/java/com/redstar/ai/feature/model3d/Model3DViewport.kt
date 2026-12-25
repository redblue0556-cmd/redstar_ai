package com.redstar.ai.feature.model3d

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.redstar.ai.core.ui.theme.CardSurface
import com.redstar.ai.core.ui.theme.CrimsonRed
import com.redstar.ai.core.ui.theme.DeepWine
import com.redstar.ai.core.ui.theme.MutedText
import com.redstar.ai.core.ui.theme.ObsidianBlack
import com.redstar.ai.core.ui.theme.PurpleAccent
import com.redstar.ai.core.ui.theme.StarWhite
import com.redstar.ai.domain.model.StudioLightingPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private data class Bounds3D(
    val cx: Float,
    val cy: Float,
    val cz: Float,
    val minY: Float,
    val radius: Float
)

private data class LightRig(
    val keyDir: FloatArray,
    val keyColor: FloatArray,
    val fillDir: FloatArray,
    val fillColor: FloatArray,
    val rimDir: FloatArray,
    val rimColor: FloatArray,
    val skyColor: FloatArray,
    val groundColor: FloatArray,
    val exposure: Float,
    val bgTop: Color,
    val bgMid: Color,
    val bgBottom: Color
)

private fun lightRigFor(preset: StudioLightingPreset): LightRig = when (preset) {
    StudioLightingPreset.NEUTRAL_STUDIO -> LightRig(
        keyDir = normalize3(0.48f, 0.72f, 0.62f),
        keyColor = floatArrayOf(1.95f, 1.92f, 1.88f),
        fillDir = normalize3(-0.72f, 0.28f, 0.45f),
        fillColor = floatArrayOf(0.58f, 0.62f, 0.70f),
        rimDir = normalize3(0.15f, 0.45f, -0.88f),
        rimColor = floatArrayOf(0.68f, 0.70f, 0.76f),
        skyColor = floatArrayOf(0.46f, 0.48f, 0.52f),
        groundColor = floatArrayOf(0.14f, 0.14f, 0.16f),
        exposure = 1.0f,
        bgTop = Color(0xFF23252D),
        bgMid = Color(0xFF191B22),
        bgBottom = Color(0xFF0E0F14)
    )
    StudioLightingPreset.DAYLIGHT -> LightRig(
        keyDir = normalize3(0.55f, 0.80f, 0.42f),
        keyColor = floatArrayOf(2.15f, 2.04f, 1.82f),
        fillDir = normalize3(-0.60f, 0.55f, 0.45f),
        fillColor = floatArrayOf(0.62f, 0.74f, 0.92f),
        rimDir = normalize3(-0.20f, 0.35f, -0.85f),
        rimColor = floatArrayOf(0.55f, 0.65f, 0.80f),
        skyColor = floatArrayOf(0.55f, 0.68f, 0.88f),
        groundColor = floatArrayOf(0.24f, 0.21f, 0.18f),
        exposure = 1.05f,
        bgTop = Color(0xFF334155),
        bgMid = Color(0xFF1E293B),
        bgBottom = Color(0xFF0F172A)
    )
    StudioLightingPreset.DRAMATIC -> LightRig(
        keyDir = normalize3(0.76f, 0.58f, 0.40f),
        keyColor = floatArrayOf(2.35f, 2.22f, 2.05f),
        fillDir = normalize3(-0.80f, 0.15f, 0.35f),
        fillColor = floatArrayOf(0.22f, 0.28f, 0.38f),
        rimDir = normalize3(-0.35f, 0.48f, -0.82f),
        rimColor = floatArrayOf(1.15f, 1.22f, 1.38f),
        skyColor = floatArrayOf(0.22f, 0.24f, 0.30f),
        groundColor = floatArrayOf(0.06f, 0.06f, 0.08f),
        exposure = 1.08f,
        bgTop = Color(0xFF14151C),
        bgMid = Color(0xFF0D0E14),
        bgBottom = Color(0xFF050508)
    )
    StudioLightingPreset.REDSTAR_NEON -> LightRig(
        keyDir = normalize3(0.45f, 0.72f, 0.60f),
        keyColor = floatArrayOf(1.65f, 1.62f, 1.68f),
        fillDir = normalize3(-0.78f, 0.25f, 0.20f),
        fillColor = floatArrayOf(0.75f, 0.14f, 0.28f),
        rimDir = normalize3(0.55f, 0.42f, -0.78f),
        rimColor = floatArrayOf(0.48f, 0.28f, 0.96f),
        skyColor = floatArrayOf(0.28f, 0.22f, 0.38f),
        groundColor = floatArrayOf(0.10f, 0.06f, 0.10f),
        exposure = 1.02f,
        bgTop = Color(0xFF21122C),
        bgMid = Color(0xFF130B19),
        bgBottom = Color(0xFF070609)
    )
}

/**
 * Real-time per-pixel Z-buffer PBR software renderer in pure Kotlin.
 * Features:
 * - Zero triangle sorting artifacts on intersecting meshes
 * - Smooth barycentric normal + UV interpolation
 * - Real procedural PBR texture sampling (matches embedded .glb PNG textures)
 * - Accurate linear-space energy-conserving lighting + studio IBL reflection + ACES tone mapping
 * - Soft radial ground contact shadow & studio floor grid
 */
@Composable
fun Model3DViewport(
    meshes: List<BuiltMeshData>,
    stats: BuiltAssetStats?,
    yawDeg: Float,
    pitchDeg: Float,
    zoom: Float,
    wireframe: Boolean,
    showGrid: Boolean,
    autoRotate: Boolean,
    lightingPreset: StudioLightingPreset,
    isGenerating: Boolean,
    onOrbitChange: (deltaYaw: Float, deltaPitch: Float, zoomFactor: Float) -> Unit,
    onAutoRotateTick: (deltaYaw: Float) -> Unit,
    onToggleWireframe: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggleAutoRotate: () -> Unit,
    onResetCamera: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(autoRotate, meshes.isNotEmpty(), isGenerating) {
        if (!autoRotate) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    onAutoRotateTick(dt * 22f)
                }
                lastNanos = now
            }
        }
    }

    val bounds = remember(meshes) { computeBounds(meshes) }
    val rig = remember(lightingPreset) { lightRigFor(lightingPreset) }
    var renderedBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // Precompute linear emissive RGB per mesh
    val meshEmissive = remember(meshes) {
        meshes.map { m ->
            val e = ProceduralTextures.parseHexRgbF(m.part.emissiveHex)
            floatArrayOf(e[0] * e[0], e[1] * e[1], e[2] * e[2])
        }
    }

    // Render Z-buffer frame off the UI thread for smooth 60fps interaction
    LaunchedEffect(meshes, yawDeg, pitchDeg, zoom, wireframe, lightingPreset) {
        if (meshes.isEmpty()) {
            renderedBitmap = null
            return@LaunchedEffect
        }
        val sizePx = if (autoRotate) 280 else 360
        val bmp = withContext(Dispatchers.Default) {
            renderZBufferFrame(
                sizePx = sizePx,
                meshes = meshes,
                meshEmissive = meshEmissive,
                bounds = bounds,
                yawDeg = yawDeg,
                pitchDeg = pitchDeg,
                zoom = zoom,
                rig = rig,
                wireframe = wireframe
            )
        }
        renderedBitmap = bmp
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = ObsidianBlack,
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(listOf(CrimsonRed.copy(alpha = 0.50f), PurpleAccent.copy(alpha = 0.35f)))
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(330.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(rig.bgTop, rig.bgMid, rig.bgBottom)))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        onOrbitChange(pan.x * 0.48f, -pan.y * 0.35f, gestureZoom)
                    }
                }
        ) {
            // Studio floor grid + soft contact shadow behind the Z-buffered model
            Canvas(modifier = Modifier.fillMaxSize()) {
                val yawRad = yawDeg * PI.toFloat() / 180f
                val pitchRad = pitchDeg * PI.toFloat() / 180f
                val cosY = cos(yawRad); val sinY = sin(yawRad)
                val cosP = cos(pitchRad); val sinP = sin(pitchRad)
                val minDim = size.minDimension
                val safeZoom = zoom.coerceIn(0.45f, 3.0f)
                val fitScale = (minDim * 0.34f / bounds.radius.coerceAtLeast(0.4f)) * safeZoom
                val camDist = 5.4f
                val cx = size.width * 0.5f
                val cy = size.height * 0.52f

                fun proj(wx: Float, wy: Float, wz: Float): Offset {
                    val x = (wx - bounds.cx) / bounds.radius.coerceAtLeast(0.4f) * 1.45f
                    val y = (wy - bounds.cy) / bounds.radius.coerceAtLeast(0.4f) * 1.45f
                    val z = (wz - bounds.cz) / bounds.radius.coerceAtLeast(0.4f) * 1.45f
                    val rx = x * cosY + z * sinY
                    val rz = -x * sinY + z * cosY
                    val ry = y * cosP - rz * sinP
                    val rz2 = y * sinP + rz * cosP
                    val persp = camDist / (camDist - rz2).coerceAtLeast(0.8f)
                    return Offset(cx + rx * fitScale * persp, cy - ry * fitScale * persp)
                }

                if (showGrid) {
                    val half = (bounds.radius * 1.38f).coerceAtLeast(1.6f)
                    val y = bounds.minY
                    val gridCol = Color.White.copy(alpha = 0.08f)
                    val axisX = CrimsonRed.copy(alpha = 0.42f)
                    val axisZ = PurpleAccent.copy(alpha = 0.42f)
                    for (i in -6..6) {
                        val t = i.toFloat() / 6f * half
                        drawLine(
                            color = if (i == 0) axisX else gridCol,
                            start = proj(bounds.cx - half, y, bounds.cz + t),
                            end = proj(bounds.cx + half, y, bounds.cz + t),
                            strokeWidth = if (i == 0) 2.0f else 1.0f
                        )
                        drawLine(
                            color = if (i == 0) axisZ else gridCol,
                            start = proj(bounds.cx + t, y, bounds.cz - half),
                            end = proj(bounds.cx + t, y, bounds.cz + half),
                            strokeWidth = if (i == 0) 2.0f else 1.0f
                        )
                    }
                }

                if (meshes.isNotEmpty()) {
                    // Soft contact shadow directly under model center
                    val baseCenter = proj(bounds.cx, bounds.minY, bounds.cz)
                    val shadowRadius = (minDim * 0.28f * safeZoom).coerceAtLeast(24f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.56f), Color.Transparent),
                            center = baseCenter,
                            radius = shadowRadius
                        ),
                        radius = shadowRadius,
                        center = baseCenter
                    )
                }
            }

            // Crisp Z-buffered PBR model image overlay
            renderedBitmap?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Preview model 3D",
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.Medium,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (meshes.isEmpty() && !isGenerating) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = DeepWine.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, CrimsonRed.copy(alpha = 0.5f)),
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.ViewInAr,
                                contentDescription = null,
                                tint = CrimsonRed,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Viewport PBR 3D Siap",
                        style = MaterialTheme.typography.titleMedium,
                        color = StarWhite
                    )
                    Text(
                        text = "Z-buffer • Smooth Normals • Embedded PBR Textures (.GLB)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText
                    )
                }
            }

            if (isGenerating) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = CardSurface.copy(alpha = 0.90f),
                    border = BorderStroke(1.dp, CrimsonRed.copy(alpha = 0.6f)),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = CrimsonRed,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Merakit mesh organik & tekstur PBR…",
                            style = MaterialTheme.typography.labelLarge,
                            color = StarWhite
                        )
                    }
                }
            }

            if (stats != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    val kb = max(1, stats.estimatedGlbBytes / 1024)
                    Text(
                        text = "${stats.triangleCount} tris • ${stats.partCount} parts • ${stats.textureCount} tex • ${kb} KB",
                        style = MaterialTheme.typography.labelSmall,
                        color = StarWhite,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Bottom-right Viewport Controls (48.dp touch targets!)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.58f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleAutoRotate,
                        modifier = Modifier.testTag("viewport_autorotate_button")
                    ) {
                        Icon(
                            imageVector = if (autoRotate) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (autoRotate) "Hentikan putaran otomatis" else "Putar otomatis",
                            tint = if (autoRotate) CrimsonRed else MutedText,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onToggleWireframe,
                        modifier = Modifier.testTag("viewport_wireframe_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ViewInAr,
                            contentDescription = "Mode Wireframe",
                            tint = if (wireframe) PurpleAccent else MutedText,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onToggleGrid,
                        modifier = Modifier.testTag("viewport_grid_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GridOn,
                            contentDescription = "Tampilkan grid lantai",
                            tint = if (showGrid) StarWhite else MutedText,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onResetCamera,
                        modifier = Modifier.testTag("viewport_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reset kamera",
                            tint = StarWhite,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (meshes.isNotEmpty()) {
                Text(
                    text = "Geser: Putar • Cubit: Zoom",
                    style = MaterialTheme.typography.labelSmall,
                    color = StarWhite.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 12.dp, bottom = 14.dp)
                )
            }
        }
    }
}

private fun renderZBufferFrame(
    sizePx: Int,
    meshes: List<BuiltMeshData>,
    meshEmissive: List<FloatArray>,
    bounds: Bounds3D,
    yawDeg: Float,
    pitchDeg: Float,
    zoom: Float,
    rig: LightRig,
    wireframe: Boolean
): Bitmap {
    val w = sizePx
    val h = sizePx
    val pixels = IntArray(w * h)
    val zBuf = FloatArray(w * h) { Float.NEGATIVE_INFINITY }

    val yawRad = yawDeg * PI.toFloat() / 180f
    val pitchRad = pitchDeg * PI.toFloat() / 180f
    val cosY = cos(yawRad); val sinY = sin(yawRad)
    val cosP = cos(pitchRad); val sinP = sin(pitchRad)

    val normFactor = 1.45f / bounds.radius.coerceAtLeast(0.4f)
    val fitScale = w * 0.34f * zoom.coerceIn(0.45f, 3.0f)
    val camDist = 5.4f
    val halfW = w * 0.5f
    val halfH = h * 0.52f

    // Half-vectors for specular Blinn/GGX approximation
    val hKey = normalize3(rig.keyDir[0], rig.keyDir[1], rig.keyDir[2] + 1f)
    val hFill = normalize3(rig.fillDir[0], rig.fillDir[1], rig.fillDir[2] + 1f)

    meshes.forEachIndexed { mIdx, mesh ->
        val verts = mesh.vertices
        val norms = mesh.normals
        val uvs = mesh.uvs
        val idx = mesh.indices
        val tex = mesh.texture
        val emis = meshEmissive[mIdx]
        val metallic = mesh.part.metallic.coerceIn(0f, 1f)
        val roughness = mesh.part.roughness.coerceIn(0.08f, 1f)
        val specPow = (4.0 + (1.0 - roughness).pow(2.2) * 110.0).toFloat()
        val specStrength = (0.12f + (1f - roughness) * 0.72f)
        val vCount = verts.size / 3

        val px = FloatArray(vCount)
        val py = FloatArray(vCount)
        val pz = FloatArray(vCount)
        val rnx = FloatArray(vCount)
        val rny = FloatArray(vCount)
        val rnz = FloatArray(vCount)

        for (i in 0 until vCount) {
            val x = (verts[i * 3] - bounds.cx) * normFactor
            val y = (verts[i * 3 + 1] - bounds.cy) * normFactor
            val z = (verts[i * 3 + 2] - bounds.cz) * normFactor

            val rx = x * cosY + z * sinY
            val rz = -x * sinY + z * cosY
            val ry = y * cosP - rz * sinP
            val rz2 = y * sinP + rz * cosP
            val persp = camDist / (camDist - rz2).coerceAtLeast(0.8f)

            px[i] = halfW + rx * fitScale * persp
            py[i] = halfH - ry * fitScale * persp
            pz[i] = rz2

            val nx = norms[i * 3]
            val ny = norms[i * 3 + 1]
            val nz = norms[i * 3 + 2]
            val tnx = nx * cosY + nz * sinY
            val tnz = -nx * sinY + nz * cosY
            val tny = ny * cosP - tnz * sinP
            val tnz2 = ny * sinP + tnz * cosP
            val nl = sqrt(tnx * tnx + tny * tny + tnz2 * tnz2).coerceAtLeast(1e-5f)
            rnx[i] = tnx / nl
            rny[i] = tny / nl
            rnz[i] = tnz2 / nl
        }

        for (t in idx.indices step 3) {
            val a = idx[t]; val b = idx[t + 1]; val c = idx[t + 2]
            val x0 = px[a]; val y0 = py[a]; val z0 = pz[a]
            val x1 = px[b]; val y1 = py[b]; val z1 = pz[b]
            val x2 = px[c]; val y2 = py[c]; val z2 = pz[c]

            val area = (x1 - x0) * (y2 - y0) - (y1 - y0) * (x2 - x0)
            if (area == 0f || (area > 0f && !wireframe && area < 0.05f)) continue

            val invArea = 1f / area
            val minX = max(0, min(x0, min(x1, x2)).toInt())
            val maxX = min(w - 1, max(x0, max(x1, x2)).toInt() + 1)
            val minY = max(0, min(y0, min(y1, y2)).toInt())
            val maxY = min(h - 1, max(y0, max(y1, y2)).toInt() + 1)
            if (minX > maxX || minY > maxY) continue

            val ua = uvs[a * 2]; val va = uvs[a * 2 + 1]
            val ub = uvs[b * 2]; val vb = uvs[b * 2 + 1]
            val uc = uvs[c * 2]; val vc = uvs[c * 2 + 1]

            val nxa = rnx[a]; val nya = rny[a]; val nza = rnz[a]
            val nxb = rnx[b]; val nyb = rny[b]; val nzb = rnz[b]
            val nxc = rnx[c]; val nyc = rny[c]; val nzc = rnz[c]

            for (sy in minY..maxY) {
                val pyS = sy + 0.5f
                val rowOff = sy * w
                for (sx in minX..maxX) {
                    val pxS = sx + 0.5f
                    val w0 = ((x1 - pxS) * (y2 - pyS) - (y1 - pyS) * (x2 - pxS)) * invArea
                    val w1 = ((x2 - pxS) * (y0 - pyS) - (y2 - pyS) * (x0 - pxS)) * invArea
                    val w2 = 1f - w0 - w1
                    if (w0 < -0.002f || w1 < -0.002f || w2 < -0.002f) continue

                    val depth = w0 * z0 + w1 * z1 + w2 * z2
                    val pIdx = rowOff + sx
                    if (depth <= zBuf[pIdx]) continue
                    zBuf[pIdx] = depth

                    if (wireframe) {
                        val edge = min(w0, min(w1, w2))
                        if (edge < 0.055f) {
                            pixels[pIdx] = 0xFFE2E8F0.toInt()
                            continue
                        }
                    }

                    // Sample procedural PBR texture & convert sRGB -> linear
                    val u = w0 * ua + w1 * ub + w2 * uc
                    val v = w0 * va + w1 * vb + w2 * vc
                    val argb = tex.sample(u, v)
                    val sr = ((argb shr 16) and 0xFF) / 255f
                    val sg = ((argb shr 8) and 0xFF) / 255f
                    val sb = (argb and 0xFF) / 255f
                    val ar = sr * sr
                    val ag = sg * sg
                    val ab = sb * sb

                    // Smooth interpolated normal (two-sided flip keeps interior faces lit cleanly)
                    var nx = w0 * nxa + w1 * nxb + w2 * nxc
                    var ny = w0 * nya + w1 * nyb + w2 * nyc
                    var nz = w0 * nza + w1 * nzb + w2 * nzc
                    val nl = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                    nx /= nl; ny /= nl; nz /= nl
                    if (nz < 0f) {
                        nx = -nx; ny = -ny; nz = -nz
                    }

                    // Energy-conserving PBR diffuse + specular (metals tint specular with albedo!)
                    val diffScale = (1f - metallic * 0.85f)
                    val ndv = max(0f, nz)
                    val ndlKey = max(0f, nx * rig.keyDir[0] + ny * rig.keyDir[1] + nz * rig.keyDir[2])
                    val ndlFill = max(0f, nx * rig.fillDir[0] + ny * rig.fillDir[1] + nz * rig.fillDir[2])
                    val ndlRim = max(0f, nx * rig.rimDir[0] + ny * rig.rimDir[1] + nz * rig.rimDir[2])

                    // Studio hemisphere IBL ambient + sky reflection
                    val hemi = ny * 0.5f + 0.5f
                    val ambR = rig.groundColor[0] * (1f - hemi) + rig.skyColor[0] * hemi
                    val ambG = rig.groundColor[1] * (1f - hemi) + rig.skyColor[1] * hemi
                    val ambB = rig.groundColor[2] * (1f - hemi) + rig.skyColor[2] * hemi

                    val ndhKey = max(0f, nx * hKey[0] + ny * hKey[1] + nz * hKey[2])
                    val ndhFill = max(0f, nx * hFill[0] + ny * hFill[1] + nz * hFill[2])
                    val specKey = ndhKey.pow(specPow) * specStrength * ndlKey
                    val specFill = ndhFill.pow(specPow * 0.5f) * specStrength * 0.3f

                    // Schlick Fresnel grazing reflection
                    val oneMinusNdv = 1f - ndv
                    val fresnel = oneMinusNdv * oneMinusNdv * oneMinusNdv * oneMinusNdv
                    val f0r = 0.04f * (1f - metallic) + ar * metallic
                    val f0g = 0.04f * (1f - metallic) + ag * metallic
                    val f0b = 0.04f * (1f - metallic) + ab * metallic

                    // Environment reflection vector Y component for crisp metallic sky/ground sheen
                    val reflY = 2f * nz * ny
                    val envT = (reflY * 0.5f + 0.5f).coerceIn(0f, 1f)
                    val envR = (rig.groundColor[0] * (1f - envT) + rig.skyColor[0] * envT * 2.1f) * (1f - roughness * 0.65f)
                    val envG = (rig.groundColor[1] * (1f - envT) + rig.skyColor[1] * envT * 2.1f) * (1f - roughness * 0.65f)
                    val envB = (rig.groundColor[2] * (1f - envT) + rig.skyColor[2] * envT * 2.1f) * (1f - roughness * 0.65f)

                    val rimFactor = (0.2f + 0.8f * fresnel) * (0.25f + ndlRim * 0.75f) * (1f - ndv * 0.55f)

                    val diffR = ar * diffScale * (ambR + rig.keyColor[0] * ndlKey * 0.78f + rig.fillColor[0] * ndlFill * 0.55f)
                    val diffG = ag * diffScale * (ambG + rig.keyColor[1] * ndlKey * 0.78f + rig.fillColor[1] * ndlFill * 0.55f)
                    val diffB = ab * diffScale * (ambB + rig.keyColor[2] * ndlKey * 0.78f + rig.fillColor[2] * ndlFill * 0.55f)

                    val refAmt = (fresnel * (0.55f - roughness * 0.35f) + metallic * 0.55f).coerceIn(0f, 0.95f)
                    val lr = (diffR + (f0r + (1f - f0r) * fresnel) * (specKey * rig.keyColor[0] + specFill * rig.fillColor[0]) + envR * f0r * refAmt * 1.4f + rig.rimColor[0] * rimFactor * 0.55f + emis[0] * 1.35f) * rig.exposure
                    val lg = (diffG + (f0g + (1f - f0g) * fresnel) * (specKey * rig.keyColor[1] + specFill * rig.fillColor[1]) + envG * f0g * refAmt * 1.4f + rig.rimColor[1] * rimFactor * 0.55f + emis[1] * 1.35f) * rig.exposure
                    val lb = (diffB + (f0b + (1f - f0b) * fresnel) * (specKey * rig.keyColor[2] + specFill * rig.fillColor[2]) + envB * f0b * refAmt * 1.4f + rig.rimColor[2] * rimFactor * 0.55f + emis[2] * 1.35f) * rig.exposure

                    // ACES Filmic Tone Mapping + Linear -> sRGB
                    val outR = (sqrt(acesFilm(lr)) * 255f).toInt().coerceIn(0, 255)
                    val outG = (sqrt(acesFilm(lg)) * 255f).toInt().coerceIn(0, 255)
                    val outB = (sqrt(acesFilm(lb)) * 255f).toInt().coerceIn(0, 255)
                    pixels[pIdx] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
                }
            }
        }
    }

    return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
}

private fun acesFilm(x: Float): Float {
    if (x <= 0f) return 0f
    val num = x * (2.51f * x + 0.03f)
    val den = x * (2.43f * x + 0.59f) + 0.14f
    return (num / den).coerceIn(0f, 1f)
}

private fun computeBounds(meshes: List<BuiltMeshData>): Bounds3D {
    if (meshes.isEmpty()) return Bounds3D(0f, 0.5f, 0f, 0f, 1.5f)
    var minX = Float.POSITIVE_INFINITY; var maxX = Float.NEGATIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY
    var minZ = Float.POSITIVE_INFINITY; var maxZ = Float.NEGATIVE_INFINITY
    meshes.forEach { m ->
        val v = m.vertices
        for (i in v.indices step 3) {
            val x = v[i]; val y = v[i + 1]; val z = v[i + 2]
            if (x < minX) minX = x; if (x > maxX) maxX = x
            if (y < minY) minY = y; if (y > maxY) maxY = y
            if (z < minZ) minZ = z; if (z > maxZ) maxZ = z
        }
    }
    val cx = (minX + maxX) * 0.5f
    val cy = (minY + maxY) * 0.5f
    val cz = (minZ + maxZ) * 0.5f
    val spanX = maxX - minX
    val spanY = maxY - minY
    val spanZ = maxZ - minZ
    val radius = (sqrt(spanX * spanX + spanY * spanY + spanZ * spanZ) * 0.5f).coerceAtLeast(0.45f)
    return Bounds3D(cx, cy, cz, minY, radius)
}

private fun normalize3(x: Float, y: Float, z: Float): FloatArray {
    val len = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-5f)
    return floatArrayOf(x / len, y / len, z / len)
}
