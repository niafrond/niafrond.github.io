package fr.jardin.core.gl

import fr.jardin.core.*
import kotlinx.serialization.json.*
import java.time.LocalDate
import kotlin.test.*

class GlSceneTest {
    private val gardens = loadGolden("gl-emit")["gardens"]!!.jsonObject.mapValues { JardinJson.json.decodeFromJsonElement(Garden.serializer(), it.value) }
    private val main = gardens.getValue("main"); private val lab = gardens.getValue("lab")

    @Test fun sceneComplete() {
        val s = buildSceneDescription(main)
        assertTrue(s.ground.size == 2); assertTrue(s.zones.isNotEmpty()); assertTrue(s.structures.size > 20); assertTrue(s.plants.isNotEmpty())
        assertTrue(s.plants.all { it.matrices.size == it.n * 16 && it.tints.size == it.n })
        assertTrue(s.labels.isNotEmpty())
        assertTrue(s.sun.elevation > 40, "soleil d'été à 14 h : ${s.sun.elevation}")
        assertEquals(10.0, s.bounds.cx, 1e-9); assertEquals(7.0, s.bounds.cz, 1e-9)
        for (m in s.structures + s.zones + s.ground) { val mesh = primMesh(m.prim); assertTrue(mesh.vertexCount % 3 == 0 && mesh.vertexCount > 0, m.name) }
    }

    @Test fun sceneVide() {
        val s = buildSceneDescription(Garden(id = "vide"))
        assertTrue(s.plants.isEmpty()); assertTrue(s.bounds.radius >= 6.0)
    }

    @Test fun saisonsSurLaScene() {
        val ete = buildSceneDescription(lab, SceneOptions(doy = 172.0)); val hiver = buildSceneDescription(lab, SceneOptions(doy = 15.0))
        val feuillus = ete.plantStates.values.filter { it.kind == "woody" }
        assertTrue(feuillus.isNotEmpty() && feuillus.all { it.leafDensity > 0.9 })
        assertTrue(hiver.plantStates.values.any { it.bare })
        assertTrue(hiver.sun.elevation < ete.sun.elevation)
        assertTrue(hiver.sky.sun < ete.sky.sun)
    }

    @Test fun partsEtPrimitives() {
        for (p in listOf("trunk", "branch", "crown", "cone", "mound", "flower", "fruit", "tuft", "plume", "fountain", "upright", "fine", "frond", "leaf", "pad", "curtain", "hedgebox", "stem", "culm", "slat", "spike", "arc")) {
            val m = partMesh(p); assertTrue(m.vertexCount > 0 && m.vertexCount % 3 == 0, p)
            assertEquals(m.positions.size, m.normals.size); assertEquals(m.vertexCount, m.shade.size)
        }
        for (k in ITEM_KINDS) assertTrue(buildItem(Item("i", k.id, 1.0, 1.0), k).isNotEmpty(), k.id)
        assertEquals(listOf(0.0 to 1.0), segmentsWithGaps(10.0, emptyList()))
        assertEquals(listOf(0.0 to 0.4, 0.6 to 1.0), segmentsWithGaps(10.0, listOf(0.5 to 2.0)).map { (a, b) -> Math.round(a * 1000) / 1000.0 to Math.round(b * 1000) / 1000.0 })
        assertEquals("concrete", linearMaterial("wall", "x")); assertEquals("wood", linearMaterial("fence", null)); assertNull(linearMaterial("hedge", "brick"))
    }

    @Test fun etiquettesArbresIndividuels() {
        val groups = buildLabelGroups(lab)
        val trees = groups.filter { it.tree }
        val parEssence = trees.groupBy { it.essence }
        for ((e, l) in parEssence) { val total = l.sumOf { it.count }; if (l.any { it.individual }) assertTrue(total <= MAX_INDIVIDUAL_TREES, e) }
        // une pousse jeune abaisse les ancres, le plancher de 0,3 m s'applique
        val jeune = applyGrowth(groups, 0.0, 1)
        assertTrue(jeune.zip(groups).all { (a, b) -> a.anchor.y <= b.anchor.y + 1e-9 && a.anchor.y >= MIN_ANCHOR_H + ANCHOR_MARGIN - 1e-9 })
        // la mise en évidence d'une essence retrouve tous ses maillages
        val g0 = groups.first(); assertTrue(renderIdsOfEssence(groups, g0.essence).containsAll(g0.renderIds))
    }

    @Test fun occultationEtDesencombrement() {
        val groups = buildLabelGroups(main)
        val cam = V3(-30.0, 1.0, 7.0)
        val occ = occludedKeys(groups, cam)
        assertTrue(groups.first { it.key !in occ }.let { true })
        assertTrue(occludedKeys(groups, cam, groups[0].key).none { it == groups[0].key })
        val proj = groups.mapIndexed { i, g -> g.key to Projected(100.0 + i * 60.0, 300.0) }.toMap()
        val placed = declutter(groups, proj, DeclutterOptions())
        for (i in placed.indices) for (j in i + 1 until placed.size) {
            val a = placed[i].rect; val b = placed[j].rect
            assertFalse(a.x < b.x + b.w + 4 && b.x < a.x + a.w + 4 && a.y < b.y + b.h + 4 && b.y < a.y + a.h + 4, "chevauchement")
        }
        assertTrue(placed.size <= MAX_LABELS.desktop)
    }

    @Test fun ciel() {
        assertEquals("#050a1c", skyState(-30.0).top); assertEquals(3.1, skyState(80.0).sun, 1e-9)
        val mid = skyState(21.0); assertTrue(mid.sun > 1.7 && mid.sun < 2.7)
        assertTrue(sunDirection(main, LocalDate.of(2025, 6, 21), 12.0).elevation > sunDirection(main, LocalDate.of(2025, 12, 21), 12.0).elevation)
    }
}
