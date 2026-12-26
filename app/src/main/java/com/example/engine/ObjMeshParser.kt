package com.example.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class ParsedMesh(
    val positions: FloatArray,
    val normals: FloatArray,
    val vertexCount: Int,
    val triangleCount: Int,
    val width: Float,
    val height: Float,
    val depth: Float,
    val localFilePath: String
)

object ObjMeshParser {

    fun importModelFile(context: Context, uri: Uri, targetMaxHeight: Float = 3.2f): Result<Pair<String, ParsedMesh?>> {
        return try {
            val displayName = resolveDisplayName(context, uri) ?: "custom_model.obj"
            val modelsDir = File(context.filesDir, "imported_models").apply { mkdirs() }
            val safeName = "${System.currentTimeMillis()}_${displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}"
            val outFile = File(modelsDir, safeName)

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return Result.failure(IllegalStateException("Unable to read selected 3D file."))

            val isObj = displayName.lowercase().endsWith(".obj")
            val mesh = if (isObj) {
                parseObjFile(outFile, targetMaxHeight)
            } else {
                // For .glb / .gltf / .fbx, keep the file path and provide clean metadata proxy geometry
                null
            }
            Result.success(displayName to mesh)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun parseObjFile(file: File, targetMaxExtent: Float = 3.6f): ParsedMesh? {
        if (!file.exists()) return null
        val rawVerts = ArrayList<FloatArray>(512)
        val rawTris = ArrayList<IntArray>(1024)
        val maxLines = 25000

        var lineCount = 0
        file.useLines { lines ->
            for (rawLine in lines) {
                if (++lineCount > maxLines) break
                val line = rawLine.trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                when {
                    line.startsWith("v ") -> {
                        val parts = line.split(Regex("\\s+"))
                        if (parts.size >= 4) {
                            val x = parts[1].toFloatOrNull() ?: continue
                            val y = parts[2].toFloatOrNull() ?: continue
                            val z = parts[3].toFloatOrNull() ?: continue
                            rawVerts.add(floatArrayOf(x, y, z))
                        }
                    }
                    line.startsWith("f ") -> {
                        val parts = line.split(Regex("\\s+")).drop(1)
                        val indices = IntArray(parts.size)
                        var valid = true
                        for (i in parts.indices) {
                            val idxStr = parts[i].substringBefore('/')
                            val rawIdx = idxStr.toIntOrNull()
                            if (rawIdx == null || rawIdx == 0) {
                                valid = false
                                break
                            }
                            val resolved = if (rawIdx > 0) rawIdx - 1 else rawVerts.size + rawIdx
                            if (resolved !in rawVerts.indices) {
                                valid = false
                                break
                            }
                            indices[i] = resolved
                        }
                        if (valid && indices.size >= 3) {
                            for (i in 1 until indices.size - 1) {
                                rawTris.add(intArrayOf(indices[0], indices[i], indices[i + 1]))
                                if (rawTris.size >= 12000) break
                            }
                        }
                    }
                }
            }
        }

        if (rawVerts.isEmpty() || rawTris.isEmpty()) return null

        var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        var minZ = Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
        for (v in rawVerts) {
            minX = min(minX, v[0]); maxX = max(maxX, v[0])
            minY = min(minY, v[1]); maxY = max(maxY, v[1])
            minZ = min(minZ, v[2]); maxZ = max(maxZ, v[2])
        }

        val cx = (minX + maxX) * 0.5f
        val cz = (minZ + maxZ) * 0.5f
        val spanX = max(0.001f, maxX - minX)
        val spanY = max(0.001f, maxY - minY)
        val spanZ = max(0.001f, maxZ - minZ)
        val maxSpan = max(spanX, max(spanY, spanZ))
        val normScale = targetMaxExtent / maxSpan

        val positions = FloatArray(rawTris.size * 9)
        val normals = FloatArray(rawTris.size * 9)

        for (tIdx in rawTris.indices) {
            val tri = rawTris[tIdx]
            val a = rawVerts[tri[0]]
            val b = rawVerts[tri[1]]
            val c = rawVerts[tri[2]]

            val ax = (a[0] - cx) * normScale; val ay = (a[1] - minY) * normScale; val az = (a[2] - cz) * normScale
            val bx = (b[0] - cx) * normScale; val by = (b[1] - minY) * normScale; val bz = (b[2] - cz) * normScale
            val cxp = (c[0] - cx) * normScale; val cyp = (c[1] - minY) * normScale; val czp = (c[2] - cz) * normScale

            val ux = bx - ax; val uy = by - ay; val uz = bz - az
            val vx = cxp - ax; val vy = cyp - ay; val vz = czp - az
            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            if (len > 1e-6f) {
                nx /= len; ny /= len; nz /= len
            } else {
                nx = 0f; ny = 1f; nz = 0f
            }

            val base = tIdx * 9
            positions[base] = ax; positions[base + 1] = ay; positions[base + 2] = az
            positions[base + 3] = bx; positions[base + 4] = by; positions[base + 5] = bz
            positions[base + 6] = cxp; positions[base + 7] = cyp; positions[base + 8] = czp

            for (v in 0 until 3) {
                normals[base + v * 3] = nx
                normals[base + v * 3 + 1] = ny
                normals[base + v * 3 + 2] = nz
            }
        }

        return ParsedMesh(
            positions = positions,
            normals = normals,
            vertexCount = rawTris.size * 3,
            triangleCount = rawTris.size,
            width = spanX * normScale,
            height = spanY * normScale,
            depth = spanZ * normScale,
            localFilePath = file.absolutePath
        )
    }

    fun copySkyImageToInternal(context: Context, uri: Uri, phaseTag: String): Result<String> {
        return try {
            val skyDir = File(context.filesDir, "custom_skies").apply { mkdirs() }
            val outFile = File(skyDir, "sky_${phaseTag}_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return Result.failure(IllegalStateException("Unable to read skybox image."))
            Result.success(outFile.absolutePath)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun copyControlImageToInternal(context: Context, uri: Uri, slotKey: String): Result<String> {
        return try {
            val dir = File(context.filesDir, "custom_controls").apply { mkdirs() }
            val safeSlot = slotKey.lowercase().replace(Regex("[^a-z0-9_]"), "_")
            val outFile = File(dir, "ctrl_${safeSlot}_${System.currentTimeMillis()}.png")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return Result.failure(IllegalStateException("Unable to read selected control image."))
            Result.success(outFile.absolutePath)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun copyHouseImageToInternal(context: Context, uri: Uri): Result<String> =
        copyMediaFile(context, uri, "house_images", "house", "jpg")

    fun copyExportLogoToInternal(context: Context, uri: Uri): Result<String> =
        copyMediaFile(context, uri, "export_logos", "logo", "png")

    fun copyStartUiBgToInternal(context: Context, uri: Uri): Result<String> =
        copyMediaFile(context, uri, "start_ui_bg", "bg", "jpg")

    fun copyAudioToInternal(context: Context, uri: Uri, slotKey: String): Result<String> {
        val ext = resolveDisplayName(context, uri)?.substringAfterLast('.', "mp3")?.lowercase()
            ?.takeIf { it in listOf("mp3", "wav", "ogg", "m4a", "aac") } ?: "mp3"
        return copyMediaFile(context, uri, "custom_sounds", "snd_${slotKey.lowercase()}", ext)
    }

    private fun copyMediaFile(context: Context, uri: Uri, folder: String, prefix: String, ext: String): Result<String> {
        return try {
            val dir = File(context.filesDir, folder).apply { mkdirs() }
            val outFile = File(dir, "${prefix}_${System.currentTimeMillis()}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return Result.failure(IllegalStateException("Unable to read selected file."))
            Result.success(outFile.absolutePath)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun saveCustomPhoneHtml(context: Context, projectId: String, html: String): Result<String> {
        return try {
            val dir = File(context.filesDir, "custom_phone").apply { mkdirs() }
            val safeId = projectId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val outFile = File(dir, "smr_${safeId}.html")
            outFile.writeText(html, Charsets.UTF_8)
            Result.success(outFile.absolutePath)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun loadCustomPhoneHtml(path: String?): String? {
        if (path.isNullOrBlank()) return null
        return runCatching {
            val f = File(path)
            if (f.exists()) f.readText(Charsets.UTF_8) else null
        }.getOrNull()
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
