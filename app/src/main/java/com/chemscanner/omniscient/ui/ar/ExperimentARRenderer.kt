package com.chemscanner.omniscient.ui.ar

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.SurfaceView
import com.google.android.filament.*
import com.google.android.filament.android.DisplayHelper
import com.google.android.filament.android.UiHelper
import com.google.ar.core.Anchor
import com.google.ar.core.Frame
import timber.log.Timber
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * EXPERIMENT AR RENDERER v2.0 (MAIN-THREAD FILAMENT + UiHelper, CRASH-PROOF).
 * Fixes zero-height viewport division by zero (NaN aspect -> Filament PreconditionPanic)
 * and cross-thread GLSurfaceView EGL conflicts.
 */
class ExperimentARRenderer(context: Context, private val surfaceView: SurfaceView) {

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

    private var material: Material? = null
    private var materialInstance: MaterialInstance? = null
    private var vertexBuffer: VertexBuffer? = null
    private var indexBuffer: IndexBuffer? = null

    private val placedAnchors = mutableMapOf<Anchor, Int>()
    private val createdEntities = mutableListOf<Int>()

    init {
        initializeFilamentSafe(context)
    }

    private fun initializeFilamentSafe(context: Context) {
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
            rend.clearOptions = rend.clearOptions.apply { clear = true }

            val materialBuffer = readUncompressedAsset(context, "materials/lit.filamat")
            val mat = Material.Builder().payload(materialBuffer, materialBuffer.remaining()).build(eng)
            val matInst = mat.createInstance().apply {
                setParameter("baseColor", Colors.RgbaType.SRGB, 0.8f, 0.8f, 0.0f, 1.0f)
                setParameter("metallic", 0.0f)
                setParameter("roughness", 0.4f)
            }

            val (verts, indices) = generateSphere(0.1f, 16, 16)
            val vBuf = VertexBuffer.Builder()
                .bufferCount(1)
                .vertexCount(verts.capacity() / 3)
                .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
                .build(eng)
            vBuf.setBufferAt(eng, 0, verts)

            val iBuf = IndexBuffer.Builder()
                .indexCount(indices.capacity())
                .bufferType(IndexBuffer.Builder.IndexType.USHORT)
                .build(eng)
            iBuf.setBuffer(eng, indices)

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
            material = mat
            materialInstance = matInst
            vertexBuffer = vBuf
            indexBuffer = iBuf
            skybox = sky
            lightEntity = light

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
                        Timber.e(t, "ExperimentARRenderer: SwapChain creation failed")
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
            Timber.e(t, "ExperimentARRenderer: Filament initialization failed safely")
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
            rend.clearOptions = rend.clearOptions.apply { clear = true }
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
            Timber.w(t, "ExperimentARRenderer: AR frame skipped")
        }
    }

    fun renderFallback(timestamp: Long) {
        if (isDestroyed.get() || !uiHelper.isReadyToRender) return
        val sc = swapChain ?: return
        val rend = renderer ?: return
        val vw = view ?: return
        val cam = camera ?: return
        val w = vw.viewport.width
        val h = vw.viewport.height
        if (w <= 0 || h <= 0) return

        try {
            rend.clearOptions = rend.clearOptions.apply { clear = true }
            if (rend.beginFrame(sc, timestamp)) {
                val aspect = w.toDouble() / h.toDouble()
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

    fun addLabel(anchor: Anchor) {
        if (isDestroyed.get()) return
        val eng = engine ?: return
        val entity = createEntity() ?: return
        scene?.addEntity(entity)
        val transformManager = eng.transformManager
        val instance = transformManager.create(entity)
        val matrix = FloatArray(16)
        anchor.pose.toMatrix(matrix, 0)
        transformManager.setTransform(instance, matrix)
        placedAnchors[anchor] = instance
    }

    fun addLabelAtDefault() {
        if (isDestroyed.get()) return
        val eng = engine ?: return
        val entity = createEntity() ?: return
        scene?.addEntity(entity)
        val transformManager = eng.transformManager
        val instance = transformManager.create(entity)
        val matrix = FloatArray(16)
        android.opengl.Matrix.setIdentityM(matrix, 0)
        android.opengl.Matrix.translateM(matrix, 0, (createdEntities.size * 0.2f), 0f, 0f)
        transformManager.setTransform(instance, matrix)
    }

    private fun createEntity(): Int? {
        val eng = engine ?: return null
        val matInst = materialInstance ?: return null
        val vBuf = vertexBuffer ?: return null
        val iBuf = indexBuffer ?: return null
        val entity = EntityManager.get().create()
        RenderableManager.Builder(1)
            .boundingBox(Box(-0.1f, -0.1f, -0.1f, 0.1f, 0.1f, 0.1f))
            .material(0, matInst)
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vBuf, iBuf)
            .culling(true)
            .build(eng, entity)
        createdEntities.add(entity)
        return entity
    }

    fun destroy() {
        if (isDestroyed.getAndSet(true)) return
        val action = {
            try {
                uiHelper.detach()
                displayHelper.detach()
                val eng = engine
                if (eng != null) {
                    createdEntities.forEach { entity ->
                        scene?.removeEntity(entity)
                        eng.destroyEntity(entity)
                        EntityManager.get().destroy(entity)
                    }
                    createdEntities.clear()
                    placedAnchors.clear()
                    materialInstance?.let { eng.destroyMaterialInstance(it) }
                    materialInstance = null
                    material?.let { eng.destroyMaterial(it) }
                    material = null
                    vertexBuffer?.let { eng.destroyVertexBuffer(it) }
                    vertexBuffer = null
                    indexBuffer?.let { eng.destroyIndexBuffer(it) }
                    indexBuffer = null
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
                Timber.w(t, "ExperimentARRenderer: Cleanup warning")
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) action() else mainHandler.post(action)
    }

    private fun readUncompressedAsset(context: Context, assetName: String): ByteBuffer {
        context.assets.open(assetName).use { input ->
            val bytes = input.readBytes()
            return ByteBuffer.allocateDirect(bytes.size).put(bytes).apply { rewind() }
        }
    }

    private fun generateSphere(radius: Float, stacks: Int, sectors: Int): Pair<java.nio.FloatBuffer, java.nio.ShortBuffer> {
        val vertices = mutableListOf<Float>()
        val indices = mutableListOf<Short>()
        val pi = PI.toFloat()
        for (i in 0..stacks) {
            val stackAngle = pi / 2 - i * (pi / stacks)
            val xy = radius * cos(stackAngle)
            val z = radius * sin(stackAngle)
            for (j in 0..sectors) {
                val sectorAngle = j * (2 * pi / sectors)
                vertices.addAll(listOf(xy * cos(sectorAngle), xy * sin(sectorAngle), z))
            }
        }
        for (i in 0 until stacks) {
            for (j in 0 until sectors) {
                val first = (i * (sectors + 1)) + j
                val second = first + sectors + 1
                indices.addAll(listOf(first.toShort(), second.toShort(), (first + 1).toShort()))
                indices.addAll(listOf(second.toShort(), (second + 1).toShort(), (first + 1).toShort()))
            }
        }
        return Pair(
            ByteBuffer.allocateDirect(vertices.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(vertices.toFloatArray()).apply { rewind() },
            ByteBuffer.allocateDirect(indices.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().put(indices.toShortArray()).apply { rewind() }
        )
    }
}
