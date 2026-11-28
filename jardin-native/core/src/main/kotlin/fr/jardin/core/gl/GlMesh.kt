package fr.jardin.core.gl

import fr.jardin.core.Point
import kotlin.math.*

// Description neutre (sans three.js ni GPU) des maillages de structures : primitives + matrice monde + matériau.

/** Matériau neutre. `texture` = nom d'une texture procédurale (indicatif : le renderer peut l'ignorer). */
data class GlMat(
    val color: String, val roughness: Double = 0.9, val metalness: Double = 0.0, val emissive: String? = null, val opacity: Double = 1.0,
    val doubleSided: Boolean = false, val texture: String? = null,
)

sealed interface Prim
data class BoxP(val w: Double, val h: Double, val d: Double) : Prim
data class CylP(val rt: Double, val rb: Double, val h: Double, val seg: Int = 20) : Prim
data class ConeP(val r: Double, val h: Double, val seg: Int) : Prim
data class SphereP(val r: Double) : Prim
/** Polygone du plan extrudé de `depth` (repère monde : x = plan x, y = haut, z = plan y), avec un trou optionnel de même nombre de sommets. */
data class ExtrudeP(val outer: List<Point>, val depth: Double, val hole: List<Point>? = null) : Prim
/** Toit à deux pans (pentes) : faîtage le long de x. */
data class GableSlopesP(val w: Double, val d: Double, val h: Double) : Prim
/** Pignons du toit. */
data class GableEndsP(val w: Double, val d: Double, val h: Double) : Prim

/** Maillage de scène : primitive centrée à l'origine local, `model` = matrice monde 4x4 colonne-major. */
class SceneMesh(val prim: Prim, val mat: GlMat, val model: FloatArray, val cast: Boolean = true, val receive: Boolean = true, val name: String = "", val tags: Set<String> = emptySet())

/** Matrice 4x4 colonne-major. */
object M4 {
    fun identity() = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0)
    fun mul(a: DoubleArray, b: DoubleArray): DoubleArray {
        val o = DoubleArray(16)
        for (c in 0 until 4) for (r in 0 until 4) { var s = 0.0; for (k in 0 until 4) s += a[k * 4 + r] * b[c * 4 + k]; o[c * 4 + r] = s }
        return o
    }
    fun translate(x: Double, y: Double, z: Double) = identity().also { it[12] = x; it[13] = y; it[14] = z }
    fun rotX(a: Double) = identity().also { val c = cos(a); val s = sin(a); it[5] = c; it[6] = s; it[9] = -s; it[10] = c }
    fun rotY(a: Double) = identity().also { val c = cos(a); val s = sin(a); it[0] = c; it[2] = -s; it[8] = s; it[10] = c }
    fun rotZ(a: Double) = identity().also { val c = cos(a); val s = sin(a); it[0] = c; it[1] = s; it[4] = -s; it[5] = c }
    /** Euler XYZ de three.js : Rx * Ry * Rz. */
    fun euler(x: Double, y: Double, z: Double) = mul(mul(rotX(x), rotY(y)), rotZ(z))
    fun toFloat(m: DoubleArray) = FloatArray(16) { m[it].toFloat() }
}

/** Groupe : translation + rotation autour de y ; les enfants sont posés dans son repère. */
class Grp(val px: Double, val py: Double, val pz: Double, val ry: Double) {
    val meshes = ArrayList<SceneMesh>()
    private val world = M4.mul(M4.translate(px, py, pz), M4.rotY(ry))
    var name = ""
    var tags: Set<String> = emptySet()

    fun add(prim: Prim, mat: GlMat, x: Double, y: Double, z: Double, rx: Double = 0.0, ry: Double = 0.0, rz: Double = 0.0, sx: Double = 1.0, sy: Double = 1.0, sz: Double = 1.0, cast: Boolean = true, receive: Boolean = true): SceneMesh {
        var local = M4.mul(M4.translate(x, y, z), M4.euler(rx, ry, rz))
        if (sx != 1.0 || sy != 1.0 || sz != 1.0) local = M4.mul(local, DoubleArray(16).also { it[0] = sx; it[5] = sy; it[10] = sz; it[15] = 1.0 })
        val m = SceneMesh(prim, mat, M4.toFloat(M4.mul(world, local)), cast, receive, name, tags)
        meshes.add(m); return m
    }
    /** Boîte posée sur y (le bas à `y`), comme `boxMesh`. */
    fun box(w: Double, h: Double, d: Double, x: Double, y: Double, z: Double, color: String, mat: GlMat? = null, rx: Double = 0.0, ry: Double = 0.0, rz: Double = 0.0) =
        add(BoxP(w, h, d), mat ?: GlMat(color), x, y + h / 2, z, rx, ry, rz)
    fun cyl(rt: Double, rb: Double, h: Double, x: Double, y: Double, z: Double, color: String, mat: GlMat? = null, seg: Int = 20) =
        add(CylP(rt, rb, h, seg), mat ?: GlMat(color), x, y + h / 2, z)
}
