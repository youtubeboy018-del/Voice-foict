package com.example.engine

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class MeshBuffer(
    val vertexBuffer: FloatBuffer,
    val normalBuffer: FloatBuffer? = null,
    val uvBuffer: FloatBuffer? = null,
    val vertexCount: Int
)

object GlMeshPrimitives {

    fun toFloatBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(data)
                position(0)
            }

    /** Unit cube centered at X=0, Z=0, standing on Y=0..1 (so scaling by W,H,D places base on ground!). */
    fun createUnitBox(): MeshBuffer {
        val pos = floatArrayOf(
            // Front (+Z)
            -0.5f, 0f, 0.5f,   0.5f, 0f, 0.5f,   0.5f, 1f, 0.5f,
            -0.5f, 0f, 0.5f,   0.5f, 1f, 0.5f,  -0.5f, 1f, 0.5f,
            // Back (-Z)
            0.5f, 0f, -0.5f,  -0.5f, 0f, -0.5f, -0.5f, 1f, -0.5f,
            0.5f, 0f, -0.5f,  -0.5f, 1f, -0.5f,  0.5f, 1f, -0.5f,
            // Left (-X)
            -0.5f, 0f, -0.5f, -0.5f, 0f, 0.5f,  -0.5f, 1f, 0.5f,
            -0.5f, 0f, -0.5f, -0.5f, 1f, 0.5f,  -0.5f, 1f, -0.5f,
            // Right (+X)
            0.5f, 0f, 0.5f,    0.5f, 0f, -0.5f,  0.5f, 1f, -0.5f,
            0.5f, 0f, 0.5f,    0.5f, 1f, -0.5f,  0.5f, 1f, 0.5f,
            // Top (+Y)
            -0.5f, 1f, 0.5f,   0.5f, 1f, 0.5f,   0.5f, 1f, -0.5f,
            -0.5f, 1f, 0.5f,   0.5f, 1f, -0.5f, -0.5f, 1f, -0.5f,
            // Bottom (-Y)
            -0.5f, 0f, -0.5f,  0.5f, 0f, -0.5f,  0.5f, 0f, 0.5f,
            -0.5f, 0f, -0.5f,  0.5f, 0f, 0.5f,  -0.5f, 0f, 0.5f
        )
        val nrm = floatArrayOf(
            0f, 0f, 1f,  0f, 0f, 1f,  0f, 0f, 1f,   0f, 0f, 1f,  0f, 0f, 1f,  0f, 0f, 1f,
            0f, 0f, -1f, 0f, 0f, -1f, 0f, 0f, -1f,  0f, 0f, -1f, 0f, 0f, -1f, 0f, 0f, -1f,
            -1f, 0f, 0f, -1f, 0f, 0f, -1f, 0f, 0f,  -1f, 0f, 0f, -1f, 0f, 0f, -1f, 0f, 0f,
            1f, 0f, 0f,  1f, 0f, 0f,  1f, 0f, 0f,   1f, 0f, 0f,  1f, 0f, 0f,  1f, 0f, 0f,
            0f, 1f, 0f,  0f, 1f, 0f,  0f, 1f, 0f,   0f, 1f, 0f,  0f, 1f, 0f,  0f, 1f, 0f,
            0f, -1f, 0f, 0f, -1f, 0f, 0f, -1f, 0f,  0f, -1f, 0f, 0f, -1f, 0f, 0f, -1f, 0f
        )
        return MeshBuffer(toFloatBuffer(pos), toFloatBuffer(nrm), null, 36)
    }

    /** Ramp wedge aligned with +Z forward slope, base on Y=0..1. */
    fun createUnitRamp(): MeshBuffer {
        val pos = floatArrayOf(
            // Slope
            -0.5f, 0f, -0.5f,   0.5f, 0f, -0.5f,   0.5f, 1f, 0.5f,
            -0.5f, 0f, -0.5f,   0.5f, 1f, 0.5f,   -0.5f, 1f, 0.5f,
            // Back wall (+Z)
            -0.5f, 0f, 0.5f,    0.5f, 1f, 0.5f,    0.5f, 0f, 0.5f,
            -0.5f, 0f, 0.5f,   -0.5f, 1f, 0.5f,    0.5f, 1f, 0.5f,
            // Left triangle
            -0.5f, 0f, -0.5f,  -0.5f, 1f, 0.5f,   -0.5f, 0f, 0.5f,
            // Right triangle
            0.5f, 0f, -0.5f,    0.5f, 0f, 0.5f,    0.5f, 1f, 0.5f
        )
        val nrm = floatArrayOf(
            0f, 0.707f, -0.707f,  0f, 0.707f, -0.707f,  0f, 0.707f, -0.707f,
            0f, 0.707f, -0.707f,  0f, 0.707f, -0.707f,  0f, 0.707f, -0.707f,
            0f, 0f, 1f,           0f, 0f, 1f,           0f, 0f, 1f,
            0f, 0f, 1f,           0f, 0f, 1f,           0f, 0f, 1f,
            -1f, 0f, 0f,         -1f, 0f, 0f,          -1f, 0f, 0f,
            1f, 0f, 0f,           1f, 0f, 0f,           1f, 0f, 0f
        )
        return MeshBuffer(toFloatBuffer(pos), toFloatBuffer(nrm), null, 18)
    }

    /** Cylinder centered at origin along X axis (ideal for wheels) radius=1, width=1. */
    fun createWheelCylinder(segments: Int = 14): MeshBuffer {
        val verts = ArrayList<Float>()
        val norms = ArrayList<Float>()
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val y0 = cos(a0); val z0 = sin(a0)
            val y1 = cos(a1); val z1 = sin(a1)
            // Tire tread quad
            verts.addAll(listOf(-0.5f, y0, z0, 0.5f, y0, z0, 0.5f, y1, z1))
            norms.addAll(listOf(0f, y0, z0, 0f, y0, z0, 0f, y1, z1))
            verts.addAll(listOf(-0.5f, y0, z0, 0.5f, y1, z1, -0.5f, y1, z1))
            norms.addAll(listOf(0f, y0, z0, 0f, y1, z1, 0f, y1, z1))
            // Left cap
            verts.addAll(listOf(-0.5f, 0f, 0f, -0.5f, y1, z1, -0.5f, y0, z0))
            norms.addAll(listOf(-1f, 0f, 0f, -1f, 0f, 0f, -1f, 0f, 0f))
            // Right cap
            verts.addAll(listOf(0.5f, 0f, 0f, 0.5f, y0, z0, 0.5f, y1, z1))
            norms.addAll(listOf(1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f))
        }
        return MeshBuffer(
            toFloatBuffer(verts.toFloatArray()),
            toFloatBuffer(norms.toFloatArray()),
            null,
            verts.size / 3
        )
    }

    /** Upright cylinder for character limbs/foliage/mission rings (Y=0..1, radius=0.5). */
    fun createUprightCylinder(segments: Int = 12): MeshBuffer {
        val verts = ArrayList<Float>()
        val norms = ArrayList<Float>()
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val x0 = cos(a0) * 0.5f; val z0 = sin(a0) * 0.5f
            val x1 = cos(a1) * 0.5f; val z1 = sin(a1) * 0.5f
            val nx0 = cos(a0); val nz0 = sin(a0)
            val nx1 = cos(a1); val nz1 = sin(a1)
            verts.addAll(listOf(x0, 0f, z0, x1, 0f, z1, x1, 1f, z1))
            norms.addAll(listOf(nx0, 0f, nz0, nx1, 0f, nz1, nx1, 0f, nz1))
            verts.addAll(listOf(x0, 0f, z0, x1, 1f, z1, x0, 1f, z0))
            norms.addAll(listOf(nx0, 0f, nz0, nx1, 0f, nz1, nx0, 0f, nz0))
        }
        return MeshBuffer(
            toFloatBuffer(verts.toFloatArray()),
            toFloatBuffer(norms.toFloatArray()),
            null,
            verts.size / 3
        )
    }

    /** Wireframe bounding box lines for colliders & selection outlines (Y=0..1). */
    fun createWireBox(): MeshBuffer {
        val l = floatArrayOf(
            // bottom square
            -0.5f, 0f, -0.5f,  0.5f, 0f, -0.5f,
            0.5f, 0f, -0.5f,   0.5f, 0f, 0.5f,
            0.5f, 0f, 0.5f,   -0.5f, 0f, 0.5f,
            -0.5f, 0f, 0.5f,  -0.5f, 0f, -0.5f,
            // top square
            -0.5f, 1f, -0.5f,  0.5f, 1f, -0.5f,
            0.5f, 1f, -0.5f,   0.5f, 1f, 0.5f,
            0.5f, 1f, 0.5f,   -0.5f, 1f, 0.5f,
            -0.5f, 1f, 0.5f,  -0.5f, 1f, -0.5f,
            // verticals
            -0.5f, 0f, -0.5f, -0.5f, 1f, -0.5f,
            0.5f, 0f, -0.5f,   0.5f, 1f, -0.5f,
            0.5f, 0f, 0.5f,    0.5f, 1f, 0.5f,
            -0.5f, 0f, 0.5f,  -0.5f, 1f, 0.5f
        )
        return MeshBuffer(toFloatBuffer(l), null, null, 24)
    }

    /** Equirectangular inside-facing sphere dome for high-res Day / Fiery Afternoon / Night / Custom skyboxes. */
    fun createSkyDome(radius: Float = 160f, stacks: Int = 14, slices: Int = 28): MeshBuffer {
        val verts = ArrayList<Float>()
        val uvs = ArrayList<Float>()
        for (i in 0 until stacks) {
            val v0 = i.toFloat() / stacks
            val v1 = (i + 1).toFloat() / stacks
            val phi0 = PI * v0 - PI / 2.0
            val phi1 = PI * v1 - PI / 2.0
            for (j in 0 until slices) {
                val u0 = j.toFloat() / slices
                val u1 = (j + 1).toFloat() / slices
                val theta0 = 2.0 * PI * u0
                val theta1 = 2.0 * PI * u1

                val p00 = spherePt(radius, phi0, theta0)
                val p10 = spherePt(radius, phi1, theta0)
                val p11 = spherePt(radius, phi1, theta1)
                val p01 = spherePt(radius, phi0, theta1)

                // Flip v for upright skybox horizon
                verts.addAll(listOf(p00[0], p00[1], p00[2], p11[0], p11[1], p11[2], p10[0], p10[1], p10[2]))
                uvs.addAll(listOf(u0, 1f - v0, u1, 1f - v1, u0, 1f - v1))

                verts.addAll(listOf(p00[0], p00[1], p00[2], p01[0], p01[1], p01[2], p11[0], p11[1], p11[2]))
                uvs.addAll(listOf(u0, 1f - v0, u1, 1f - v0, u1, 1f - v1))
            }
        }
        return MeshBuffer(
            toFloatBuffer(verts.toFloatArray()),
            null,
            toFloatBuffer(uvs.toFloatArray()),
            verts.size / 3
        )
    }

    private fun spherePt(r: Float, phi: Double, theta: Double): FloatArray {
        val cp = cos(phi)
        return floatArrayOf(
            (r * cp * cos(theta)).toFloat(),
            (r * sin(phi)).toFloat(),
            (r * cp * sin(theta)).toFloat()
        )
    }
}
