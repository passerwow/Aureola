package com.luckring.self.ui.device.ring3d

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class Ring3DMeshTest {

    @Test
    fun `build generates valid indexed mesh with unit normals and both outer and inner materials`() {
        val mesh = Ring3DMesh.build()
        assertTrue(mesh.vertexCount > 3_000)
        assertTrue(mesh.indexCount > 15_000)
        assertEquals(0, mesh.indexCount % 3)

        val maxIdx = mesh.vertexCount - 1
        for (idx in mesh.indices) {
            val unsigned = idx.toInt() and 0xFFFF
            assertTrue("Index out of bounds: $unsigned > $maxIdx", unsigned in 0..maxIdx)
        }

        var outerCount = 0
        var innerCount = 0
        var minInnerR = Float.MAX_VALUE
        val stride = mesh.floatsPerVertex
        assertTrue("Vertex count must fit 16-bit indices", mesh.vertexCount < Short.MAX_VALUE)
        for (v in 0 until mesh.vertexCount) {
            val off = v * stride
            val x = mesh.vertices[off]
            val z = mesh.vertices[off + 2]
            val nx = mesh.vertices[off + 3]
            val ny = mesh.vertices[off + 4]
            val nz = mesh.vertices[off + 5]
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            assertEquals("Normal not unit length at vertex $v", 1f, len, 1e-3f)
            if (mesh.vertices[off + 8] < 0.5f) {
                outerCount++
            } else {
                innerCount++
                val r = sqrt(x * x + z * z)
                if (r < minInnerR) minInnerR = r
            }
        }
        assertTrue(outerCount > 0)
        assertTrue(innerCount > 0)
        assertTrue("Expected real 3D inward optical sensor dome relief", minInnerR < Ring3DMesh.INNER_RADIUS - 0.015f)
    }
}
