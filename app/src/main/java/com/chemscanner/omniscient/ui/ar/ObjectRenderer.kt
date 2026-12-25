package com.chemscanner.omniscient.ui.ar

import android.content.Context
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.SurfaceView
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.LightManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.SwapChain
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.DisplayHelper
import com.google.android.filament.android.UiHelper
import com.google.ar.core.Anchor
import com.google.ar.core.Frame
import com.google.ar.core.TrackingState
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import com.google.android.filament.Camera as FilamentCamera

data class PickableEntity(val entity: Int, val symbol: String)

data class ModelState(
    val rootEntity: Int,
    var rotation: FloatArray = floatArrayOf(0f, 0f, 0f, 1f),
    val entities: MutableList<PickableEntity> = mutableListOf()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ModelState) return false
        if (rootEntity != other.rootEntity) return false
        if (!rotation.contentEquals(other.rotation)) return false
        if (entities != other.entities) return false
        return true
    }

    override fun hashCode(): Int {
        var result = rootEntity
        result = 31 * result + rotation.contentHashCode()
        result = 31 * result + entities.hashCode()
        return result
    }
}

/**
 * OBJECT RENDERER v3.0 (CRASH-PROOF MAIN-THREAD FILAMENT ENGINE + UiHelper).
 *
 * Fixes Android 15 / HyperOS 2 `libfilament-jni.so` `utils::PreconditionPanic`:
 * - Uses SurfaceView + Filament UiHelper strictly on the Main Thread (never GLSurfaceView/GLThread).
 * - Initializes JNI via Filament.init() safely.
 * - Destroys SwapChain in onDetachedFromSurface before Surface teardown, and cleans all entities/camera components before Engine.destroy().
 */
class ObjectRenderer(context: Context, private val surfaceView: SurfaceView) {

