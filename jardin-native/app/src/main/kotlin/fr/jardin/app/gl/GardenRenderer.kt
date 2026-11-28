package fr.jardin.app.gl

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import fr.jardin.core.gl.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max

private const val STATIC_VS = """#version 300 es
layout(location=0) in vec3 aPos; layout(location=1) in vec3 aNor; layout(location=2) in vec4 aCol; layout(location=3) in float aTag;
uniform mat4 uVP; uniform mat4 uLightVP; uniform vec3 uGround; uniform vec3 uLawn;
out vec3 vNor; out vec4 vCol; out vec4 vLP; out vec3 vWP;
void main(){
  vec3 c = aCol.rgb;
  if (aTag > 0.5 && aTag < 1.5) c *= uGround; else if (aTag > 1.5) c *= uLawn;
  vCol = vec4(c, aCol.a); vNor = aNor; vWP = aPos; vLP = uLightVP * vec4(aPos, 1.0);
  gl_Position = uVP * vec4(aPos, 1.0);
}"""

private const val INST_VS = """#version 300 es
layout(location=0) in vec3 aPos; layout(location=1) in vec3 aNor; layout(location=2) in float aShade;
layout(location=3) in vec4 aM0; layout(location=4) in vec4 aM1; layout(location=5) in vec4 aM2; layout(location=6) in vec4 aM3; layout(location=7) in float aTint;
uniform mat4 uVP; uniform mat4 uLightVP; uniform vec3 uColor; uniform float uScale; uniform float uDim;
out vec3 vNor; out vec4 vCol; out vec4 vLP; out vec3 vWP;
void main(){
  mat4 m = mat4(aM0, aM1, aM2, aM3);
  vec4 wp = m * vec4(aPos * uScale, 1.0);
  vNor = normalize(mat3(m) * aNor); vWP = wp.xyz; vLP = uLightVP * wp;
  vCol = vec4(uColor * aShade * aTint * uDim, 1.0);
  gl_Position = uVP * wp;
}"""

private const val LIT_FS = """#version 300 es
precision mediump float;
in vec3 vNor; in vec4 vCol; in vec4 vLP; in vec3 vWP;
uniform vec3 uSunDir; uniform vec3 uSunCol; uniform vec3 uAmbient; uniform vec3 uEye; uniform sampler2D uShadow; uniform float uShadowOn; uniform float uTexel;
out vec4 oCol;
float shadowAt(){
  if (uShadowOn < 0.5) return 1.0;
  vec3 p = vLP.xyz / vLP.w * 0.5 + 0.5;
  if (p.z > 1.0 || p.x < 0.0 || p.x > 1.0 || p.y < 0.0 || p.y > 1.0) return 1.0;
  float s = 0.0;
  for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
    float d = texture(uShadow, p.xy + vec2(float(i), float(j)) * uTexel).r;
    s += (p.z - 0.0015 > d) ? 0.0 : 1.0;
  }
  return s / 9.0;
}
void main(){
  vec3 n = normalize(vNor);
  if (dot(n, uEye - vWP) < 0.0) n = -n;
  float ndl = max(dot(n, uSunDir), 0.0);
  float sh = shadowAt();
  vec3 lit = vCol.rgb * (uAmbient * (0.55 + 0.45 * n.y) + uSunCol * ndl * sh);
  oCol = vec4(lit, vCol.a);
}"""

private const val DEPTH_STATIC_VS = """#version 300 es
layout(location=0) in vec3 aPos; uniform mat4 uLightVP; void main(){ gl_Position = uLightVP * vec4(aPos, 1.0); }"""
private const val DEPTH_INST_VS = """#version 300 es
layout(location=0) in vec3 aPos;
layout(location=3) in vec4 aM0; layout(location=4) in vec4 aM1; layout(location=5) in vec4 aM2; layout(location=6) in vec4 aM3;
uniform mat4 uLightVP; uniform float uScale;
void main(){ gl_Position = uLightVP * (mat4(aM0, aM1, aM2, aM3) * vec4(aPos * uScale, 1.0)); }"""
private const val DEPTH_FS = """#version 300 es
precision mediump float; out vec4 o; void main(){ o = vec4(1.0); }"""

