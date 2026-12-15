package com.luckring.self.ui.device.ring3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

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
    private const val RING_SEGMENTS = 160
    const val OUTER_RADIUS: Float = 1.00f
    const val INNER_RADIUS: Float = 0.795f
    const val HALF_HEIGHT: Float = 0.345f
    const val BEVEL: Float = 0.068f
    const val INNER_BEVEL: Float = BEVEL * 0.65f
    val INNER_CIRCUMFERENCE: Float = (2.0 * PI * INNER_RADIUS).toFloat()
    val INNER_WALL_HEIGHT: Float = 2f * (HALF_HEIGHT - INNER_BEVEL)
    val INNER_ASPECT_RATIO: Float = INNER_CIRCUMFERENCE / INNER_WALL_HEIGHT

    fun build(ringSegments: Int = RING_SEGMENTS): RingMeshData {
        val profile = buildCrossSectionProfile()
        val cols = ringSegments + 1
        val rows = profile.size
        val vertices = FloatArray(rows * cols * RingMeshData.FLOATS_PER_VERTEX)
        val indices = ShortArray(ringSegments * (rows - 1) * 6)

        var vOut = 0
        for (row in 0 until rows) {
            val p = profile[row]
            val isInnerWall = p.materialId > 0.5f && abs(p.ny) < 0.05f
            for (col in 0 until cols) {
                val u = col.toFloat() / ringSegments.toFloat()
                val theta = (u * 2.0 * PI).toFloat()
                val c = cos(theta)
                val s = sin(theta)

                var radius = p.r
                var nx = p.nr * c
                var ny = p.ny
                var nz = p.nr * s

                if (isInnerWall) {
                    val dr = innerReliefDeltaR(u, p.v)
                    radius = p.r + dr
                    // Finite-difference physical derivatives (dr/ds, dr/dy) for crisp 3D dome & recess normals
                    val epsU = 0.0008f
                    val epsV = 0.005f
                    val drDs = (innerReliefDeltaR(u + epsU, p.v) - innerReliefDeltaR(u - epsU, p.v)) /
                        (2f * epsU * INNER_CIRCUMFERENCE)
                    val drDy = (innerReliefDeltaR(u, (p.v - epsV).coerceIn(0f, 1f)) -
                        innerReliefDeltaR(u, (p.v + epsV).coerceIn(0f, 1f))) /
                        (2f * epsV * INNER_WALL_HEIGHT)

                    // Inward normal: -rHat + (dr/ds)*thetaHat + (dr/dy)*yHat
                    val rawNx = -c + drDs * (-s)
                    val rawNy = drDy
                    val rawNz = -s + drDs * c
                    val nLen = sqrt(rawNx * rawNx + rawNy * rawNy + rawNz * rawNz).coerceAtLeast(1e-5f)
                    nx = rawNx / nLen
                    ny = rawNy / nLen
                    nz = rawNz / nLen
                }

                vertices[vOut++] = radius * c
                vertices[vOut++] = p.y
                vertices[vOut++] = radius * s
                vertices[vOut++] = nx
                vertices[vOut++] = ny
                vertices[vOut++] = nz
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

        // 5. Inner clear-resin PCB wall (top -> bottom, v = 0..1) with high vertical density for 3D sensor domes
        val innerSteps = 20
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

    /**
     * Physical 3D inner-wall relief in true arc-length coordinates `(ds, dy)` so every circular
     * component (charging puck, optical sensor domes) is a 1:1 circle with real depth.
     * Negative deltaR protrudes inward toward the finger; positive deltaR recesses into the wall.
     */
    private fun innerReliefDeltaR(u: Float, v: Float): Float {
        val edgeFade = smoothstep(0f, 0.10f, v) * smoothstep(0f, 0.10f, 1f - v)
        if (edgeFade <= 0f) return 0f
        var dr = 0f

        // 1. Magnetic charging puck (u = 0.65): raised circular metallic rim + subtle center recess
        run {
            val ds = wrapDeltaU(u, 0.65f) * INNER_CIRCUMFERENCE
            val dy = (v - 0.50f) * INNER_WALL_HEIGHT
            val d = hypot(ds.toDouble(), dy.toDouble()).toFloat()
            val outerDome = exp(-((d / 0.155f) * (d / 0.155f)).toDouble()).toFloat()
            val innerDimple = exp(-((d / 0.068f) * (d / 0.068f)).toDouble()).toFloat()
            dr += (-0.018f * outerDome + 0.011f * innerDimple)
        }

        // 2. Green PPG optical sensor dome (u = 0.768): smooth inward-protruding lens bump
        run {
            val ds = wrapDeltaU(u, 0.768f) * INNER_CIRCUMFERENCE
            val dy = (v - 0.50f) * INNER_WALL_HEIGHT
            val n = hypot((ds / 0.140f).toDouble(), (dy / 0.140f).toDouble()).toFloat()
            dr -= 0.026f * exp(-(n * n).toDouble()).toFloat()
        }

        // 3. Golden photodiode rectangular window (u = 0.855): recessed optical cavity
        run {
            val ds = abs(wrapDeltaU(u, 0.855f) * INNER_CIRCUMFERENCE)
            val dy = abs((v - 0.50f) * INNER_WALL_HEIGHT)
            val boxDist = max(ds - 0.080f, dy - 0.095f)
            val mask = 1f - smoothstep(-0.015f, 0.028f, boxDist)
            dr += 0.011f * mask
        }

        // 4. Red/IR SpO2 optical lens dome (u = 0.925): smooth circular lens bump
        run {
            val ds = wrapDeltaU(u, 0.925f) * INNER_CIRCUMFERENCE
            val dy = (v - 0.50f) * INNER_WALL_HEIGHT
            val n = hypot((ds / 0.110f).toDouble(), (dy / 0.110f).toDouble()).toFloat()
            dr -= 0.020f * exp(-(n * n).toDouble()).toFloat()
        }

        return dr * edgeFade
    }

    private fun wrapDeltaU(u: Float, centerU: Float): Float {
        var d = (u - centerU) % 1f
        if (d > 0.5f) d -= 1f
        if (d < -0.5f) d += 1f
        return d
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