    private val isDestroyed = AtomicBoolean(false)
    private val mainThreadHandler = Handler(Looper.getMainLooper())
    private val displayHelper = DisplayHelper(context)
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)

    var engine: Engine? = null
        private set
    private var renderer: Renderer? = null
    private var scene: Scene? = null
    private var view: View? = null
    private var filamentCamera: FilamentCamera? = null
    private var cameraEntity: Int = 0
    private var lightEntity: Int = 0
    private var xilonEntity: Int = 0
    private var skybox: Skybox? = null
    private var swapChain: SwapChain? = null

    private val anchorStates = mutableMapOf<Anchor, ModelState>()
    private val modelLock = Any()

    init {
        initializeFilamentSafe()
    }

    private fun initializeFilamentSafe() {
        try {
            Filament.init()
            val eng = Engine.create()
            val rend = eng.createRenderer()
            val scn = eng.createScene()
            val vw = eng.createView()
            val camEnt = EntityManager.get().create()
            val cam = eng.createCamera(camEnt)

            vw.camera = cam
            vw.scene = scn
            rend.clearOptions = rend.clearOptions.apply {
                clear = true
                clearColor = floatArrayOf(0.02f, 0.05f, 0.09f, 1.0f)
            }

            val sky = Skybox.Builder().color(0.02f, 0.06f, 0.12f, 1.0f).build(eng)
            scn.skybox = sky

            val light = EntityManager.get().create()
            LightManager.Builder(LightManager.Type.SUN)
                .color(1.0f, 1.0f, 0.95f)
                .intensity(110_000.0f)
                .direction(0.7f, -1.0f, -0.8f)
                .build(eng, light)
            scn.addEntity(light)

            val avatar = EntityManager.get().create()
            eng.transformManager.create(avatar)

            engine = eng
            renderer = rend
            scene = scn
            view = vw
            cameraEntity = camEnt
            filamentCamera = cam
            skybox = sky
            lightEntity = light
            xilonEntity = avatar

            uiHelper.renderCallback = object : UiHelper.RendererCallback {
                override fun onNativeWindowChanged(surface: Surface) {
                    if (isDestroyed.get() || !surface.isValid) return
                    val activeEngine = engine ?: return
                    val activeRenderer = renderer ?: return
                    try {
                        swapChain?.let { activeEngine.destroySwapChain(it) }
                        swapChain = activeEngine.createSwapChain(surface)
                        surfaceView.display?.let { display ->
                            displayHelper.attach(activeRenderer, display)
                        }
                    } catch (t: Throwable) {
                        Timber.e(t, "ObjectRenderer: Failed to attach SwapChain")
                        swapChain = null
                    }
                }

                override fun onDetachedFromSurface() {
                    displayHelper.detach()
                    val activeEngine = engine ?: return
                    swapChain?.let { sc ->
                        try {
                            activeEngine.destroySwapChain(sc)
                            activeEngine.flushAndWait()
                        } catch (t: Throwable) {
                            Timber.w(t, "ObjectRenderer: SwapChain detach warning")
                        } finally {
                            swapChain = null
                        }
                    }
                }

                override fun onResized(width: Int, height: Int) {
                    if (isDestroyed.get() || width <= 0 || height <= 0) return
                    try {
                        view?.viewport = Viewport(0, 0, width, height)
                        val aspect = width.toDouble() / height.toDouble()
                        if (aspect.isFinite() && aspect > 0.0) {
                            filamentCamera?.setProjection(45.0, aspect, 0.05, 100.0, FilamentCamera.Fov.VERTICAL)
                        }
                    } catch (t: Throwable) {
                        Timber.w(t, "ObjectRenderer: Resize error")
                    }
                }
            }
            uiHelper.attachTo(surfaceView)
        } catch (t: Throwable) {
            Timber.e(t, "ObjectRenderer: Filament initialization failed safely")
            isDestroyed.set(true)
        }
    }

    fun updateXilonAura(color: FloatArray) {
        if (isDestroyed.get() || color.size < 4) return
        mainThreadHandler.post {
            if (isDestroyed.get()) return@post
            try {
                renderer?.let { rend ->
                    rend.clearOptions = rend.clearOptions.apply {
                        clear = true
                        clearColor = floatArrayOf(
                            color[0].coerceIn(0f, 1f) * 0.15f,
                            color[1].coerceIn(0f, 1f) * 0.15f,
                            color[2].coerceIn(0f, 1f) * 0.15f,
                            1.0f
                        )
                    }
                }
            } catch (_: Throwable) {
            }
        }
    }

    fun render(frame: Frame) {
        if (isDestroyed.get() || !uiHelper.isReadyToRender) return
        val sc = swapChain ?: return
        val rend = renderer ?: return
        val vw = view ?: return
        val cam = filamentCamera ?: return
        if (vw.viewport.width <= 0 || vw.viewport.height <= 0) return

        try {
            if (rend.beginFrame(sc, frame.timestamp)) {
                val projectionMatrix = FloatArray(16)
                frame.camera.getProjectionMatrix(projectionMatrix, 0, 0.05f, 100.0f)
                cam.setCustomProjection(projectionMatrix.map { it.toDouble() }.toDoubleArray(), 0.05, 100.0)

                val viewMatrix = FloatArray(16)
                frame.camera.getViewMatrix(viewMatrix, 0)
                cam.setModelMatrix(viewMatrix)

                synchronized(modelLock) {
                    anchorStates.forEach { (anchor, state) ->
                        if (anchor.trackingState == TrackingState.TRACKING) {
                            updateModelTransform(anchor, state)
                        }
                    }
                }

                rend.render(vw)
                rend.endFrame()
            }
        } catch (t: Throwable) {
            Timber.w(t, "ObjectRenderer: AR render frame skipped")
        }
    }

    fun renderFallback(frameTimeNanos: Long) {
        if (isDestroyed.get() || !uiHelper.isReadyToRender) return
        val sc = swapChain ?: return
        val rend = renderer ?: return
        val vw = view ?: return
        val cam = filamentCamera ?: return
        if (vw.viewport.width <= 0 || vw.viewport.height <= 0) return

        try {
            if (rend.beginFrame(sc, frameTimeNanos)) {
                val aspect = vw.viewport.width.toDouble() / vw.viewport.height.toDouble()
                if (aspect.isFinite() && aspect > 0.0) {
                    cam.setProjection(45.0, aspect, 0.05, 100.0, FilamentCamera.Fov.VERTICAL)
                    cam.lookAt(0.0, 0.6, 2.2, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0)
                }
                rend.render(vw)
                rend.endFrame()
            }
        } catch (t: Throwable) {
            Timber.w(t, "ObjectRenderer: Fallback frame skipped")
        }
    }

    fun onRotate(anchor: Anchor, deltaX: Float) {
        if (isDestroyed.get()) return
        synchronized(modelLock) {
            anchorStates[anchor]?.let { state ->
                val angle = deltaX * -0.01f
                val q = state.rotation
                val deltaQ = floatArrayOf(0f, sin(angle / 2.0).toFloat(), 0f, cos(angle / 2.0).toFloat())
                state.rotation = multiplyQuaternions(deltaQ, q).normalize()
            }
        }
    }

    private fun updateModelTransform(anchor: Anchor, state: ModelState) {
        val eng = engine ?: return
        val anchorMatrix = FloatArray(16)
        anchor.pose.toMatrix(anchorMatrix, 0)
        val rotationMatrix = FloatArray(16)
        quaternionToMatrix(rotationMatrix, state.rotation)
        val finalMatrix = FloatArray(16)
        Matrix.multiplyMM(finalMatrix, 0, anchorMatrix, 0, rotationMatrix, 0)
        val instance = eng.transformManager.getInstance(state.rootEntity)
        if (instance != 0) {
            eng.transformManager.setTransform(instance, finalMatrix)
        }
    }

    private fun quaternionToMatrix(matrix: FloatArray, q: FloatArray) {
        val (x, y, z, w) = q
        matrix[0] = 1f - 2f * (y * y + z * z); matrix[4] = 2f * (x * y - w * z); matrix[8] = 2f * (x * z + w * y); matrix[12] = 0f
        matrix[1] = 2f * (x * y + w * z); matrix[5] = 1f - 2f * (x * x + z * z); matrix[9] = 2f * (y * z - w * x); matrix[13] = 0f
        matrix[2] = 2f * (x * z - w * y); matrix[6] = 2f * (y * z + w * x); matrix[10] = 1f - 2f * (x * x + y * y); matrix[14] = 0f
        matrix[3] = 0f; matrix[7] = 0f; matrix[11] = 0f; matrix[15] = 1f
    }

    private fun multiplyQuaternions(q1: FloatArray, q2: FloatArray): FloatArray {
        return floatArrayOf(
            q1[3] * q2[0] + q1[0] * q2[3] + q1[1] * q2[2] - q1[2] * q2[1],
            q1[3] * q2[1] - q1[0] * q2[2] + q1[1] * q2[3] + q1[2] * q2[0],
            q1[3] * q2[2] + q1[0] * q2[1] - q1[1] * q2[0] + q1[2] * q2[3],
            q1[3] * q2[3] - q1[0] * q2[0] - q1[1] * q2[1] - q1[2] * q2[2]
        )
    }

    private fun FloatArray.normalize(): FloatArray {
        val len = sqrt(this.sumOf { (it * it).toDouble() }).toFloat()
        return if (len > 0f) this.map { it / len }.toFloatArray() else this
    }

    fun onSurfaceDestroyed() {
        if (isDestroyed.getAndSet(true)) return
        val destroyAction = {
            try {
                uiHelper.detach()
                displayHelper.detach()
                val eng = engine
                if (eng != null) {
                    swapChain?.let { eng.destroySwapChain(it) }
                    swapChain = null
                    renderer?.let { eng.destroyRenderer(it) }
                    renderer = null
                    view?.let { eng.destroyView(it) }
                    view = null
                    skybox?.let {
                        scene?.skybox = null
                        eng.destroySkybox(it)
                    }
                    skybox = null
                    if (lightEntity != 0) {
                        scene?.removeEntity(lightEntity)
                        eng.destroyEntity(lightEntity)
                        EntityManager.get().destroy(lightEntity)
                        lightEntity = 0
                    }
                    if (xilonEntity != 0) {
                        eng.destroyEntity(xilonEntity)
                        EntityManager.get().destroy(xilonEntity)
                        xilonEntity = 0
                    }
                    scene?.let { eng.destroyScene(it) }
                    scene = null
                    if (cameraEntity != 0) {
                        eng.destroyCameraComponent(cameraEntity)
                        eng.destroyEntity(cameraEntity)
                        EntityManager.get().destroy(cameraEntity)
                        cameraEntity = 0
                    }
                    filamentCamera = null
                    eng.flushAndWait()
                    eng.destroy()
                    engine = null
                }
            } catch (t: Throwable) {
                Timber.w(t, "ObjectRenderer: Cleanup completed with warning")
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            destroyAction()
        } else {
            mainThreadHandler.post(destroyAction)
        }
    }
}
