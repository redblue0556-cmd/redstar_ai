package com.redstar.ai.feature.model3d

import com.redstar.ai.domain.model.MeshPart3D
import com.redstar.ai.domain.model.MeshShapeType
import com.redstar.ai.domain.model.Model3DAsset
import com.redstar.ai.domain.model.Vec3
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

data class BuiltMeshData(
    val vertices: FloatArray, // packed x,y,z
    val normals: FloatArray,  // packed nx,ny,nz
    val uvs: FloatArray,      // packed u,v
    val indices: IntArray,    // outward CCW triangle indices
    val part: MeshPart3D,
    val displayName: String,
    val texture: ProceduralTextures.TextureBuffer
)

data class BuiltAssetStats(
    val partCount: Int,
    val vertexCount: Int,
    val triangleCount: Int,
    val textureCount: Int,
    val estimatedGlbBytes: Int
)

/**
 * Generates high-quality smooth/organic triangle meshes with UVs, bilateral X symmetry,
 * and embedded PNG procedural PBR textures in spec-compliant glTF 2.0 Binary (.glb) & .obj.
 */
object GlbExporter {

    fun buildMeshes(asset: Model3DAsset, lowPolyOverride: Boolean = false): List<BuiltMeshData> {
        val isLowPoly = lowPolyOverride || asset.style.name == "LOW_POLY"
        val segs = if (isLowPoly) 10 else 22
        val result = ArrayList<BuiltMeshData>(asset.parts.size * 2)

        asset.parts.filter { it.visible }.forEach { part ->
            val raw = when (part.shape) {
                MeshShapeType.BOX -> createBox()
                MeshShapeType.ROUNDED_BOX -> createRoundedBox(if (isLowPoly) 8 else 14, part.taper)
                MeshShapeType.PYRAMID -> createPyramid()
                MeshShapeType.CYLINDER -> createTaperedCylinder(segs, 1.0f)
                MeshShapeType.TAPERED_CYLINDER -> createTaperedCylinder(segs, part.taper.coerceIn(0.08f, 2.5f))
                MeshShapeType.CONE -> createCone(segs)
                MeshShapeType.SPHERE -> createSphere(segs, (segs / 2 + 2).coerceAtLeast(8))
                MeshShapeType.HEMISPHERE -> createHemisphere(segs, (segs / 2).coerceAtLeast(6))
                MeshShapeType.TORUS -> createTorus(segs, (segs / 2).coerceAtLeast(10), 0.36f, 0.14f, 360f)
                MeshShapeType.CAPSULE -> createCapsule(segs, (segs / 2).coerceAtLeast(8))
                MeshShapeType.DIAMOND_BLADE -> createDiamondBlade(part.taper.coerceIn(0.15f, 1.4f))
                MeshShapeType.WEDGE_WING -> createWedgeWing(part.taper.coerceIn(0.1f, 1.2f))
                MeshShapeType.LATHE -> createLathe(segs, part.profile)
                MeshShapeType.ARCH -> createArch(segs, (segs / 2).coerceAtLeast(8), part.arcDeg.coerceIn(25f, 340f))
            }

            val tex = ProceduralTextures.getOrCreate(
                materialType = part.materialType,
                primaryHex = part.colorHex,
                secondaryHex = part.secondaryColorHex
            )

            val transformed = transformMesh(raw, part, mirroredX = false)
            result.add(
                BuiltMeshData(
                    vertices = transformed.vertices,
                    normals = transformed.normals,
                    uvs = transformed.uvs,
                    indices = transformed.indices,
                    part = part,
                    displayName = if (part.mirrorX) "${part.name}_L" else part.name,
                    texture = tex
                )
            )

            if (part.mirrorX && abs(part.position.x) > 0.01f) {
                val mirrored = transformMesh(raw, part, mirroredX = true)
                result.add(
                    BuiltMeshData(
                        vertices = mirrored.vertices,
                        normals = mirrored.normals,
                        uvs = mirrored.uvs,
                        indices = mirrored.indices,
                        part = part,
                        displayName = "${part.name}_R",
                        texture = tex
                    )
                )
            }
        }
        return result
    }

    fun computeStats(asset: Model3DAsset, prebuilt: List<BuiltMeshData>? = null): BuiltAssetStats {
        val meshes = prebuilt ?: buildMeshes(asset)
        val verts = meshes.sumOf { it.vertices.size / 3 }
        val tris = meshes.sumOf { it.indices.size / 3 }
        val texCount = meshes.map { it.texture }.distinctBy { System.identityHashCode(it) }.size
        val glbSize = exportToGlb(asset, meshes).size
        return BuiltAssetStats(meshes.size, verts, tris, texCount, glbSize)
    }

