package fr.jardin.core.gl

import kotlin.math.max
import kotlin.math.min

// Port de jardin/gl-quality.js : niveaux de qualité de la vue 3D.

val QUALITY_ORDER = listOf("low", "medium", "high", "ultra")

data class Quality(
    val id: String, val label: String, val shadow: Int, val msaa: Boolean, val maxPixelRatio: Double, val density: Double, val detail: Int,
    val photoPasses: Int, val photoWidth: Int, val softShadows: Boolean, val particles: Int,
    val pixelRatio: Double = 1.0, val mobile: Boolean = false,
)

val QUALITIES: Map<String, Quality> = listOf(
    Quality("low", "Basse", 1024, false, 1.0, 0.35, 1, 16, 1920, false, 0),
    Quality("medium", "Moyenne", 2048, true, 1.25, 0.65, 1, 48, 2560, true, 300),
    Quality("high", "Haute", 4096, true, 1.5, 1.0, 2, 128, 3200, true, 800),
    Quality("ultra", "Ultra", 8192, true, 2.0, 1.6, 2, 256, 4096, true, 1600),
).associateBy { it.id }

private val RE_SOFT = Regex("swiftshader|llvmpipe|softpipe|software|basic render|microsoft basic|lavapipe", RegexOption.IGNORE_CASE)
private val RE_STRONG = Regex("Adreno\\s*\\(?TM\\)?\\s*(7\\d\\d|6[5-9]\\d)|Mali-G(7[1-9]|[89]\\d)|Immortalis|Apple (GPU|A1\\d|M\\d)", RegexOption.IGNORE_CASE)
private val RE_ULTRA = Regex("RTX\\s*(30|40|50)|RTX\\s*A\\d|RX\\s*[67]\\d{3}|Apple M[2-9]|Radeon Pro W|Ada Generation", RegexOption.IGNORE_CASE)
private val RE_HIGH = Regex("RTX|GTX\\s*(16|10)|GeForce|Radeon RX|Radeon\\(TM\\) RX|Quadro|Arc\\b|Apple M1|Apple GPU|Radeon Pro", RegexOption.IGNORE_CASE)

fun isSoftwareRenderer(name: String?) = RE_SOFT.containsMatchIn(name ?: "")
fun isStrongMobileGpu(name: String?) = RE_STRONG.containsMatchIn(name ?: "")

fun autoQuality(gpuName: String?, mobile: Boolean = false): String {
    val n = gpuName ?: ""
    if (n.isEmpty() || isSoftwareRenderer(n)) return "low"
    if (mobile) return if (isStrongMobileGpu(n)) "medium" else "low"
    if (RE_ULTRA.containsMatchIn(n)) return "ultra"
    if (RE_HIGH.containsMatchIn(n)) return "high"
    return "medium"
}

fun resolveQuality(id: String?, maxTextureSize: Int = 4096, dpr: Double = 1.0, mobile: Boolean = false, strongGpu: Boolean = false): Quality {
    val q = QUALITIES[id] ?: QUALITIES.getValue("medium")
    var r = q.copy(
        shadow = max(512, min(q.shadow, maxTextureSize)),
        pixelRatio = max(0.75, min(if (dpr != 0.0) dpr else 1.0, q.maxPixelRatio)),
        photoWidth = min(q.photoWidth, maxTextureSize), mobile = mobile,
    )
    if (mobile) {
        r = r.copy(
            shadow = min(r.shadow, 2048), pixelRatio = min(r.pixelRatio, 2.0), density = max(0.25, q.density * 0.6),
            photoWidth = min(r.photoWidth, 2048), photoPasses = min(r.photoPasses, 48), msaa = q.msaa && strongGpu, particles = 0,
        )
    }
    return r
}

fun lowerQuality(id: String): String? { val i = QUALITY_ORDER.indexOf(id); return if (i > 0) QUALITY_ORDER[i - 1] else null }
