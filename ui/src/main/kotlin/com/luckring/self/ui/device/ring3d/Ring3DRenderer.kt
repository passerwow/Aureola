package com.luckring.self.ui.device.ring3d

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.opengl.GLUtils
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.exp

/**
 * Dedicated EGL14 + OpenGL ES 3.0 renderer bound to a Compose-friendly [SurfaceTexture].
 * Avoids SurfaceView hole-punch artifacts so Predictive Back & LazyColumn clipping work cleanly.
 */
class Ring3DRenderer(
    private val surfaceTexture: SurfaceTexture,
    initialWidth: Int,
    initialHeight: Int,
) : Thread("Ring3D-GL") {

    @Volatile private var running = true
    @Volatile private var paused = false
    @Volatile private var width = initialWidth.coerceAtLeast(1)
    @Volatile private var height = initialHeight.coerceAtLeast(1)

    // Target orientation in degrees (default: 3/4 low-angle hero shot)
    @Volatile private var targetPitchDeg = BASE_PITCH_DEG
    @Volatile private var targetYawDeg = BASE_YAW_DEG
    @Volatile private var targetRollDeg = BASE_ROLL_DEG
    @Volatile private var ledActive = true

    private var currentPitchDeg = BASE_PITCH_DEG
    private var currentYawDeg = BASE_YAW_DEG
    private var currentRollDeg = BASE_ROLL_DEG

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

    private var program = 0
    private var vbo = 0
    private var ibo = 0
    private var innerTexId = 0
    private var indexCount = 0

    private var startTimeNs = System.nanoTime()

    private val modelMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val mvMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    fun setViewport(w: Int, h: Int) {
        width = w.coerceAtLeast(1)
        height = h.coerceAtLeast(1)
    }

    fun setTargetOrientation(pitchDeg: Float, yawDeg: Float, rollDeg: Float) {
        targetPitchDeg = pitchDeg
        targetYawDeg = yawDeg
        targetRollDeg = rollDeg
    }

    fun setLedActive(active: Boolean) {
        ledActive = active
    }

    fun setPaused(isPaused: Boolean) {
        paused = isPaused
    }

    fun shutdown() {
        running = false
        interrupt()
    }

    override fun run() {
        if (!initEgl()) return
        try {
            initGlObjects()
            var frameIdx = 0L
            while (running) {
                if (paused) {
                    try {
                        sleep(50L)
                    } catch (_: InterruptedException) {
                        if (!running) break
                    }
                    continue
                }
                val startNs = System.nanoTime()
                drawFrame(frameIdx++)
                EGL14.eglSwapBuffers(eglDisplay, eglSurface)
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                val sleepMs = (16L - elapsedMs).coerceAtLeast(1L)
                try {
                    sleep(sleepMs)
                } catch (_: InterruptedException) {
                    if (!running) break
                }
            }
        } catch (_: Throwable) {
            // Gracefully exit render thread on device driver surface teardown
        } finally {
            releaseGl()
            releaseEgl()
        }
    }

    private fun initEgl(): Boolean {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (eglDisplay == EGL14.EGL_NO_DISPLAY) return false
        val version = IntArray(2)
        if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) return false

        val configAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_DEPTH_SIZE, 16,
            EGL14.EGL_SAMPLE_BUFFERS, 1,
            EGL14.EGL_SAMPLES, 4,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] == 0) {
            // Fallback without MSAA if device doesn't support 4x MSAA on TextureView
            val fallbackAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_DEPTH_SIZE, 16,
                EGL14.EGL_NONE,
            )
            if (!EGL14.eglChooseConfig(eglDisplay, fallbackAttribs, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] == 0) {
                return false
            }
        }
        val config = configs[0] ?: return false
        val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
        eglContext = EGL14.eglCreateContext(eglDisplay, config, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
        if (eglContext == EGL14.EGL_NO_CONTEXT) {
            val es2Attribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(eglDisplay, config, EGL14.EGL_NO_CONTEXT, es2Attribs, 0)
        }
        if (eglContext == EGL14.EGL_NO_CONTEXT) return false

        val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
        eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, config, surfaceTexture, surfaceAttribs, 0)
        if (eglSurface == EGL14.EGL_NO_SURFACE) return false

        return EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
    }

    private fun initGlObjects() {
        program = linkProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        val mesh = Ring3DMesh.build()
        indexCount = mesh.indexCount

        val vBuf: FloatBuffer = ByteBuffer.allocateDirect(mesh.vertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(mesh.vertices)
        vBuf.position(0)

        val iBuf: ShortBuffer = ByteBuffer.allocateDirect(mesh.indices.size * 2)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
            .put(mesh.indices)
        iBuf.position(0)

        val buffers = IntArray(2)
        GLES30.glGenBuffers(2, buffers, 0)
        vbo = buffers[0]
        ibo = buffers[1]

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, mesh.vertices.size * 4, vBuf, GLES30.GL_STATIC_DRAW)

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, mesh.indices.size * 2, iBuf, GLES30.GL_STATIC_DRAW)

        // Procedural high-res inner PCB & optical sensor texture
        val textures = IntArray(1)
        GLES30.glGenTextures(1, textures, 0)
        innerTexId = textures[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, innerTexId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        val bmp = RingInnerTextureGenerator.generate()
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        bmp.recycle()

        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
    }

    private fun drawFrame(frameIdx: Long) {
        val w = width
        val h = height
        GLES30.glViewport(0, 0, w, h)
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        // Exponential damping for fluid gyroscope & drag motion
        val lerp = 0.14f
        currentPitchDeg += (targetPitchDeg - currentPitchDeg) * lerp
        currentYawDeg += (targetYawDeg - currentYawDeg) * lerp
        currentRollDeg += (targetRollDeg - currentRollDeg) * lerp

        val aspect = w.toFloat() / h.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 32f, aspect, 0.2f, 25f)
        // Aspect-aware distance keeps full ring framed with generous margin on narrow portrait boxes
        val camDist = if (aspect < 1.0f) 4.55f / aspect.coerceAtLeast(0.76f) else 4.55f
        val camY = -0.46f
        Matrix.setLookAtM(
            viewMatrix,
            0,
            0f,
            camY,
            camDist,
            0f,
            0.02f,
            0f,
            0f,
            1f,
            0f,
        )

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.rotateM(modelMatrix, 0, currentRollDeg, 0f, 0f, 1f)
        Matrix.rotateM(modelMatrix, 0, currentPitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, currentYawDeg, 0f, 1f, 0f)
        // Stand the ring up into the classic 3/4 hero silhouette
        Matrix.rotateM(modelMatrix, 0, 62f, 1f, 0f, 0f)

        Matrix.multiplyMM(mvMatrix, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, mvMatrix, 0)

        GLES30.glUseProgram(program)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(program, "uMvp"), 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(program, "uModel"), 1, false, modelMatrix, 0)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(program, "uCameraPos"), 0f, camY, camDist)

        val elapsedSec = (System.nanoTime() - startTimeNs) / 1_000_000_000f
        val (greenLed, redLed) = if (ledActive) {
            // Intermittent PPG double-flash green heartbeat (2.4s cycle) + alternating SpO2 ruby-red pulse (4.0s cycle)
            val gPhase = elapsedSec % 2.4f
            val g1 = exp(-(((gPhase - 0.09f) / 0.055f) * ((gPhase - 0.09f) / 0.055f)).toDouble()).toFloat()
            val g2 = exp(-(((gPhase - 0.31f) / 0.065f) * ((gPhase - 0.31f) / 0.065f)).toDouble()).toFloat() * 0.85f
            val gVal = (g1 + g2).coerceIn(0f, 1f)

            val rPhase = (elapsedSec + 1.2f) % 4.0f
            val rVal = exp(-(((rPhase - 0.35f) / 0.14f) * ((rPhase - 0.35f) / 0.14f)).toDouble()).toFloat().coerceIn(0f, 1f)
            gVal to rVal
        } else {
            0f to 0f
        }
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uGreenLed"), greenLed)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uRedLed"), redLed)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, innerTexId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uInnerTex"), 0)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)

        val strideBytes = RingMeshData.FLOATS_PER_VERTEX * 4
        val posLoc = GLES30.glGetAttribLocation(program, "aPos")
        val normLoc = GLES30.glGetAttribLocation(program, "aNormal")
        val uvLoc = GLES30.glGetAttribLocation(program, "aUv")
        val matLoc = GLES30.glGetAttribLocation(program, "aMatId")

        GLES30.glEnableVertexAttribArray(posLoc)
        GLES30.glVertexAttribPointer(posLoc, 3, GLES30.GL_FLOAT, false, strideBytes, 0)

        GLES30.glEnableVertexAttribArray(normLoc)
        GLES30.glVertexAttribPointer(normLoc, 3, GLES30.GL_FLOAT, false, strideBytes, 3 * 4)

        GLES30.glEnableVertexAttribArray(uvLoc)
        GLES30.glVertexAttribPointer(uvLoc, 2, GLES30.GL_FLOAT, false, strideBytes, 6 * 4)

        GLES30.glEnableVertexAttribArray(matLoc)
        GLES30.glVertexAttribPointer(matLoc, 1, GLES30.GL_FLOAT, false, strideBytes, 8 * 4)

        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_SHORT, 0)

        GLES30.glDisableVertexAttribArray(posLoc)
        GLES30.glDisableVertexAttribArray(normLoc)
        GLES30.glDisableVertexAttribArray(uvLoc)
        GLES30.glDisableVertexAttribArray(matLoc)
    }

    private fun linkProgram(vsSrc: String, fsSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vsSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fsSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        return shader
    }

    private fun releaseGl() {
        if (program != 0) GLES30.glDeleteProgram(program)
        if (vbo != 0 || ibo != 0) GLES30.glDeleteBuffers(2, intArrayOf(vbo, ibo), 0)
        if (innerTexId != 0) GLES30.glDeleteTextures(1, intArrayOf(innerTexId), 0)
    }

    private fun releaseEgl() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, eglSurface)
            if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
            EGL14.eglTerminate(eglDisplay)
        }
        eglDisplay = EGL14.EGL_NO_DISPLAY
        eglContext = EGL14.EGL_NO_CONTEXT
        eglSurface = EGL14.EGL_NO_SURFACE
    }

    companion object {
        const val BASE_PITCH_DEG: Float = -18f
        const val BASE_YAW_DEG: Float = 28f
        const val BASE_ROLL_DEG: Float = -10f

        private const val VERTEX_SHADER = """
            #version 100
            attribute vec3 aPos;
            attribute vec3 aNormal;
            attribute vec2 aUv;
            attribute float aMatId;

            uniform mat4 uMvp;
            uniform mat4 uModel;

            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            varying vec3 vWorldTangent;
            varying vec3 vWorldBitangent;
            varying vec2 vUv;
            varying float vMatId;

            void main() {
                vec4 wp = uModel * vec4(aPos, 1.0);
                vWorldPos = wp.xyz;
                vWorldNormal = normalize((uModel * vec4(aNormal, 0.0)).xyz);
                vec3 localT = normalize(vec3(-aPos.z, 0.0, aPos.x) + vec3(1e-5, 0.0, 0.0));
                vec3 localB = vec3(0.0, -1.0, 0.0);
                vWorldTangent = normalize((uModel * vec4(localT, 0.0)).xyz);
                vWorldBitangent = normalize((uModel * vec4(localB, 0.0)).xyz);
                vUv = aUv;
                vMatId = aMatId;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """
            #version 100
            precision highp float;

            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            varying vec3 vWorldTangent;
            varying vec3 vWorldBitangent;
            varying vec2 vUv;
            varying float vMatId;

            uniform vec3 uCameraPos;
            uniform sampler2D uInnerTex;
            uniform float uGreenLed;
            uniform float uRedLed;

            // High-contrast studio softbox reflection map for mirror-polished PVD gunmetal titanium
            vec3 sampleStudioEnv(vec3 r) {
                // Deep obsidian studio backdrop with sharp vertical light ribbons & negative-fill troughs
                float az = atan(r.x, r.z);
                float ribbon1 = pow(max(0.0, cos(az - 0.85)), 18.0);
                float ribbon2 = pow(max(0.0, cos(az + 1.35)), 26.0);
                float ribbon3 = pow(max(0.0, cos(az - 2.45)), 12.0);
                float topKey = smoothstep(0.42, 0.94, dot(r, normalize(vec3(0.18, 0.94, 0.28))));
                float darkTrough = smoothstep(-0.35, 0.55, r.y);

                vec3 baseEnv = mix(vec3(0.015, 0.018, 0.024), vec3(0.09, 0.10, 0.12), darkTrough);
                return baseEnv
                     + vec3(0.92, 0.95, 1.00) * ribbon1 * 0.95
                     + vec3(0.76, 0.81, 0.88) * ribbon2 * 0.72
                     + vec3(0.54, 0.58, 0.66) * ribbon3 * 0.36
                     + vec3(0.95, 0.97, 1.00) * topKey * 0.42;
            }

            void main() {
                vec3 N = normalize(vWorldNormal);
                vec3 V = normalize(uCameraPos - vWorldPos);
                if (!gl_FrontFacing) N = -N;
                float ndotv = clamp(dot(N, V), 0.0, 1.0);
                float fresnel = pow(1.0 - ndotv, 4.2);

                vec3 L1 = normalize(vec3(2.4, 2.8, 3.2));
                vec3 L2 = normalize(vec3(-2.6, 0.6, 2.0));
                vec3 L3 = normalize(vec3(0.2, -2.2, 2.6));
                vec3 H1 = normalize(L1 + V);
                vec3 H2 = normalize(L2 + V);
                vec3 H3 = normalize(L3 + V);

                if (vMatId < 0.5) {
                    // Mirror-polished dark gunmetal / PVD obsidian titanium outer shell
                    vec3 albedo = vec3(0.035, 0.038, 0.046);
                    vec3 R = reflect(-V, N);
                    vec3 env = sampleStudioEnv(R);
                    float diff = max(dot(N, L1), 0.0) * 0.18 + max(dot(N, L2), 0.0) * 0.10;
                    float spec1 = pow(max(dot(N, H1), 0.0), 160.0);
                    float spec2 = pow(max(dot(N, H2), 0.0), 72.0);
                    float spec3 = pow(max(dot(N, H3), 0.0), 48.0);
                    // Subtle metallic rim sheen along curved bevels
                    vec3 rimGlow = vec3(0.72, 0.78, 0.86) * fresnel * 0.58;
                    vec3 color = albedo * (0.22 + diff)
                               + env * (0.52 + 0.48 * fresnel)
                               + vec3(1.0, 1.0, 1.0) * (spec1 * 1.15 + spec2 * 0.35 + spec3 * 0.18)
                               + rimGlow;
                    // Mild filmic S-curve contrast boost
                    color = color / (color + vec3(0.55));
                    color = pow(clamp(color * 1.48, 0.0, 1.0), vec3(0.95));
                    gl_FragColor = vec4(color, 1.0);
                } else {
                    // Smoked clear-resin inner liner with optical parallax depth, 3D dome shading & intermittent LEDs
                    vec3 T = normalize(vWorldTangent);
                    vec3 B = normalize(vWorldBitangent);
                    // Parallax offset makes PCB traces & chips sit physically recessed beneath the clear resin
                    float vt = dot(V, T);
                    float vb = dot(V, B);
                    vec2 pcbUv = vec2(fract(vUv.x - vt * 0.0085), clamp(vUv.y + vb * 0.058, 0.01, 0.99));
                    vec3 tex = texture2D(uInnerTex, pcbUv).rgb;

                    float silverMask = smoothstep(0.60, 0.86, min(tex.r, min(tex.g, tex.b)));
                    float goldMask = smoothstep(0.18, 0.45, tex.r - tex.b) * smoothstep(0.42, 0.72, tex.g);
                    float edgeAo = smoothstep(0.0, 0.14, vUv.y) * smoothstep(0.0, 0.14, 1.0 - vUv.y);
                    float diff = (0.34 + 0.66 * max(dot(N, L1), 0.0) + 0.22 * max(dot(N, L2), 0.0)) * (0.68 + 0.32 * edgeAo);

                    // Clear curved epoxy top-coat Fresnel & sharp specular roll over 3D sensor domes
                    vec3 R = reflect(-V, N);
                    vec3 coatEnv = sampleStudioEnv(R) * (0.14 + 0.36 * fresnel);
                    float clearCoat = pow(max(dot(N, H1), 0.0), 120.0) * 0.75 + pow(max(dot(N, H2), 0.0), 64.0) * 0.28;
                    float metalSpec = pow(max(dot(N, H1), 0.0), 48.0) * (silverMask * 0.55 + goldMask * 0.42);

                    // Procedural circular intermittent PPG Green & SpO2 Red/IR emitters in physical aspect (8.303:1)
                    vec2 ledUv = mix(vUv, pcbUv, 0.65);
                    float dG1 = length(vec2((fract(ledUv.x - 0.758 + 0.5) - 0.5) * 8.303, ledUv.y - 0.43));
                    float dG2 = length(vec2((fract(ledUv.x - 0.778 + 0.5) - 0.5) * 8.303, ledUv.y - 0.57));
                    float gCore = exp(-dG1 * dG1 * 180.0) + exp(-dG2 * dG2 * 180.0);
                    float gHalo = exp(-dG1 * dG1 * 14.0) + exp(-dG2 * dG2 * 14.0);
                    vec3 greenEmit = (vec3(0.75, 1.0, 0.85) * gCore * 1.45 + vec3(0.08, 0.98, 0.38) * gHalo * 0.72) * uGreenLed;

                    float dR1 = length(vec2((fract(ledUv.x - 0.918 + 0.5) - 0.5) * 8.303, ledUv.y - 0.45));
                    float dR2 = length(vec2((fract(ledUv.x - 0.932 + 0.5) - 0.5) * 8.303, ledUv.y - 0.56));
                    float rCore = exp(-dR1 * dR1 * 210.0) + exp(-dR2 * dR2 * 230.0);
                    float rHalo = exp(-dR1 * dR1 * 18.0) + exp(-dR2 * dR2 * 20.0);
                    vec3 redEmit = (vec3(1.0, 0.72, 0.68) * rCore * 1.35 + vec3(0.98, 0.14, 0.12) * rHalo * 0.62) * uRedLed;

                    vec3 color = tex * diff
                               + coatEnv
                               + vec3(0.86, 0.91, 0.98) * (clearCoat + metalSpec)
                               + greenEmit
                               + redEmit;
                    gl_FragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
                }
            }
        """
    }
}
