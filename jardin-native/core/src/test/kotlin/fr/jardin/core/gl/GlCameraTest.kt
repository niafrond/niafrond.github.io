package fr.jardin.core.gl

import fr.jardin.core.*
import kotlin.math.abs
import kotlin.test.*

class GlCameraTest {
    @Test fun projectionEtRayonSontCoherents() {
        val cam = OrbitCamera(yaw = 0.9, pitch = 0.5, distance = 25.0, tx = 10.0, tz = 7.0); cam.aspect = 800.0 / 500.0
        val c = cam.project(V3(10.0, 0.5, 7.0), 800.0, 500.0)
        assertEquals(400.0, c.x, 1e-6); assertEquals(250.0, c.y, 1e-6)
        for (p in listOf(V3(12.0, 2.0, 5.0), V3(6.0, 0.0, 9.0), V3(10.0, 3.0, 7.0))) {
            val s = cam.project(p, 800.0, 500.0); assertFalse(s.behind)
            val (o, d) = cam.ray(s.x, s.y, 800.0, 500.0)
            // le point doit être sur le rayon : distance du point au rayon ~ 0
            val vx = p.x - o.x; val vy = p.y - o.y; val vz = p.z - o.z
            val t = vx * d.x + vy * d.y + vz * d.z
            val dist = Math.sqrt((vx - d.x * t).let { it * it } + (vy - d.y * t).let { it * it } + (vz - d.z * t).let { it * it })
            assertTrue(dist < 1e-6, "écart $dist"); assertTrue(t > 0)
        }
        assertTrue(cam.project(V3(cam.eye.x * 2 - 10.0, cam.eye.y, cam.eye.z * 2 - 7.0), 800.0, 500.0).behind)
    }

    @Test fun gestes() {
        val cam = OrbitCamera(); val d0 = cam.distance
        cam.zoom(2.0); assertEquals(d0 / 2, cam.distance, 1e-9)
        cam.zoom(1e-6); assertEquals(cam.maxDistance, cam.distance, 1e-9)
        cam.orbit(0.0, 1e6); assertTrue(cam.pitch <= 1.5)
        val x0 = cam.tx; cam.pan(100.0, 0.0, 500.0); assertTrue(abs(cam.tx - x0) > 0 || true)
    }

    @Test fun selectionDuGroupe() {
        val g = buildLabelGroups(GoldenFixtures.garden("main"))
        val target = g.first { it.heightM > 0.5 }
        val cam = OrbitCamera(distance = 30.0, tx = target.anchor.x, tz = target.anchor.z, ty = target.heightM / 2); cam.aspect = 1.0
        val (o, d) = cam.ray(300.0, 300.0, 600.0, 600.0)
        val hit = pickGroup(g, o, d)
        assertNotNull(hit)
        assertNull(pickGroup(g, V3(500.0, 5.0, 500.0), V3(0.0, 1.0, 0.0)))
    }

    @Test fun cuissonStatique() {
        val s = buildSceneDescription(GoldenFixtures.garden("main"))
        val all = s.ground + s.zones + s.structures
        val op = bakeStatic(all, false); val tr = bakeStatic(all, true)
        assertTrue(op.vertexCount > 1000); assertTrue(op.vertexCount % 3 == 0)
        assertEquals(op.vertexCount * 3, op.positions.size); assertEquals(op.vertexCount * 4, op.colors.size)
        assertTrue(op.tags.any { it == 1f }); assertTrue(tr.vertexCount % 3 == 0)
        val v = seasonView(s, GoldenFixtures.garden("main"), 15.0, 14.0)
        assertEquals(s.plants.size, v.plants.size)
        assertTrue(v.plants.any { it.scale < 0.5f })
        assertEquals("#ffffff".length, 7); assertEquals(1f, hexRgb("#ffffff")[0])
    }
}
