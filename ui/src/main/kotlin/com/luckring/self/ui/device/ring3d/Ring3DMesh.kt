package com.luckring.self.ui.device.ring3d

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Pure-math procedural high-resolution 3D SmartRing lathe mesh.
 * Vertex layout (interleaved, 9 floats/vertex):
 * `[x, y, z, nx, ny, nz, u, v, materialId]`
 * - `materialId = 0.0f`: Polished dark gunmetal titanium outer shell & beveled rims
 * - `materialId = 1.0f`: Clear-resin inner wall revealing PCB, magnetic puck, and PPG LEDs
 */
data class RingMeshData(
    val vertices: FloatArray,
    val indices: ShortArray,
    val floatsPerVertex: Int = FLOATS_PER_VERTEX,
) {
    val vertexCount: Int get() = vertices.size / floatsPerVertex
    val indexCount: Int get() = indices.size

    companion object {
        const val FLOATS_PER_VERTEX: Int = 9
    }
}

private data class ProfilePoint(
    val r: Float,
    val y: Float,
    val nr: Float,
    val ny: Float,
    val v: Float,
    val materialId: Float,
)

object Ring3DMesh {
    private const val RING_SEGMENTS = 128
    private const val OUTER_RADIUS = 1.00f
    private const val INNER_RADIUS = 0.795f
    private const val HALF_HEIGHT = 0.345f
    private const val BEVEL = 0.068f

    fun build(ringSegments: Int = RING_SEGMENTS): RingMeshData {
        val profile = buildCrossSectionProfile()
        val cols = ringSegments + 1
        val rows = profile.size
        val vertices = FloatArray(rows * cols * RingMeshData.FLOATS_PER_VERTEX)
        val indices = ShortArray(ringSegments * (rows - 1) * 6)

        var vOut = 0
        for (row in 0 until rows) {
            val p = profile[row]
            for (col in 0 until cols) {
                val u = col.toFloat() / ringSegments.toFloat()
                val theta = (u * 2.0 * PI).toFloat()
                val c = cos(theta)
                val s = sin(theta)

                vertices[vOut++] = p.r * c
                vertices[vOut++] = p.y
                vertices[vOut++] = p.r * s
                vertices[vOut++] = p.nr * c
                vertices[vOut++] = p.ny
                vertices[vOut++] = p.nr * s
                vertices[vOut++] = u
                vertices[vOut++] = p.v
                vertices[vOut++] = p.materialId
            }
        }

        var iOut = 0
        for (row in 0 until rows - 1) {
            for (col in 0 until ringSegments) {
                val a = (row * cols + col).toShort()
                val b = (row * cols + col + 1).toShort()
                val cIdx = ((row + 1) * cols + col).toShort()
                val d = ((row + 1) * cols + col + 1).toShort()

                indices[iOut++] = a
                indices[iOut++] = cIdx
                indices[iOut++] = b

                indices[iOut++] = b
                indices[iOut++] = cIdx
                indices[iOut++] = d
            }
        }

        return RingMeshData(vertices = vertices, indices = indices)
    }

    /**
     * Generates a closed counter-clockwise cross-section in the (r, y) plane so outward/inward
     * analytical normals are unit-length and seam-free.
     */
    private fun buildCrossSectionProfile(): List<ProfilePoint> {
        val pts = ArrayList<ProfilePoint>(40)

        fun addUnit(r: Float, y: Float, nr: Float, ny: Float, v: Float, mat: Float) {
            val len = hypot(nr.toDouble(), ny.toDouble()).toFloat().coerceAtLeast(1e-5f)
            pts.add(ProfilePoint(r, y, nr / len, ny / len, v, mat))
        }

        // 1. Outer slightly-crowned titanium wall (bottom -> top)
        val outerSteps = 10
        for (i in 0..outerSteps) {
            val t = i.toFloat() / outerSteps
            val y = -(HALF_HEIGHT - BEVEL) + t * 2f * (HALF_HEIGHT - BEVEL)
            val crown = 0.018f * cos((t - 0.5f) * PI.toFloat())
            val dCrownDy = -0.018f * (PI.toFloat() / (2f * (HALF_HEIGHT - BEVEL))) * sin((t - 0.5f) * PI.toFloat())
            addUnit(OUTER_RADIUS + crown, y, 1f, -dCrownDy, t, 0f)
        }

        // 2. Top-outer smooth fillet bevel (0 -> 90 deg)
        val bevelSteps = 10
        val topCenterR = OUTER_RADIUS - BEVEL
        val topCenterY = HALF_HEIGHT - BEVEL
        for (i in 1..bevelSteps) {
            val ang = (i.toFloat() / bevelSteps) * (PI.toFloat() * 0.5f)
            val nr = cos(ang)
            val ny = sin(ang)
            addUnit(topCenterR + BEVEL * nr, topCenterY + BEVEL * ny, nr, ny, 1f, 0f)
        }

        // 3. Top flat chamfer to inner lip
        val innerTopLipR = INNER_RADIUS + BEVEL * 0.65f
        addUnit(innerTopLipR, HALF_HEIGHT, 0f, 1f, 0f, 0f)

        // 4. Top-inner resin transition fillet (90 -> 180 deg)
        val innerBevel = BEVEL * 0.65f
        val innerTopCenterR = INNER_RADIUS + innerBevel
        val innerTopCenterY = HALF_HEIGHT - innerBevel
        for (i in 1..4) {
            val ang = (PI.toFloat() * 0.5f) + (i.toFloat() / 4f) * (PI.toFloat() * 0.5f)
            val nr = cos(ang)
            val ny = sin(ang)
            val mat = if (i >= 3) 1f else 0f
            addUnit(innerTopCenterR + innerBevel * nr, innerTopCenterY + innerBevel * ny, nr, ny, 0f, mat)
        }

        // 5. Inner clear-resin PCB wall (top -> bottom, v = 0..1)
        val innerSteps = 8
        for (i in 0..innerSteps) {
            val t = i.toFloat() / innerSteps
            val y = (HALF_HEIGHT - innerBevel) - t * 2f * (HALF_HEIGHT - innerBevel)
            addUnit(INNER_RADIUS, y, -1f, 0f, t, 1f)
        }

        // 6. Bottom-inner resin transition fillet (180 -> 270 deg)
        val innerBotCenterR = INNER_RADIUS + innerBevel
        val innerBotCenterY = -(HALF_HEIGHT - innerBevel)
        for (i in 1..4) {
            val ang = PI.toFloat() + (i.toFloat() / 4f) * (PI.toFloat() * 0.5f)
            val nr = cos(ang)
            val ny = sin(ang)
            val mat = if (i <= 2) 1f else 0f
            addUnit(innerBotCenterR + innerBevel * nr, innerBotCenterY + innerBevel * ny, nr, ny, 1f, mat)
        }

        // 7. Bottom flat chamfer to outer bottom bevel
        addUnit(topCenterR, -HALF_HEIGHT, 0f, -1f, 0f, 0f)

        // 8. Bottom-outer smooth fillet bevel (270 -> 360 deg)
        val botCenterY = -(HALF_HEIGHT - BEVEL)
        for (i in 1..bevelSteps) {
            val ang = (PI.toFloat() * 1.5f) + (i.toFloat() / bevelSteps) * (PI.toFloat() * 0.5f)
            val nr = cos(ang)
            val ny = sin(ang)
            addUnit(topCenterR + BEVEL * nr, botCenterY + BEVEL * ny, nr, ny, 0f, 0f)
        }

        return pts
    }
}
