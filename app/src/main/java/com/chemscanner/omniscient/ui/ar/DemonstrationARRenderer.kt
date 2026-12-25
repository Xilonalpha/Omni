package com.chemscanner.omniscient.ui.ar

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.SurfaceView
import com.google.android.filament.Camera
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
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.ar.core.Anchor
import com.google.ar.core.Frame
import timber.log.Timber
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * DEMONSTRATION AR RENDERER v2.0 (MAIN-THREAD FILAMENT + UiHelper, CRASH-PROOF).
 */
class DemonstrationARRenderer(context: Context, private val surfaceView: SurfaceView) {

    private val isDestroyed = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val displayHelper = DisplayHelper(context)
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)

    var engine: Engine? = null
        private set
    private var renderer: Renderer? = null
    private var scene: Scene? = null
    private var view: View? = null
    private var camera: Camera? = null
    private var cameraEntity: Int = 0
    private var lightEntity: Int = 0
    private var skybox: Skybox? = null
    private var swapChain: SwapChain? = null

    private var materialProvider: UbershaderProvider? = null
    private var assetLoader: AssetLoader? = null
    private var resourceLoader: ResourceLoader? = null

    private val loadedAssets = mutableMapOf<String, FilamentAsset>()

    init {
        initializeFilamentSafe()
    }

    private fun initializeFilamentSafe() {
        try {
            Filament.init()
            Gltfio.init()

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
                clearColor = floatArrayOf(0.04f, 0.08f, 0.14f, 1.0f)
            }

            val matProvider = UbershaderProvider(eng)
            val aLoader = AssetLoader(eng, matProvider, EntityManager.get())
            val rLoader = ResourceLoader(eng)

            val sky = Skybox.Builder().color(0.08f, 0.13f, 0.22f, 1.0f).build(eng)
            scn.skybox = sky

            val light = EntityManager.get().create()
            LightManager.Builder(LightManager.Type.SUN)
                .color(1.0f, 1.0f, 0.95f)
                .intensity(100_000.0f)
                .direction(0.7f, -1.0f, -0.8f)
                .sunAngularRadius(1.9f)
                .castShadows(true)
                .build(eng, light)
            scn.addEntity(light)

            engine = eng
            renderer = rend
            scene = scn
            view = vw
            cameraEntity = camEnt
            camera = cam
            skybox = sky
            lightEntity = light
            materialProvider = matProvider
            assetLoader = aLoader
            resourceLoader = rLoader

            uiHelper.renderCallback = object : UiHelper.RendererCallback {
                override fun onNativeWindowChanged(surface: Surface) {
                    if (isDestroyed.get() || !surface.isValid) return
                    val activeEngine = engine ?: return
                    val activeRenderer = renderer ?: return
                    try {
                        swapChain?.let { activeEngine.destroySwapChain(it) }
                        swapChain = activeEngine.createSwapChain(surface)
                        surfaceView.display?.let { displayHelper.attach(activeRenderer, it) }
                    } catch (t: Throwable) {
                        Timber.e(t, "DemonstrationARRenderer: SwapChain creation failed")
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
                        } catch (_: Throwable) {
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
                            camera?.setProjection(45.0, aspect, 0.1, 100.0, Camera.Fov.VERTICAL)
                        }
                    } catch (_: Throwable) {
                    }
                }
            }
            uiHelper.attachTo(surfaceView)
        } catch (t: Throwable) {
            Timber.e(t, "DemonstrationARRenderer: Filament initialization failed safely")
            isDestroyed.set(true)
        }
    }

    fun render(frame: Frame) {
        if (isDestroyed.get() || !uiHelper.isReadyToRender) return
        val sc = swapChain ?: return
        val rend = renderer ?: return
        val vw = view ?: return
        val cam = camera ?: return
        if (vw.viewport.width <= 0 || vw.viewport.height <= 0) return

        try {
            if (rend.beginFrame(sc, frame.timestamp)) {
                val projectionMatrix = FloatArray(16)
                frame.camera.getProjectionMatrix(projectionMatrix, 0, 0.1f, 100.0f)
                cam.setCustomProjection(projectionMatrix.map { it.toDouble() }.toDoubleArray(), 0.1, 100.0)

                val viewMatrix = FloatArray(16)
                frame.camera.getViewMatrix(viewMatrix, 0)
                cam.setModelMatrix(viewMatrix)

                rend.render(vw)
                rend.endFrame()
            }
        } catch (t: Throwable) {
            Timber.w(t, "DemonstrationARRenderer: AR frame skipped")
        }
    }

    fun renderFallback(frameTimeNanos: Long) {
        if (isDestroyed.get() || !uiHelper.isReadyToRender) return
        val sc = swapChain ?: return
        val rend = renderer ?: return
        val vw = view ?: return
        val cam = camera ?: return
        if (vw.viewport.width <= 0 || vw.viewport.height <= 0) return

        try {
            if (rend.beginFrame(sc, frameTimeNanos)) {
                val aspect = vw.viewport.width.toDouble() / vw.viewport.height.toDouble()
                if (aspect.isFinite() && aspect > 0.0) {
                    cam.setProjection(45.0, aspect, 0.1, 100.0, Camera.Fov.VERTICAL)
                    cam.lookAt(0.0, 0.5, 2.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0)
                }
                rend.render(vw)
                rend.endFrame()
            }
        } catch (_: Throwable) {
        }
    }

    fun addModel(anchor: Anchor, modelName: String, modelBuffer: ByteBuffer) {
        if (isDestroyed.get()) return
        val eng = engine ?: return
        val aLoader = assetLoader ?: return
        val rLoader = resourceLoader ?: return
        val scn = scene ?: return
        try {
            val asset = aLoader.createAsset(modelBuffer) ?: return
            rLoader.loadResources(asset)
            asset.releaseSourceData()
            scn.addEntities(asset.entities)
            loadedAssets[modelName] = asset

            val transformManager = eng.transformManager
            val instance = transformManager.getInstance(asset.root)
            if (instance != 0) {
                val matrix = FloatArray(16)
                anchor.pose.toMatrix(matrix, 0)
                transformManager.setTransform(instance, matrix)
            }
        } catch (t: Throwable) {
            Timber.e(t, "DemonstrationARRenderer: Failed to load model $modelName")
        }
    }

    fun showModel(modelName: String) {
        if (isDestroyed.get()) return
        loadedAssets[modelName]?.let { scene?.addEntities(it.entities) }
    }

    fun hideModel(modelName: String) {
        if (isDestroyed.get()) return
        loadedAssets[modelName]?.let { asset ->
            asset.entities.forEach { scene?.removeEntity(it) }
        }
    }

    fun destroy() {
        if (isDestroyed.getAndSet(true)) return
        val action = {
            try {
                uiHelper.detach()
                displayHelper.detach()
                val eng = engine
                if (eng != null) {
                    loadedAssets.values.forEach { asset ->
                        scene?.removeEntities(asset.entities)
                        assetLoader?.destroyAsset(asset)
                    }
                    loadedAssets.clear()
                    resourceLoader?.destroy()
                    resourceLoader = null
                    assetLoader?.destroy()
                    assetLoader = null
                    materialProvider?.destroyMaterials()
                    materialProvider?.destroy()
                    materialProvider = null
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
                    scene?.let { eng.destroyScene(it) }
                    scene = null
                    if (cameraEntity != 0) {
                        eng.destroyCameraComponent(cameraEntity)
                        eng.destroyEntity(cameraEntity)
                        EntityManager.get().destroy(cameraEntity)
                        cameraEntity = 0
                    }
                    camera = null
                    eng.flushAndWait()
                    eng.destroy()
                    engine = null
                }
            } catch (t: Throwable) {
                Timber.w(t, "DemonstrationARRenderer: Cleanup warning")
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) action() else mainHandler.post(action)
    }
}