private const val SKY_VS = """#version 300 es
out float vY; void main(){ vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2)); gl_Position = vec4(p * 2.0 - 1.0, 0.9999, 1.0); vY = p.y; }"""
private const val SKY_FS = """#version 300 es
precision mediump float; in float vY; uniform vec3 uTop; uniform vec3 uHor; out vec4 o;
void main(){ o = vec4(mix(uHor, uTop, smoothstep(0.35, 1.0, vY)), 1.0); }"""

private fun fb(a: FloatArray): FloatBuffer = ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(a); position(0) }

/** Scène transmise au renderer (construite hors du fil GL). */
class GlScenePayload(val scene: SceneDescription, val opaque: StaticBatch, val translucent: StaticBatch)

/** Renderer OpenGL ES 3.0 de la vue 3D : sol, zones, structures, plantes instanciées, ombre portée du soleil, ciel. */
class GardenRenderer(private val camera: OrbitCamera, private val onFrame: () -> Unit) : GLSurfaceView.Renderer {
    @Volatile var payload: GlScenePayload? = null
    @Volatile var season: SeasonView? = null
    @Volatile var highlight: Set<String>? = null
    @Volatile var shadowSize = 2048

    private var progStatic = 0; private var progInst = 0; private var progDepthS = 0; private var progDepthI = 0; private var progSky = 0
    private var shadowTex = 0; private var shadowFbo = 0; private var shadowRes = 0
    private var width = 1; private var height = 1
    private var uploaded: GlScenePayload? = null