    fun exportToGlb(asset: Model3DAsset, prebuilt: List<BuiltMeshData>? = null): ByteArray {
        val meshes = prebuilt ?: buildMeshes(asset)
        if (meshes.isEmpty()) return ByteArray(0)

        val binStream = ByteArrayOutputStream()
        val bufferViews = JSONArray()
        val accessors = JSONArray()
        val samplers = JSONArray()
        val images = JSONArray()
        val textures = JSONArray()
        val materials = JSONArray()
        val gltfMeshes = JSONArray()
        val nodes = JSONArray()
        val sceneNodes = JSONArray()

        // Default linear wrapping sampler
        samplers.put(JSONObject().apply {
            put("magFilter", 9729) // LINEAR
            put("minFilter", 9987) // LINEAR_MIPMAP_LINEAR
            put("wrapS", 10497)    // REPEAT
            put("wrapT", 10497)    // REPEAT
        })

        fun pad4(stream: ByteArrayOutputStream) {
            while (stream.size() % 4 != 0) stream.write(0)
        }

        fun appendBytes(bytes: ByteArray, target: Int? = null): Int {
            pad4(binStream)
            val byteOffset = binStream.size()
            binStream.write(bytes)
            val bvIndex = bufferViews.length()
            bufferViews.put(JSONObject().apply {
                put("buffer", 0)
                put("byteOffset", byteOffset)
                put("byteLength", bytes.size)
                if (target != null) put("target", target)
            })
            return bvIndex
        }

        fun appendFloatArray(
            arr: FloatArray,
            target: Int,
            type: String,
            count: Int,
            minVec: FloatArray? = null,
            maxVec: FloatArray? = null
        ): Int {
            val bb = ByteBuffer.allocate(arr.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            arr.forEach { bb.putFloat(it) }
            val bvIndex = appendBytes(bb.array(), target)
            val accIndex = accessors.length()
            accessors.put(JSONObject().apply {
                put("bufferView", bvIndex)
                put("componentType", 5126) // FLOAT
                put("count", count)
                put("type", type)
                if (minVec != null) put("min", JSONArray(minVec.map { it.toDouble() }))
                if (maxVec != null) put("max", JSONArray(maxVec.map { it.toDouble() }))
            })
            return accIndex
        }

        fun appendIndexArray(arr: IntArray, count: Int): Int {
            val bb = ByteBuffer.allocate(arr.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            arr.forEach { bb.putInt(it) }
            val bvIndex = appendBytes(bb.array(), 34963)
            val accIndex = accessors.length()
            accessors.put(JSONObject().apply {
                put("bufferView", bvIndex)
                put("componentType", 5125) // UNSIGNED_INT
                put("count", count)
                put("type", "SCALAR")
            })
            return accIndex
        }

        // Deduplicate embedded PNG textures by material/color key
        val textureIndexMap = HashMap<String, Int>()
        fun getOrEmbedTexture(mesh: BuiltMeshData): Int {
            val p = mesh.part
            val key = "${p.materialType.id}|${p.colorHex.uppercase()}|${p.secondaryColorHex.uppercase()}"
            textureIndexMap[key]?.let { return it }

            val pngBytes = mesh.texture.toPngBytes()
            val bvIndex = appendBytes(pngBytes, target = null)
            val imgIndex = images.length()
            images.put(JSONObject().apply {
                put("bufferView", bvIndex)
                put("mimeType", "image/png")
            })
            val texIndex = textures.length()
            textures.put(JSONObject().apply {
                put("sampler", 0)
                put("source", imgIndex)
            })
            textureIndexMap[key] = texIndex
            return texIndex
        }

        meshes.forEachIndexed { idx, mesh ->
            val vertCount = mesh.vertices.size / 3
            val minV = floatArrayOf(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
            val maxV = floatArrayOf(Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY)
            for (i in 0 until vertCount) {
                val x = mesh.vertices[i * 3]
                val y = mesh.vertices[i * 3 + 1]
                val z = mesh.vertices[i * 3 + 2]
                if (x < minV[0]) minV[0] = x
                if (y < minV[1]) minV[1] = y
                if (z < minV[2]) minV[2] = z
                if (x > maxV[0]) maxV[0] = x
                if (y > maxV[1]) maxV[1] = y
                if (z > maxV[2]) maxV[2] = z
            }

            val posAcc = appendFloatArray(mesh.vertices, 34962, "VEC3", vertCount, minV, maxV)
            val normAcc = appendFloatArray(mesh.normals, 34962, "VEC3", vertCount)
            val uvAcc = appendFloatArray(mesh.uvs, 34962, "VEC2", vertCount)
            val idxAcc = appendIndexArray(mesh.indices, mesh.indices.size)
            val texIdx = getOrEmbedTexture(mesh)

            val emissiveRgb = parseHexRgb(mesh.part.emissiveHex)
            val matIndex = materials.length()
            materials.put(JSONObject().apply {
                put("name", "${mesh.displayName}_mat")
                put("doubleSided", true)
                put("pbrMetallicRoughness", JSONObject().apply {
                    put("baseColorTexture", JSONObject().apply {
                        put("index", texIdx)
                        put("texCoord", 0)
                    })
                    put("baseColorFactor", JSONArray(listOf(1.0, 1.0, 1.0, 1.0)))
                    put("metallicFactor", mesh.part.metallic.coerceIn(0f, 1f).toDouble())
                    put("roughnessFactor", mesh.part.roughness.coerceIn(0.06f, 1f).toDouble())
                })
                if (emissiveRgb[0] > 0.02 || emissiveRgb[1] > 0.02 || emissiveRgb[2] > 0.02) {
                    put("emissiveFactor", JSONArray(listOf(emissiveRgb[0], emissiveRgb[1], emissiveRgb[2])))
                }
            })

            val meshIndex = gltfMeshes.length()
            gltfMeshes.put(JSONObject().apply {
                put("name", mesh.displayName.ifBlank { "Part_$idx" })
                put("primitives", JSONArray().put(JSONObject().apply {
                    put("attributes", JSONObject().apply {
                        put("POSITION", posAcc)
                        put("NORMAL", normAcc)
                        put("TEXCOORD_0", uvAcc)
                    })
                    put("indices", idxAcc)
                    put("material", matIndex)
                }))
            })

            val nodeIndex = nodes.length()
            nodes.put(JSONObject().apply {
                put("name", mesh.displayName.ifBlank { "Node_$idx" })
                put("mesh", meshIndex)
            })
            sceneNodes.put(nodeIndex)
        }

        pad4(binStream)
        val binBytes = binStream.toByteArray()

        val jsonRoot = JSONObject().apply {
            put("asset", JSONObject().apply {
                put("version", "2.0")
                put("generator", "RedStar AI 3D Studio v2")
            })
            put("scene", 0)
            put("scenes", JSONArray().put(JSONObject().apply {
                put("name", asset.title.ifBlank { "RedStarModel" })
                put("nodes", sceneNodes)
            }))
            put("nodes", nodes)
            put("meshes", gltfMeshes)
            put("materials", materials)
            put("samplers", samplers)
            put("images", images)
            put("textures", textures)
            put("bufferViews", bufferViews)
            put("accessors", accessors)
            put("buffers", JSONArray().put(JSONObject().apply {
                put("byteLength", binBytes.size)
            }))
        }

        val jsonRaw = jsonRoot.toString().toByteArray(Charsets.UTF_8)
        val jsonPad = (4 - (jsonRaw.size % 4)) % 4
        val jsonBytes = ByteArray(jsonRaw.size + jsonPad) { idx ->
            if (idx < jsonRaw.size) jsonRaw[idx] else 0x20.toByte()
        }

        val totalLength = 12 + 8 + jsonBytes.size + 8 + binBytes.size
        val out = ByteBuffer.allocate(totalLength).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(0x46546C67) // "glTF"
        out.putInt(2)
        out.putInt(totalLength)
        out.putInt(jsonBytes.size)
        out.putInt(0x4E4F534A) // "JSON"
        out.put(jsonBytes)
        out.putInt(binBytes.size)
        out.putInt(0x004E4942) // "BIN\0"
        out.put(binBytes)

        return out.array()
    }

    fun exportToObj(asset: Model3DAsset): String {
        val sb = StringBuilder()
        sb.appendLine("# Exported by RedStar AI 3D Studio v2")
        sb.appendLine("# Model: ${asset.title}")
        var vertexOffset = 1
        buildMeshes(asset).forEach { mesh ->
            sb.appendLine("o ${mesh.displayName.replace(" ", "_")}")
            val vCount = mesh.vertices.size / 3
            for (i in 0 until vCount) {
                sb.appendLine("v ${mesh.vertices[i * 3]} ${mesh.vertices[i * 3 + 1]} ${mesh.vertices[i * 3 + 2]}")
            }
            for (i in 0 until vCount) {
                sb.appendLine("vt ${mesh.uvs[i * 2]} ${mesh.uvs[i * 2 + 1]}")
            }
            for (i in 0 until vCount) {
                sb.appendLine("vn ${mesh.normals[i * 3]} ${mesh.normals[i * 3 + 1]} ${mesh.normals[i * 3 + 2]}")
            }
            for (i in mesh.indices.indices step 3) {
                val a = mesh.indices[i] + vertexOffset
                val b = mesh.indices[i + 1] + vertexOffset
                val c = mesh.indices[i + 2] + vertexOffset
                sb.appendLine("f $a/$a/$a $b/$b/$b $c/$c/$c")
            }
            vertexOffset += vCount
        }
        return sb.toString()
    }

    fun parseHexRgb(hex: String): DoubleArray {
        val clean = hex.trim().removePrefix("#")
        val parsed = if (clean.length == 6) clean.toLongOrNull(16) ?: 0xCBD5E1L else 0xCBD5E1L
        return doubleArrayOf(
            ((parsed shr 16) and 0xFF) / 255.0,
            ((parsed shr 8) and 0xFF) / 255.0,
            (parsed and 0xFF) / 255.0
        )
    }

    private data class RawMesh(
        val vertices: FloatArray,
        val normals: FloatArray,
        val uvs: FloatArray,
        val indices: IntArray
    )

    private fun transformMesh(raw: RawMesh, part: MeshPart3D, mirroredX: Boolean): RawMesh {
        val vCount = raw.vertices.size / 3
        val outV = FloatArray(raw.vertices.size)
        val outN = FloatArray(raw.normals.size)

        val rxDeg = part.rotationDeg.x
        val ryDeg = if (mirroredX) -part.rotationDeg.y else part.rotationDeg.y
        val rzDeg = if (mirroredX) -part.rotationDeg.z else part.rotationDeg.z

        val rx = Math.toRadians(rxDeg.toDouble())
        val ry = Math.toRadians(ryDeg.toDouble())
        val rz = Math.toRadians(rzDeg.toDouble())
        val cx = cos(rx).toFloat(); val sx = sin(rx).toFloat()
        val cy = cos(ry).toFloat(); val sy = sin(ry).toFloat()
        val cz = cos(rz).toFloat(); val sz = sin(rz).toFloat()

        fun rot(p: Vec3): Vec3 {
            val y1 = p.y * cx - p.z * sx
            val z1 = p.y * sx + p.z * cx
            val x1 = p.x
            val x2 = x1 * cy + z1 * sy
            val z2 = -x1 * sy + z1 * cy
            val y2 = y1
            val x3 = x2 * cz - y2 * sz
            val y3 = x2 * sz + y2 * cz
            return Vec3(x3, y3, z2)
        }

        val scaleX = part.scale.x.coerceIn(0.04f, 8f)
        val scaleY = part.scale.y.coerceIn(0.04f, 8f)
        val scaleZ = part.scale.z.coerceIn(0.04f, 8f)
        val posX = if (mirroredX) -part.position.x else part.position.x
        val flip = if (mirroredX) -1f else 1f

        for (i in 0 until vCount) {
            val localX = raw.vertices[i * 3] * flip * scaleX
            val localY = raw.vertices[i * 3 + 1] * scaleY
            val localZ = raw.vertices[i * 3 + 2] * scaleZ
            val rv = rot(Vec3(localX, localY, localZ))
            outV[i * 3] = rv.x + posX
            outV[i * 3 + 1] = rv.y + part.position.y
            outV[i * 3 + 2] = rv.z + part.position.z

            val rn = rot(
                Vec3(
                    raw.normals[i * 3] * flip / scaleX,
                    raw.normals[i * 3 + 1] / scaleY,
                    raw.normals[i * 3 + 2] / scaleZ
                )
            )
            val len = sqrt(rn.x * rn.x + rn.y * rn.y + rn.z * rn.z).coerceAtLeast(1e-5f)
            outN[i * 3] = rn.x / len
            outN[i * 3 + 1] = rn.y / len
            outN[i * 3 + 2] = rn.z / len
        }

        // Mirroring negates handedness, so reverse triangle winding to keep normals outward.
        val outIdx = if (mirroredX) {
            IntArray(raw.indices.size).also { dst ->
                for (i in raw.indices.indices step 3) {
                    dst[i] = raw.indices[i]
                    dst[i + 1] = raw.indices[i + 2]
                    dst[i + 2] = raw.indices[i + 1]
                }
            }
        } else {
            raw.indices
        }

        return RawMesh(outV, outN, raw.uvs, outIdx)
    }

    private fun createBox(): RawMesh {
        val h = 0.5f
        val faces = listOf(
            Pair(floatArrayOf(0f, 0f, 1f), arrayOf(floatArrayOf(-h, -h, h), floatArrayOf(h, -h, h), floatArrayOf(h, h, h), floatArrayOf(-h, h, h))),
            Pair(floatArrayOf(0f, 0f, -1f), arrayOf(floatArrayOf(h, -h, -h), floatArrayOf(-h, -h, -h), floatArrayOf(-h, h, -h), floatArrayOf(h, h, -h))),
            Pair(floatArrayOf(1f, 0f, 0f), arrayOf(floatArrayOf(h, -h, h), floatArrayOf(h, -h, -h), floatArrayOf(h, h, -h), floatArrayOf(h, h, h))),
            Pair(floatArrayOf(-1f, 0f, 0f), arrayOf(floatArrayOf(-h, -h, -h), floatArrayOf(-h, -h, h), floatArrayOf(-h, h, h), floatArrayOf(-h, h, -h))),
            Pair(floatArrayOf(0f, 1f, 0f), arrayOf(floatArrayOf(-h, h, h), floatArrayOf(h, h, h), floatArrayOf(h, h, -h), floatArrayOf(-h, h, -h))),
            Pair(floatArrayOf(0f, -1f, 0f), arrayOf(floatArrayOf(-h, -h, -h), floatArrayOf(h, -h, -h), floatArrayOf(h, -h, h), floatArrayOf(-h, -h, h)))
        )
        val v = ArrayList<Float>(); val n = ArrayList<Float>(); val uv = ArrayList<Float>(); val idx = ArrayList<Int>()
        val faceUvs = arrayOf(floatArrayOf(0f, 0f), floatArrayOf(1f, 0f), floatArrayOf(1f, 1f), floatArrayOf(0f, 1f))
        faces.forEachIndexed { f, (norm, pts) ->
            val base = f * 4
            pts.forEachIndexed { p, pt ->
                v.add(pt[0]); v.add(pt[1]); v.add(pt[2])
                n.add(norm[0]); n.add(norm[1]); n.add(norm[2])
                uv.add(faceUvs[p][0]); uv.add(faceUvs[p][1])
            }
            idx.addAll(listOf(base, base + 1, base + 2, base, base + 2, base + 3))
        }
        return RawMesh(v.toFloatArray(), n.toFloatArray(), uv.toFloatArray(), idx.toIntArray())
    }

    /** Smooth beveled superellipsoid box with optional top taper — ideal for armor, cars, helmets, furniture. */
    private fun createRoundedBox(segs: Int, taper: Float): RawMesh {
        val v = ArrayList<Float>(); val n = ArrayList<Float>(); val uv = ArrayList<Float>(); val idx = ArrayList<Int>()
        val e = 0.28f // crisp rounded bevel
        val topTaper = taper.coerceIn(0.25f, 1.8f)

        fun spow(x: Float, p: Float): Float = sign(x) * abs(x).pow(p)

        for (st in 0..segs) {
            val vT = st.toFloat() / segs
            val phi = (PI * vT - PI * 0.5).toFloat()
            val cp = cos(phi); val sp = sin(phi)
            val y = spow(sp, e) * 0.5f
            val taperScale = 1f + (topTaper - 1f) * (y + 0.5f)
            for (sl in 0..segs) {
                val uT = sl.toFloat() / segs
                val th = (2.0 * PI * uT).toFloat()
                val ct = cos(th); val stSin = sin(th)
                val x = spow(cp, e) * spow(ct, e) * 0.5f * taperScale
                val z = spow(cp, e) * spow(stSin, e) * 0.5f * taperScale

                val nxRaw = spow(cp, 2f - e) * spow(ct, 2f - e)
                val nyRaw = spow(sp, 2f - e)
                val nzRaw = spow(cp, 2f - e) * spow(stSin, 2f - e)
                val nLen = sqrt(nxRaw * nxRaw + nyRaw * nyRaw + nzRaw * nzRaw).coerceAtLeast(1e-5f)

                v.add(x); v.add(y); v.add(z)
                n.add(nxRaw / nLen); n.add(nyRaw / nLen); n.add(nzRaw / nLen)
                uv.add(uT); uv.add(vT)
            }
        }
        val stride = segs + 1
        for (st in 0 until segs) {
            for (sl in 0 until segs) {
                val a = st * stride + sl
                val b = a + stride
                idx.addAll(listOf(a, b, a + 1, a + 1, b, b + 1))
            }
        }
        return RawMesh(v.toFloatArray(), n.toFloatArray(), uv.toFloatArray(), idx.toIntArray())
    }

    private fun createPyramid(): RawMesh = createCone(4)

    private fun createCone(segments: Int): RawMesh = createTaperedCylinder(segments, 0.02f)

    private fun createTaperedCylinder(segments: Int, topRatio: Float): RawMesh {
        val v = ArrayList<Float>(); val n = ArrayList<Float>(); val uv = ArrayList<Float>(); val idx = ArrayList<Int>()
        val rBot = 0.5f
        val rTop = (0.5f * topRatio).coerceIn(0.01f, 1.25f)
        val h = 0.5f
        val slopeY = (rBot - rTop) / (2f * h)
        val nScale = 1f / sqrt(1f + slopeY * slopeY)

        for (i in 0..segments) {
            val uT = i.toFloat() / segments
            val a = (2.0 * PI * uT).toFloat()
            val cx = cos(a); val cz = sin(a)
            val nx = cx * nScale; val ny = slopeY * nScale; val nz = cz * nScale
            v.add(cx * rTop); v.add(h); v.add(cz * rTop); n.add(nx); n.add(ny); n.add(nz); uv.add(uT); uv.add(1f)
            v.add(cx * rBot); v.add(-h); v.add(cz * rBot); n.add(nx); n.add(ny); n.add(nz); uv.add(uT); uv.add(0f)
        }
        for (i in 0 until segments) {
            val b = i * 2
            idx.addAll(listOf(b, b + 2, b + 1, b + 1, b + 2, b + 3))
        }
        // Top cap
        if (rTop > 0.025f) {
            val topC = v.size / 3
            v.add(0f); v.add(h); v.add(0f); n.add(0f); n.add(1f); n.add(0f); uv.add(0.5f); uv.add(0.5f)
            for (i in 0..segments) {
                val a = (2.0 * PI * i / segments).toFloat()
                v.add(cos(a) * rTop); v.add(h); v.add(sin(a) * rTop)
                n.add(0f); n.add(1f); n.add(0f)
                uv.add(0.5f + cos(a) * 0.5f); uv.add(0.5f + sin(a) * 0.5f)
            }
            for (i in 1..segments) idx.addAll(listOf(topC, topC + i + 1, topC + i))
        }
        // Bottom cap
        val botC = v.size / 3
        v.add(0f); v.add(-h); v.add(0f); n.add(0f); n.add(-1f); n.add(0f); uv.add(0.5f); uv.add(0.5f)
        for (i in 0..segments) {
            val a = (2.0 * PI * i / segments).toFloat()
            v.add(cos(a) * rBot); v.add(-h); v.add(sin(a) * rBot)
            n.add(0f); n.add(-1f); n.add(0f)
            uv.add(0.5f + cos(a) * 0.5f); uv.add(0.5f + sin(a) * 0.5f)
        }
        for (i in 1..segments) idx.addAll(listOf(botC, botC + i, botC + i + 1))

        return RawMesh(v.toFloatArray(), n.toFloatArray(), uv.toFloatArray(), idx.toIntArray())
    }

    private fun createSphere(slices: Int, stacks: Int): RawMesh {
        val v = ArrayList<Float>(); val n = ArrayList<Float>(); val uv = ArrayList<Float>(); val idx = ArrayList<Int>()
        val r = 0.5f
        for (st in 0..stacks) {
            val vT = st.toFloat() / stacks
            val phi = (PI * vT).toFloat()
            val y = cos(phi); val sr = sin(phi)
            for (sl in 0..slices) {
                val uT = sl.toFloat() / slices
                val th = (2.0 * PI * uT).toFloat()
                val x = sr * cos(th); val z = sr * sin(th)
                v.add(x * r); v.add(y * r); v.add(z * r)
                n.add(x); n.add(y); n.add(z)
                uv.add(uT); uv.add(1f - vT)
            }
        }
        val stride = slices + 1
        for (st in 0 until stacks) {
            for (sl in 0 until slices) {
                val a = st * stride + sl
                val b = a + stride
                idx.addAll(listOf(a, a + 1, b, a + 1, b + 1, b))
            }
        }
        return RawMesh(v.toFloatArray(), n.toFloatArray(), uv.toFloatArray(), idx.toIntArray())
    }

    /** Closed smooth dome hemisphere — great for helmets, shoulders, eyes, lamps, mushrooms. */
    private fun createHemisphere(slices: Int, stacks: Int): RawMesh {
        val v = ArrayList<Float>(); val n = ArrayList<Float>(); val uv = ArrayList<Float>(); val idx = ArrayList<Int>()
        val r = 0.5f
        for (st in 0..stacks) {
            val vT = st.toFloat() / stacks
            val phi = (PI * 0.5 * vT).toFloat()
            val y = cos(phi); val sr = sin(phi)
            for (sl in 0..slices) {
                val uT = sl.toFloat() / slices
                val th = (2.0 * PI * uT).toFloat()
                val x = sr * cos(th); val z = sr * sin(th)
                v.add(x * r); v.add((y - 0.5f) * r * 1.15f); v.add(z * r)
                n.add(x); n.add(y); n.add(z)
                uv.add(uT); uv.add(1f - vT)
            }
        }
        val stride = slices + 1
        for (st in 0 until stacks) {
            for (sl in 0 until slices) {
                val a = st * stride + sl
                val b = a + stride
                idx.addAll(listOf(a, a + 1, b, a + 1, b + 1, b))
            }
        }
        val baseY = -0.5f * r * 1.15f
        val botC = v.size / 3
        v.add(0f); v.add(baseY); v.add(0f); n.add(0f); n.add(-1f); n.add(0f); uv.add(0.5f); uv.add(0.5f)
        for (sl in 0..slices) {
            val a = (2.0 * PI * sl / slices).toFloat()
            v.add(cos(a) * r); v.add(baseY); v.add(sin(a) * r)
            n.add(0f); n.add(-1f); n.add(0f)
            uv.add(0.5f + cos(a) * 0.5f); uv.add(0.5f + sin(a) * 0.5f)
        }
        for (i in 1..slices) idx.addAll(listOf(botC, botC + i, botC + i + 1))
        return RawMesh(v.toFloatArray(), n.toFloatArray(), uv.toFloatArray(), idx.toIntArray())
    }

    private fun createCapsule(slices: Int, stacks: Int): RawMesh {
        val v = ArrayList<Float>(); val n = ArrayList<Float>(); val uv = ArrayList<Float>(); val idx = ArrayList<Int>()
        val r = 0.35f
        val halfCyl = 0.30f
        val evenStacks = if (stacks % 2 == 0) stacks else stacks + 1
        for (st in 0..evenStacks) {
            val vT = st.toFloat() / evenStacks
            val phi = (PI * vT).toFloat()
            val yOff = if (st <= evenStacks / 2) halfCyl else -halfCyl
            val ny = cos(phi); val sr = sin(phi)
            for (sl in 0..slices) {
                val uT = sl.toFloat() / slices
                val th = (2.0 * PI * uT).toFloat()
                val nx = sr * cos(th); val nz = sr * sin(th)
                v.add(nx * r); v.add(ny * r + yOff); v.add(nz * r)
                n.add(nx); n.add(ny); n.add(nz)
                uv.add(uT); uv.add(1f - vT)
            }
        }
        val stride = slices + 1
        for (st in 0 until evenStacks) {
            for (sl in 0 until slices) {
                val a = st * stride + sl
                val b = a + stride
                idx.addAll(listOf(a, a + 1, b, a + 1, b + 1, b))
            }
        }
        return RawMesh(v.toFloatArray(), n.toFloatArray(), uv.toFloatArray(), idx.toIntArray())
    }

    private fun createTorus(majorSegs: Int, minorSegs: Int, majorR: Float, minorR: Float, arcDeg: Float): RawMesh {
        val v = ArrayList<Float>(); val n = ArrayList<Float>(); val uv = ArrayList<Float>(); val idx = ArrayList<Int>()
        val sweep = (arcDeg.coerceIn(25f, 360f) * PI / 180.0).toFloat()
        for (i in 0..majorSegs) {
            val uT = i.toFloat() / majorSegs
            val u = sweep * uT
            val cu = cos(u); val su = sin(u)
            for (j in 0..minorSegs) {
                val vT = j.toFloat() / minorSegs
                val w = (2.0 * PI * vT).toFloat()
                val cw = cos(w); val sw = sin(w)
                val x = (majorR + minorR * cw) * cu
                val y = minorR * sw
                val z = (majorR + minorR * cw) * su
                v.add(x); v.add(y); v.add(z)
                n.add(cw * cu); n.add(sw); n.add(cw * su)
                uv.add(uT); uv.add(vT)
            }
        }
        val stride = minorSegs + 1
        for (i in 0 until majorSegs) {
            for (j in 0 until minorSegs) {
                val a = i * stride + j
                val b = a + stride
                idx.addAll(listOf(a, a + 1, b, a + 1, b + 1, b))
            }
        }
        return RawMesh(v.toFloatArray(), n.toFloatArray(), uv.toFloatArray(), idx.toIntArray())
    }

    /** Vertical curved arch/horn/handle spanning arcDeg centered on +Y apex. */
    private fun createArch(majorSegs: Int, minorSegs: Int, arcDeg: Float): RawMesh {
        val v = ArrayList<Float>(); val n = ArrayList<Float>(); val uv = ArrayList<Float>(); val idx = ArrayList<Int>()
        val sweep = (arcDeg * PI / 180.0).toFloat()
        val start = PI.toFloat() * 0.5f - sweep * 0.5f
        val majorR = 0.42f
        val minorR = 0.11f
        for (i in 0..majorSegs) {
            val uT = i.toFloat() / majorSegs
            val u = start + sweep * uT
            val cu = cos(u); val su = sin(u)
            for (j in 0..minorSegs) {
                val vT = j.toFloat() / minorSegs
                val w = (2.0 * PI * vT).toFloat()
                val cw = cos(w); val sw = sin(w)
                val x = (majorR + minorR * cw) * cu
                val y = (majorR + minorR * cw) * su - majorR * 0.5f
                val z = minorR * sw
                v.add(x); v.add(y); v.add(z)
                n.add(cw * cu); n.add(cw * su); n.add(sw)
                uv.add(uT); uv.add(vT)
            }
        }
        val stride = minorSegs + 1
        for (i in 0 until majorSegs) {
            for (j in 0 until minorSegs) {
                val a = i * stride + j
                val b = a + stride
                idx.addAll(listOf(a, b, a + 1, a + 1, b, b + 1))
            }
        }
        return RawMesh(v.toFloatArray(), n.toFloatArray(), uv.toFloatArray(), idx.toIntArray())
    }

    /** Double-edged tapered diamond sword/crystal blade with crisp beveled ridges. */
    private fun createDiamondBlade(tipTaper: Float): RawMesh {
        val v = ArrayList<Float>(); val n = ArrayList<Float>(); val uv = ArrayList<Float>(); val idx = ArrayList<Int>()
        val levels = listOf(
            Triple(-0.5f, 0.42f, 0.18f),
            Triple(-0.15f, 0.50f, 0.22f),
            Triple(0.25f, 0.42f * tipTaper + 0.08f, 0.16f),
            Triple(0.5f, 0.02f, 0.02f)
        )
        fun addTri(a: FloatArray, b: FloatArray, c: FloatArray, ua: FloatArray, ub: FloatArray, uc: FloatArray) {
            val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
            val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
            nx /= len; ny /= len; nz /= len
            val base = v.size / 3
            v.add(a[0]); v.add(a[1]); v.add(a[2]); n.add(nx); n.add(ny); n.add(nz); uv.add(ua[0]); uv.add(ua[1])
            v.add(b[0]); v.add(b[1]); v.add(b[2]); n.add(nx); n.add(ny); n.add(nz); uv.add(ub[0]); uv.add(ub[1])
            v.add(c[0]); v.add(c[1]); v.add(c[2]); n.add(nx); n.add(ny); n.add(nz); uv.add(uc[0]); uv.add(uc[1])
            idx.addAll(listOf(base, base + 1, base + 2))
        }
        fun ring(lvl: Triple<Float, Float, Float>): Array<FloatArray> {
            val (y, rx, rz) = lvl
            return arrayOf(
                floatArrayOf(0f, y, rz),
                floatArrayOf(rx, y, 0f),
                floatArrayOf(0f, y, -rz),
                floatArrayOf(-rx, y, 0f)
            )
        }
        for (i in 0 until levels.size - 1) {
            val r0 = ring(levels[i]); val r1 = ring(levels[i + 1])
            val v0 = i.toFloat() / (levels.size - 1)
            val v1 = (i + 1).toFloat() / (levels.size - 1)
            for (s in 0 until 4) {
                val sn = (s + 1) % 4
                val u0 = s * 0.25f; val u1 = (s + 1) * 0.25f
                addTri(r0[s], r0[sn], r1[sn], floatArrayOf(u0, v0), floatArrayOf(u1, v0), floatArrayOf(u1, v1))
                addTri(r0[s], r1[sn], r1[s], floatArrayOf(u0, v0), floatArrayOf(u1, v1), floatArrayOf(u0, v1))
            }
        }
        return RawMesh(v.toFloatArray(), n.toFloatArray(), uv.toFloatArray(), idx.toIntArray())
    }

    /** Swept tapered wedge/airfoil wing for aircraft, dragons, capes, spoilers, and fins. */
    private fun createWedgeWing(tipScale: Float): RawMesh {
        val v = ArrayList<Float>(); val n = ArrayList<Float>(); val uv = ArrayList<Float>(); val idx = ArrayList<Int>()
        val t = tipScale.coerceIn(0.12f, 1.0f)
        // Root at x=-0.5, swept tip at x=+0.5
        val root = arrayOf(
            floatArrayOf(-0.5f, 0.0f, 0.45f),   // leading edge
            floatArrayOf(-0.5f, 0.14f, 0.0f),   // top ridge
            floatArrayOf(-0.5f, 0.0f, -0.45f),  // trailing edge
            floatArrayOf(-0.5f, -0.10f, 0.0f)   // bottom ridge
        )
        val tip = arrayOf(
            floatArrayOf(0.5f, 0.0f, 0.16f * t - 0.18f),
            floatArrayOf(0.5f, 0.06f * t, -0.18f),
            floatArrayOf(0.5f, 0.0f, -0.22f * t - 0.18f),
            floatArrayOf(0.5f, -0.04f * t, -0.18f)
        )
        fun addQuad(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray, u0: Float, u1: Float) {
            val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
            val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
            nx /= len; ny /= len; nz /= len
            val base = v.size / 3
            v.add(a[0]); v.add(a[1]); v.add(a[2]); n.add(nx); n.add(ny); n.add(nz); uv.add(u0); uv.add(0f)
            v.add(b[0]); v.add(b[1]); v.add(b[2]); n.add(nx); n.add(ny); n.add(nz); uv.add(u1); uv.add(0f)
            v.add(c[0]); v.add(c[1]); v.add(c[2]); n.add(nx); n.add(ny); n.add(nz); uv.add(u1); uv.add(1f)
            v.add(d[0]); v.add(d[1]); v.add(d[2]); n.add(nx); n.add(ny); n.add(nz); uv.add(u0); uv.add(1f)
            idx.addAll(listOf(base, base + 1, base + 2, base, base + 2, base + 3))
        }
        for (i in 0 until 4) {
            val ni = (i + 1) % 4
            addQuad(root[i], tip[i], tip[ni], root[ni], 0f, 1f)
        }
        addQuad(root[3], root[2], root[1], root[0], 0f, 0.2f)
        addQuad(tip[0], tip[1], tip[2], tip[3], 0.8f, 1f)
        return RawMesh(v.toFloatArray(), n.toFloatArray(), uv.toFloatArray(), idx.toIntArray())
    }

    /** Revolved organic silhouette from normalized profile points (radius, y in [-0.5..0.5]). */
    private fun createLathe(segments: Int, inputProfile: List<Pair<Float, Float>>): RawMesh {
        val rawPts = if (inputProfile.size >= 3) {
            inputProfile.sortedBy { it.second }.map { (r, y) ->
                Pair(r.coerceIn(0.015f, 0.85f), y.coerceIn(-0.55f, 0.55f))
            }
        } else {
            // Elegant default vase/chalice silhouette if AI omits points
            listOf(
                Pair(0.28f, -0.50f), Pair(0.18f, -0.35f), Pair(0.46f, -0.05f),
                Pair(0.42f, 0.22f), Pair(0.20f, 0.40f), Pair(0.26f, 0.50f)
            )
        }

        // Compute smooth vertex normals along the profile curve
        val profNormals = rawPts.indices.map { i ->
            val prev = rawPts[(i - 1).coerceAtLeast(0)]
            val next = rawPts[(i + 1).coerceAtMost(rawPts.lastIndex)]
            val dr = next.first - prev.first
            val dy = next.second - prev.second
            val nr = dy
            val ny = -dr
            val len = sqrt(nr * nr + ny * ny).coerceAtLeast(1e-5f)
            Pair(nr / len, ny / len)
        }

        val v = ArrayList<Float>(); val n = ArrayList<Float>(); val uv = ArrayList<Float>(); val idx = ArrayList<Int>()
        val rows = rawPts.size
        for (row in 0 until rows) {
            val (rad, y) = rawPts[row]
            val (nr, ny) = profNormals[row]
            val vT = row.toFloat() / (rows - 1).coerceAtLeast(1)
            for (sl in 0..segments) {
                val uT = sl.toFloat() / segments
                val a = (2.0 * PI * uT).toFloat()
                val ca = cos(a); val sa = sin(a)
                v.add(ca * rad); v.add(y); v.add(sa * rad)
                n.add(ca * nr); n.add(ny); n.add(sa * nr)
                uv.add(uT); uv.add(vT)
            }
        }
        val stride = segments + 1
        for (row in 0 until rows - 1) {
            for (sl in 0 until segments) {
                val a = row * stride + sl
                val b = a + stride
                idx.addAll(listOf(a, b, a + 1, a + 1, b, b + 1))
            }
        }
        return RawMesh(v.toFloatArray(), n.toFloatArray(), uv.toFloatArray(), idx.toIntArray())
    }
}
