package com.holoar.spatial.spatial

import com.google.android.filament.Box
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndexBuffer
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.Scene
import com.google.android.filament.VertexBuffer
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Procedural Filament curved-to-flat mesh generator for a 3D holographic browser screen
 * and its top holographic title bezel.
 *
 * Uses Filament VertexBuffer/IndexBuffer directly so vertex positions and normals morph smoothly
 * between flat (curvature = 0f) and curved cinema cylinder (curvature = 1f) without tearing down
 * the underlying VideoTexture / Stream / WebView.
 */
class CurvedScreenMesh(
    private val engine: Engine,
    private val scene: Scene,
    screenMaterial: MaterialInstance,
    bezelMaterial: MaterialInstance,
    private val cols: Int = 24,
    private val rows: Int = 2
) {
    private val vertexCount = (cols + 1) * (rows + 1)
    private val indexCount = cols * rows * 6

    private val screenEntity: Int = EntityManager.get().create()
    private val bezelEntity: Int = EntityManager.get().create()

    private val screenVertexBuffer: VertexBuffer
    private val screenIndexBuffer: IndexBuffer
    private val bezelVertexBuffer: VertexBuffer
    private val bezelIndexBuffer: IndexBuffer

    // Interleaved: position(3 floats) + uv0(2 floats) = 5 floats = 20 bytes per vertex
    private val screenFloatBuffer: ByteBuffer =
        ByteBuffer.allocateDirect(vertexCount * 5 * 4).order(ByteOrder.nativeOrder())

    private val bezelVertexCount = (cols + 1) * 2
    private val bezelIndexCount = cols * 6
    private val bezelFloatBuffer: ByteBuffer =
        ByteBuffer.allocateDirect(bezelVertexCount * 5 * 4).order(ByteOrder.nativeOrder())

    private var currentCurvature = -1f
    private var isDestroyed = false

    val primaryEntity: Int get() = screenEntity

    init {
        screenVertexBuffer = VertexBuffer.Builder()
            .bufferCount(1)
            .vertexCount(vertexCount)
            .attribute(
                VertexBuffer.VertexAttribute.POSITION,
                0,
                VertexBuffer.AttributeType.FLOAT3,
                0,
                20
            )
            .attribute(
                VertexBuffer.VertexAttribute.UV0,
                0,
                VertexBuffer.AttributeType.FLOAT2,
                12,
                20
            )
            .build(engine)

        screenIndexBuffer = IndexBuffer.Builder()
            .indexCount(indexCount)
            .bufferType(IndexBuffer.Builder.IndexType.USHORT)
            .build(engine)

        val screenIndices = ByteBuffer.allocateDirect(indexCount * 2).order(ByteOrder.nativeOrder())
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val tl = (r * (cols + 1) + c).toShort()
                val tr = (tl + 1).toShort()
                val bl = ((r + 1) * (cols + 1) + c).toShort()
                val br = (bl + 1).toShort()
                // Counter-clockwise front face (+Z)
                screenIndices.putShort(tl)
                screenIndices.putShort(bl)
                screenIndices.putShort(tr)
                screenIndices.putShort(tr)
                screenIndices.putShort(bl)
                screenIndices.putShort(br)
            }
        }
        screenIndices.flip()
        screenIndexBuffer.setBuffer(engine, screenIndices)

        bezelVertexBuffer = VertexBuffer.Builder()
            .bufferCount(1)
            .vertexCount(bezelVertexCount)
            .attribute(
                VertexBuffer.VertexAttribute.POSITION,
                0,
                VertexBuffer.AttributeType.FLOAT3,
                0,
                20
            )
            .attribute(
                VertexBuffer.VertexAttribute.UV0,
                0,
                VertexBuffer.AttributeType.FLOAT2,
                12,
                20
            )
            .build(engine)

        bezelIndexBuffer = IndexBuffer.Builder()
            .indexCount(bezelIndexCount)
            .bufferType(IndexBuffer.Builder.IndexType.USHORT)
            .build(engine)

        val bezelIndices = ByteBuffer.allocateDirect(bezelIndexCount * 2).order(ByteOrder.nativeOrder())
        for (c in 0 until cols) {
            val tl = c.toShort()
            val tr = (c + 1).toShort()
            val bl = (cols + 1 + c).toShort()
            val br = (bl + 1).toShort()
            bezelIndices.putShort(tl)
            bezelIndices.putShort(bl)
            bezelIndices.putShort(tr)
            bezelIndices.putShort(tr)
            bezelIndices.putShort(bl)
            bezelIndices.putShort(br)
        }
        bezelIndices.flip()
        bezelIndexBuffer.setBuffer(engine, bezelIndices)

        updateCurvature(0.25f)

        RenderableManager.Builder(1)
            .boundingBox(Box(0f, 0f, 0f, 0.8f, 0.5f, 0.5f))
            .geometry(
                0,
                RenderableManager.PrimitiveType.TRIANGLES,
                screenVertexBuffer,
                screenIndexBuffer
            )
            .material(0, screenMaterial)
            .culling(false)
            .castShadows(true)
            .receiveShadows(false)
            .build(engine, screenEntity)

        RenderableManager.Builder(1)
            .boundingBox(Box(0f, 0.4f, 0f, 0.8f, 0.1f, 0.5f))
            .geometry(
                0,
                RenderableManager.PrimitiveType.TRIANGLES,
                bezelVertexBuffer,
                bezelIndexBuffer
            )
            .material(0, bezelMaterial)
            .culling(false)
            .castShadows(true)
            .receiveShadows(true)
            .build(engine, bezelEntity)

        if (!engine.transformManager.hasComponent(screenEntity)) {
            engine.transformManager.create(screenEntity)
        }
        if (!engine.transformManager.hasComponent(bezelEntity)) {
            engine.transformManager.create(bezelEntity)
        }
        val screenTransform = engine.transformManager.getInstance(screenEntity)
        val bezelTransform = engine.transformManager.getInstance(bezelEntity)
        engine.transformManager.setParent(bezelTransform, screenTransform)

        scene.addEntity(screenEntity)
        scene.addEntity(bezelEntity)
    }

    fun updateCurvature(curvature: Float) {
        if (isDestroyed) return
        val clamped = curvature.coerceIn(0f, 1f)
        if (kotlin.math.abs(clamped - currentCurvature) < 0.002f) return
        currentCurvature = clamped

        val fb = screenFloatBuffer.asFloatBuffer()
        fb.clear()
        for (r in 0..rows) {
            val vTouch = r.toFloat() / rows.toFloat()
            val vUv = 1f - vTouch
            for (c in 0..cols) {
                val u = c.toFloat() / cols.toFloat()
                val (pos, _) = SpatialMath.sampleScreenSurface(u, vTouch, clamped)
                fb.put(pos.x)
                fb.put(pos.y)
                fb.put(pos.z)
                fb.put(u)
                fb.put(vUv)
            }
        }
        screenFloatBuffer.rewind()
        screenVertexBuffer.setBufferAt(engine, 0, screenFloatBuffer)

        val bfb = bezelFloatBuffer.asFloatBuffer()
        bfb.clear()
        val bezelBottomY = SpatialMath.DEFAULT_SCREEN_HEIGHT_METERS * 0.5f + 0.004f
        val bezelTopY = bezelBottomY + SpatialMath.BEZEL_HEIGHT_METERS
        for (rowIdx in 0..1) {
            val y = if (rowIdx == 0) bezelTopY else bezelBottomY
            val vUv = if (rowIdx == 0) 1f else 0f
            for (c in 0..cols) {
                val u = c.toFloat() / cols.toFloat()
                val (pos, _) = SpatialMath.sampleScreenSurface(u, 0f, clamped)
                bfb.put(pos.x)
                bfb.put(y)
                bfb.put(pos.z)
                bfb.put(u)
                bfb.put(vUv)
            }
        }
        bezelFloatBuffer.rewind()
        bezelVertexBuffer.setBufferAt(engine, 0, bezelFloatBuffer)
    }

    fun setWorldTransform(columnMajorMatrix: FloatArray) {
        if (isDestroyed) return
        val instance = engine.transformManager.getInstance(screenEntity)
        if (instance != 0) {
            engine.transformManager.setTransform(instance, columnMajorMatrix)
        }
    }

    fun setVisible(visible: Boolean) {
        if (isDestroyed) return
        val mask = if (visible) 0xFF else 0x00
        val rm = engine.renderableManager
        val sInst = rm.getInstance(screenEntity)
        if (sInst != 0) rm.setLayerMask(sInst, 0xFF, mask)
        val bInst = rm.getInstance(bezelEntity)
        if (bInst != 0) rm.setLayerMask(bInst, 0xFF, mask)
    }

fun destroy() {
        if (isDestroyed) return
        isDestroyed = true
        scene.removeEntity(bezelEntity)
        scene.removeEntity(screenEntity)
        engine.destroyEntity(bezelEntity)
        engine.destroyEntity(screenEntity)
        EntityManager.get().destroy(bezelEntity)
        EntityManager.get().destroy(screenEntity)
        engine.destroyVertexBuffer(screenVertexBuffer)
        engine.destroyIndexBuffer(screenIndexBuffer)
        engine.destroyVertexBuffer(bezelVertexBuffer)
        engine.destroyIndexBuffer(bezelIndexBuffer)
    }
}