    private class StaticGl(val vao: Int, val count: Int, val vbos: IntArray)
    private class PartGl(val pv: Int, val nv: Int, val sv: Int, val count: Int)
    private class BatchGl(val vao: Int, val count: Int, val instVbo: Int, val n: Int)
    private var stOpaque: StaticGl? = null; private var stTrans: StaticGl? = null
    private val parts = HashMap<String, PartGl>()
    private val batches = HashMap<PlantBatch, BatchGl>()

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        progStatic = program(STATIC_VS, LIT_FS); progInst = program(INST_VS, LIT_FS)
        progDepthS = program(DEPTH_STATIC_VS, DEPTH_FS); progDepthI = program(DEPTH_INST_VS, DEPTH_FS); progSky = program(SKY_VS, SKY_FS)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        uploaded = null; stOpaque = null; stTrans = null; parts.clear(); batches.clear(); shadowRes = 0
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = max(1, w); height = max(1, h); camera.aspect = width.toDouble() / height
        GLES30.glViewport(0, 0, w, h)
    }

    private fun shader(type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type); GLES30.glShaderSource(s, src); GLES30.glCompileShader(s)
        val ok = IntArray(1); GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) { val log = GLES30.glGetShaderInfoLog(s); GLES30.glDeleteShader(s); error("Shader : $log") }
        return s
    }
    private fun program(vs: String, fs: String): Int {
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, shader(GLES30.GL_VERTEX_SHADER, vs)); GLES30.glAttachShader(p, shader(GLES30.GL_FRAGMENT_SHADER, fs))
        GLES30.glLinkProgram(p)
        val ok = IntArray(1); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) error("Programme : ${GLES30.glGetProgramInfoLog(p)}")
        return p
    }

    private fun vbo(data: FloatArray): Int {
        val id = IntArray(1); GLES30.glGenBuffers(1, id, 0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, id[0]); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.size * 4, fb(data), GLES30.GL_STATIC_DRAW)
        return id[0]
    }
    private fun attr(loc: Int, buf: Int, size: Int, stride: Int = 0, offset: Int = 0, divisor: Int = 0) {
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, buf); GLES30.glEnableVertexAttribArray(loc)
        GLES30.glVertexAttribPointer(loc, size, GLES30.GL_FLOAT, false, stride, offset); GLES30.glVertexAttribDivisor(loc, divisor)
    }

    private fun uploadStatic(b: StaticBatch): StaticGl? {
        if (b.vertexCount == 0) return null
        val vao = IntArray(1); GLES30.glGenVertexArrays(1, vao, 0); GLES30.glBindVertexArray(vao[0])
        val p = vbo(b.positions); val n = vbo(b.normals); val c = vbo(b.colors); val t = vbo(b.tags)
        attr(0, p, 3); attr(1, n, 3); attr(2, c, 4); attr(3, t, 1)
        GLES30.glBindVertexArray(0)
        return StaticGl(vao[0], b.vertexCount, intArrayOf(p, n, c, t))
    }

    private fun upload(pl: GlScenePayload) {
        stOpaque = uploadStatic(pl.opaque); stTrans = uploadStatic(pl.translucent)
        batches.clear()
        for (b in pl.scene.plants) {
            val part = parts.getOrPut(b.part) { val m = partMesh(b.part, 1); PartGl(vbo(m.positions), vbo(m.normals), vbo(m.shade), m.vertexCount) }
            val vao = IntArray(1); GLES30.glGenVertexArrays(1, vao, 0); GLES30.glBindVertexArray(vao[0])
            attr(0, part.pv, 3); attr(1, part.nv, 3); attr(2, part.sv, 1)
            val inst = vbo(b.matrices)
            for (k in 0 until 4) attr(3 + k, inst, 4, 64, k * 16, 1)
            val tint = vbo(b.tints); attr(7, tint, 1, 0, 0, 1)
            GLES30.glBindVertexArray(0)
            batches[b] = BatchGl(vao[0], part.count, inst, b.n)
        }
        uploaded = pl
    }

    private fun ensureShadow(size: Int) {
        if (shadowRes == size) return
        if (shadowTex != 0) { GLES30.glDeleteTextures(1, intArrayOf(shadowTex), 0); GLES30.glDeleteFramebuffers(1, intArrayOf(shadowFbo), 0) }
        val t = IntArray(1); GLES30.glGenTextures(1, t, 0); shadowTex = t[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, size, size, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        val f = IntArray(1); GLES30.glGenFramebuffers(1, f, 0); shadowFbo = f[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, shadowTex, 0)
        GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0); GLES30.glReadBuffer(GLES30.GL_NONE)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        shadowRes = size
    }

    private fun mat(m: DoubleArray) = FloatArray(16) { m[it].toFloat() }
    private fun u(p: Int, n: String) = GLES30.glGetUniformLocation(p, n)

    private fun drawScene(depthOnly: Boolean, vp: FloatArray, lvp: FloatArray, sv: SeasonView, pl: GlScenePayload, eye: V3, shadowOn: Boolean, hl: Set<String>?) {
        val sun = sv.sun.dir
        // statique
        val ps = if (depthOnly) progDepthS else progStatic
        GLES30.glUseProgram(ps)
        if (depthOnly) GLES30.glUniformMatrix4fv(u(ps, "uLightVP"), 1, false, lvp, 0) else {
            GLES30.glUniformMatrix4fv(u(ps, "uVP"), 1, false, vp, 0); GLES30.glUniformMatrix4fv(u(ps, "uLightVP"), 1, false, lvp, 0)
            GLES30.glUniform3fv(u(ps, "uGround"), 1, sv.groundTint, 0); GLES30.glUniform3fv(u(ps, "uLawn"), 1, sv.lawnTint, 0)
            lighting(ps, sv, eye, shadowOn)
        }
        stOpaque?.let { GLES30.glBindVertexArray(it.vao); GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, it.count) }
        // plantes
        val pi = if (depthOnly) progDepthI else progInst
        GLES30.glUseProgram(pi)
        if (depthOnly) GLES30.glUniformMatrix4fv(u(pi, "uLightVP"), 1, false, lvp, 0) else {
            GLES30.glUniformMatrix4fv(u(pi, "uVP"), 1, false, vp, 0); GLES30.glUniformMatrix4fv(u(pi, "uLightVP"), 1, false, lvp, 0)
            lighting(pi, sv, eye, shadowOn)
        }
        val uScale = u(pi, "uScale"); val uColor = u(pi, "uColor"); val uDim = u(pi, "uDim")
        for (d in sv.plants) {
            val b = d.batch
            if (depthOnly && !b.castShadow) continue
            if (d.scale <= 0.02f) continue
            val g = batches[b] ?: continue
            GLES30.glUniform1f(uScale, d.scale)
            if (!depthOnly) {
                GLES30.glUniform3fv(uColor, 1, d.rgb, 0)
                GLES30.glUniform1f(uDim, if (hl == null || hl.contains(b.plantId)) 1f else 0.42f)
            }
            GLES30.glBindVertexArray(g.vao)
            GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLES, 0, g.count, g.n)
        }
        if (!depthOnly) {
            // translucide en dernier
            stTrans?.let {
                GLES30.glUseProgram(progStatic); GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA); GLES30.glDepthMask(false)
                GLES30.glBindVertexArray(it.vao); GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, it.count)
                GLES30.glDepthMask(true); GLES30.glDisable(GLES30.GL_BLEND)
            }
        }
    }

    private fun lighting(p: Int, sv: SeasonView, eye: V3, shadowOn: Boolean) {
        val s = sv.sun.dir
        val k = (sv.sky.sun / 3.1).coerceIn(0.0, 1.0).toFloat()
        val warm = (0.5 + 0.5 * (1 - (sv.sun.elevation / 60.0).coerceIn(0.0, 1.0))).toFloat()
        GLES30.glUniform3f(u(p, "uSunDir"), s.x.toFloat(), s.y.toFloat(), s.z.toFloat())
        GLES30.glUniform3f(u(p, "uSunCol"), (0.95f + 0.05f * warm) * k * 0.95f, (0.93f - 0.12f * warm) * k * 0.95f, (0.88f - 0.28f * warm) * k * 0.95f)
        val h = (sv.sky.hemi * 0.55).toFloat()
        GLES30.glUniform3f(u(p, "uAmbient"), h * 0.85f, h * 0.92f, h)
        GLES30.glUniform3f(u(p, "uEye"), eye.x.toFloat(), eye.y.toFloat(), eye.z.toFloat())
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)
        GLES30.glUniform1i(u(p, "uShadow"), 0); GLES30.glUniform1f(u(p, "uShadowOn"), if (shadowOn) 1f else 0f); GLES30.glUniform1f(u(p, "uTexel"), 1f / max(1, shadowRes))
    }

    override fun onDrawFrame(gl: GL10?) {
        val pl = payload; val sv = season
        val top = sv?.sky?.top?.let { hexRgb(it) } ?: floatArrayOf(0.3f, 0.55f, 0.85f)
        GLES30.glClearColor(top[0], top[1], top[2], 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        if (pl == null || sv == null) return
        if (uploaded !== pl) upload(pl)
        val eye = camera.eye
        val sc = pl.scene.bounds; val R = max(8.0, sc.radius * 1.15)
        val shadowOn = sv.sun.elevation > 3.0 && shadowSize > 0
        val s = sv.sun.dir
        val lview = OrbitCamera.lookAt(sc.cx + s.x * R * 2, s.y * R * 2, sc.cz + s.z * R * 2, sc.cx, 0.0, sc.cz)
        val lvp = mat(M4.mul(OrbitCamera.ortho(-R, R, -R, R, 0.1, R * 5), lview))
        if (shadowOn) {
            ensureShadow(shadowSize.coerceIn(512, 4096))
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo); GLES30.glViewport(0, 0, shadowRes, shadowRes)
            GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glPolygonOffset(2f, 4f)
            drawScene(true, lvp, lvp, sv, pl, eye, true, null)
            GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, width, height)
        }
        // ciel
        GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glUseProgram(progSky)
        val hor = hexRgb(sv.sky.horizon)
        GLES30.glUniform3fv(u(progSky, "uTop"), 1, top, 0); GLES30.glUniform3fv(u(progSky, "uHor"), 1, hor, 0)
        GLES30.glBindVertexArray(skyVao()); GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        val vp = mat(camera.viewProj())
        drawScene(false, vp, lvp, sv, pl, eye, shadowOn, highlight)
        onFrame()
    }

    private var sky = 0
    private fun skyVao(): Int { if (sky == 0) { val a = IntArray(1); GLES30.glGenVertexArrays(1, a, 0); sky = a[0] }; return sky }
}
