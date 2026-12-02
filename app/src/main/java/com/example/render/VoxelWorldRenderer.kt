package com.example.render

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import com.example.model.AnimStyle
import com.example.model.BlockType
import com.example.model.CameraMode
import com.example.model.HatStyle
import com.example.model.IslandBlock
import com.example.model.IslandCreation
import com.example.model.IslandExplorer
import com.example.model.parseHexColorRgb
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentHashMap
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class RaycastBlockTarget(
    val placeX: Int,
    val placeY: Int,
    val placeZ: Int,
    val hitBlockId: String?,
    val hitOwnBlock: Boolean
)

class VoxelWorldRenderer(
    private val onCreationTapped: (IslandCreation?) -> Unit,
    private val onSpotPicked: (Float, Float) -> Unit,
    private val onCameraYawChanged: (Float) -> Unit,
    private val onWalkTargetChanged: (RaycastBlockTarget?) -> Unit,
    private val onPlayerMoved: (Float, Float, Float, Float) -> Unit
) : GLSurfaceView.Renderer {

    @Volatile var cameraMode: CameraMode = CameraMode.PAN
    @Volatile var isPickingSpot: Boolean = false
    @Volatile var spotX: Float = 0f
    @Volatile var spotZ: Float = 0f
    @Volatile var selectedCreationId: String? = null
    @Volatile var currentUserId: String = ""

    // Camera state (guarded by lock for thread safety between UI & GL threads)
    private val stateLock = Any()
    private var targetX = 0f
    private var targetY = 1.0f
    private var targetZ = 0f
    private var orbitYaw = 35f
    private var orbitPitch = 38f
    private var orbitDistance = 18f

    private var desiredTargetX = 0f
    private var desiredTargetZ = 0f
    private var desiredOrbitYaw = 35f
    private var desiredOrbitPitch = 38f
    private var desiredOrbitDistance = 18f

    private var walkX = 0f
    private var walkY = 1.0f
    private var walkZ = 8f
    private var walkYaw = 0f
    private var walkPitch = -5f

    private var joyForward = 0f
    private var joyStrafe = 0f

    private var viewWidth = 1080
    private var viewHeight = 1920

    // World data snapshots
    @Volatile private var creations: List<IslandCreation> = emptyList()
    @Volatile private var blocks: List<IslandBlock> = emptyList()
    @Volatile private var blockMap: Map<Triple<Int, Int, Int>, IslandBlock> = emptyMap()
    @Volatile private var explorers: List<IslandExplorer> = emptyList()
    @Volatile private var localAvatar: IslandExplorer? = null

    // GL handles
    private var program = 0
    private var aPosLoc = 0
    private var aNormalLoc = 0
    private var aColorLoc = 0
    private var uMvpLoc = 0
    private var uModelLoc = 0
    private var uAlphaLoc = 0

    // Static terrain geometry
    private var terrainBuffer: FloatBuffer? = null
    private var terrainVertexCount = 0

    // Dynamic reusable unit cube buffer & creation mesh cache
    private val creationMeshCache = ConcurrentHashMap<String, Pair<FloatBuffer, Int>>()
    private val tempMvp = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)

    private var lastFrameTimeMs = SystemClock.uptimeMillis()
    private var lastPresenceEmitMs = 0L
    private var lastReportedYaw = -999f

    private val scratchBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(64 * 1024 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    fun updateWorldData(
        newCreations: List<IslandCreation>,
        newBlocks: List<IslandBlock>,
        newExplorers: List<IslandExplorer>,
        myAvatar: IslandExplorer?
    ) {
        creations = newCreations
        blocks = newBlocks
        blockMap = newBlocks.associateBy { Triple(it.bx.toInt(), it.by.toInt(), it.bz.toInt()) }
        explorers = newExplorers
        localAvatar = myAvatar
    }

    fun setJoystickVector(strafe: Float, forward: Float) {
        synchronized(stateLock) {
            joyStrafe = strafe.coerceIn(-1f, 1f)
            joyForward = forward.coerceIn(-1f, 1f)
        }
    }

    fun flyTo(x: Float, z: Float) {
        synchronized(stateLock) {
            if (cameraMode == CameraMode.WALK) {
                walkX = x.coerceIn(-22f, 22f)
                walkZ = (z + 4.5f).coerceIn(-22f, 22f)
                walkY = groundHeightAt(walkX, walkZ)
                walkYaw = 0f
                walkPitch = -8f
            } else {
                desiredTargetX = x.coerceIn(-22f, 22f)
                desiredTargetZ = z.coerceIn(-22f, 22f)
                desiredOrbitDistance = 12f
                desiredOrbitPitch = 32f
            }
        }
    }

    fun recentre() {
        synchronized(stateLock) {
            if (cameraMode == CameraMode.WALK) {
                walkX = 0f
                walkZ = 8f
                walkY = groundHeightAt(0f, 8f)
                walkYaw = 0f
                walkPitch = -5f
            } else {
                desiredTargetX = 0f
                desiredTargetZ = 0f
                desiredOrbitYaw = 35f
                desiredOrbitPitch = 38f
                desiredOrbitDistance = 18f
            }
        }
    }

    fun onModeChanged(newMode: CameraMode) {
        synchronized(stateLock) {
            if (newMode == CameraMode.WALK && cameraMode != CameraMode.WALK) {
                walkX = targetX.coerceIn(-22f, 22f)
                walkZ = (targetZ + 4f).coerceIn(-22f, 22f)
                walkY = groundHeightAt(walkX, walkZ)
                walkYaw = orbitYaw
                walkPitch = -6f
            } else if (newMode != CameraMode.WALK && cameraMode == CameraMode.WALK) {
                desiredTargetX = walkX.coerceIn(-22f, 22f)
                desiredTargetZ = walkZ.coerceIn(-22f, 22f)
                desiredOrbitYaw = walkYaw
                desiredOrbitPitch = 36f
                desiredOrbitDistance = 15f
            }
            cameraMode = newMode
        }
    }

    fun handleDrag(dx: Float, dy: Float) {
        synchronized(stateLock) {
            when (cameraMode) {
                CameraMode.PAN -> {
                    val scale = orbitDistance * 0.0022f
                    val rad = Math.toRadians(orbitYaw.toDouble())
                    val cosY = cos(rad).toFloat()
                    val sinY = sin(rad).toFloat()
                    val rightX = cosY
                    val rightZ = -sinY
                    val fwdX = -sinY
                    val fwdZ = -cosY
                    desiredTargetX = (desiredTargetX - dx * scale * rightX - dy * scale * fwdX).coerceIn(-24f, 24f)
                    desiredTargetZ = (desiredTargetZ - dx * scale * rightZ - dy * scale * fwdZ).coerceIn(-24f, 24f)
                }
                CameraMode.ORBIT -> {
                    desiredOrbitYaw -= dx * 0.28f
                    desiredOrbitPitch = (desiredOrbitPitch + dy * 0.22f).coerceIn(14f, 76f)
                }
                CameraMode.WALK -> {
                    walkYaw -= dx * 0.22f
                    walkPitch = (walkPitch - dy * 0.18f).coerceIn(-75f, 75f)
                }
            }
        }
    }

    fun handlePinch(scaleFactor: Float) {
        synchronized(stateLock) {
            if (cameraMode != CameraMode.WALK && scaleFactor > 0.1f) {
                desiredOrbitDistance = (desiredOrbitDistance / scaleFactor).coerceIn(6f, 40f)
            }
        }
    }

    fun handleTap(sx: Float, sy: Float) {
        val w = viewWidth.toFloat().coerceAtLeast(1f)
        val h = viewHeight.toFloat().coerceAtLeast(1f)
        val ndcX = (2f * sx) / w - 1f
        val ndcY = 1f - (2f * sy) / h

        val invVp = FloatArray(16)
        val vpCopy = FloatArray(16)
        synchronized(stateLock) {
            System.arraycopy(vpMatrix, 0, vpCopy, 0, 16)
        }
        if (!Matrix.invertM(invVp, 0, vpCopy, 0)) return

        val nearWorld = FloatArray(4)
        val farWorld = FloatArray(4)
        Matrix.multiplyMV(nearWorld, 0, invVp, 0, floatArrayOf(ndcX, ndcY, -1f, 1f), 0)
        Matrix.multiplyMV(farWorld, 0, invVp, 0, floatArrayOf(ndcX, ndcY, 1f, 1f), 0)
        if (abs(nearWorld[3]) < 1e-5f || abs(farWorld[3]) < 1e-5f) return

        val ox = nearWorld[0] / nearWorld[3]
        val oy = nearWorld[1] / nearWorld[3]
        val oz = nearWorld[2] / nearWorld[3]
        val fx = farWorld[0] / farWorld[3]
        val fy = farWorld[1] / farWorld[3]
        val fz = farWorld[2] / farWorld[3]
        val dx = fx - ox
        val dy = fy - oy
        val dz = fz - oz

        if (isPickingSpot) {
            if (abs(dy) > 1e-4f) {
                val t = (0.5f - oy) / dy
                if (t > 0f) {
                    val hitX = (ox + dx * t).coerceIn(-21f, 21f)
                    val hitZ = (oz + dz * t).coerceIn(-21f, 21f)
                    spotX = hitX
                    spotZ = hitZ
                    onSpotPicked(hitX, hitZ)
                }
            }
            return
        }

        // Hit-test creations by closest ray-to-center distance
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f)
        val rdx = dx / len
        val rdy = dy / len
        val rdz = dz / len

        var best: IslandCreation? = null
        var bestT = Float.MAX_VALUE
        for (c in creations) {
            val cx = c.worldX.toFloat()
            val cz = c.worldZ.toFloat()
            val cy = groundHeightAt(cx, cz) + 2.0f
            val vx = cx - ox
            val vy = cy - oy
            val vz = cz - oz
            val proj = vx * rdx + vy * rdy + vz * rdz
            if (proj <= 0f) continue
            val px = ox + rdx * proj - cx
            val py = oy + rdy * proj - cy
            val pz = oz + rdz * proj - cz
            val distSq = px * px + py * py + pz * pz
            if (distSq <= 6.25f && proj < bestT) {
                bestT = proj
                best = c
            }
        }
        selectedCreationId = best?.id
        onCreationTapped(best)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.75f, 0.91f, 0.99f, 1.0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        program = createProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        aPosLoc = GLES20.glGetAttribLocation(program, "aPosition")
        aNormalLoc = GLES20.glGetAttribLocation(program, "aNormal")
        aColorLoc = GLES20.glGetAttribLocation(program, "aColor")
        uMvpLoc = GLES20.glGetUniformLocation(program, "uMvpMatrix")
        uModelLoc = GLES20.glGetUniformLocation(program, "uModelMatrix")
        uAlphaLoc = GLES20.glGetUniformLocation(program, "uAlpha")

        buildTerrainMesh()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewWidth = width.coerceAtLeast(1)
        viewHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, viewWidth, viewHeight)
        val ratio = viewWidth.toFloat() / viewHeight.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 56f, ratio, 0.25f, 180f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val nowMs = SystemClock.uptimeMillis()
        val dt = ((nowMs - lastFrameTimeMs).coerceIn(1L, 64L)) / 1000f
        lastFrameTimeMs = nowMs
        val animSec = nowMs / 1000f

        updateCameraAndMovement(dt, nowMs)

        // Subtle sky sun pulse
        val skyShift = 0.015f * sin(animSec * 0.25f)
        GLES20.glClearColor(0.74f + skyShift, 0.91f, 0.99f, 1.0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        GLES20.glUseProgram(program)

        // 1. Static sunlit voxel meadow terrain
        terrainBuffer?.let { buf ->
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.multiplyMM(tempMvp, 0, vpMatrix, 0, modelMatrix, 0)
            drawVertexBuffer(buf, terrainVertexCount, tempMvp, modelMatrix, 1.0f)
        }

        // 2. Shared player-placed voxel blocks
        renderPlacedBlocks()

        // 3. AI-sculpted animated creations
        renderCreations(animSec)

        // 4. Live explorer voxel avatars
        renderExplorers(animSec)

        // 5. Spot-picking glowing beacon
        if (isPickingSpot) {
            renderSpotBeacon(animSec)
        }

        // 6. Walk-mode raycast target & block highlight
        if (cameraMode == CameraMode.WALK) {
            val hit = computeWalkRaycast()
            onWalkTargetChanged(hit)
            if (hit != null) {
                renderTargetHighlight(hit)
            }
        } else {
            onWalkTargetChanged(null)
        }
    }

    private fun updateCameraAndMovement(dt: Float, nowMs: Long) {
        var emitX = 0f
        var emitY = 1f
        var emitZ = 6f
        var emitYaw = 0f
        var shouldEmit = false
        var yawForCompass = 0f

        synchronized(stateLock) {
            val lerpAlpha = (1f - kotlin.math.exp((-9f * dt).toDouble())).toFloat()
            targetX += (desiredTargetX - targetX) * lerpAlpha
            targetZ += (desiredTargetZ - targetZ) * lerpAlpha
            targetY = groundHeightAt(targetX, targetZ) + 0.6f
            orbitYaw += (desiredOrbitYaw - orbitYaw) * lerpAlpha
            orbitPitch += (desiredOrbitPitch - orbitPitch) * lerpAlpha
            orbitDistance += (desiredOrbitDistance - orbitDistance) * lerpAlpha

            if (cameraMode == CameraMode.WALK) {
                val speed = 6.2f * dt
                val yawRad = Math.toRadians(walkYaw.toDouble())
                val fwdX = -sin(yawRad).toFloat()
                val fwdZ = -cos(yawRad).toFloat()
                val rightX = cos(yawRad).toFloat()
                val rightZ = -sin(yawRad).toFloat()

                walkX = (walkX + (fwdX * joyForward + rightX * joyStrafe) * speed).coerceIn(-23f, 23f)
                walkZ = (walkZ + (fwdZ * joyForward + rightZ * joyStrafe) * speed).coerceIn(-23f, 23f)
                val targetGroundY = groundHeightAt(walkX, walkZ)
                walkY += (targetGroundY - walkY) * (1f - kotlin.math.exp((-12f * dt).toDouble())).toFloat()

                val eyeX = walkX
                val eyeY = walkY + 1.68f
                val eyeZ = walkZ
                val pitchRad = Math.toRadians(walkPitch.toDouble())
                val lookX = eyeX + (-sin(yawRad) * cos(pitchRad)).toFloat()
                val lookY = eyeY + sin(pitchRad).toFloat()
                val lookZ = eyeZ + (-cos(yawRad) * cos(pitchRad)).toFloat()

                Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, lookX, lookY, lookZ, 0f, 1f, 0f)
                yawForCompass = walkYaw
                emitX = walkX
                emitY = walkY
                emitZ = walkZ
                emitYaw = walkYaw
            } else {
                val yawRad = Math.toRadians(orbitYaw.toDouble())
                val pitchRad = Math.toRadians(orbitPitch.toDouble())
                val horiz = orbitDistance * cos(pitchRad).toFloat()
                val eyeX = targetX + horiz * sin(yawRad).toFloat()
                val eyeY = targetY + orbitDistance * sin(pitchRad).toFloat()
                val eyeZ = targetZ + horiz * cos(yawRad).toFloat()

                Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, targetX, targetY, targetZ, 0f, 1f, 0f)
                yawForCompass = orbitYaw
                emitX = targetX
                emitY = groundHeightAt(targetX, targetZ)
                emitZ = targetZ
                emitYaw = orbitYaw
            }

            Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

            if (nowMs - lastPresenceEmitMs > 1200L) {
                lastPresenceEmitMs = nowMs
                shouldEmit = true
            }
        }

        if (abs(yawForCompass - lastReportedYaw) > 0.5f) {
            lastReportedYaw = yawForCompass
            onCameraYawChanged(yawForCompass)
        }
        if (shouldEmit) {
            onPlayerMoved(emitX, emitY, emitZ, emitYaw)
        }
    }

    private fun renderPlacedBlocks() {
        val currentBlocks = blocks
        if (currentBlocks.isEmpty()) return

        // Batch opaque blocks first, translucent glass second
        val opaque = ArrayList<IslandBlock>(currentBlocks.size)
        val translucent = ArrayList<IslandBlock>()
        for (b in currentBlocks) {
            val type = BlockType.fromRaw(b.blockType)
            if (type.isTranslucent) translucent.add(b) else opaque.add(b)
        }

        if (opaque.isNotEmpty()) {
            drawBlockBatch(opaque, alpha = 1.0f)
        }
        if (translucent.isNotEmpty()) {
            GLES20.glDepthMask(false)
            drawBlockBatch(translucent, alpha = 0.62f)
            GLES20.glDepthMask(true)
        }
    }

    private fun drawBlockBatch(list: List<IslandBlock>, alpha: Float) {
        val maxPerBatch = 150
        var idx = 0
        while (idx < list.size) {
            val end = min(idx + maxPerBatch, list.size)
            scratchBuffer.clear()
            var count = 0
            for (i in idx until end) {
                val b = list[i]
                val type = BlockType.fromRaw(b.blockType)
                val (tr, tg, tb) = parseHexColorRgb(type.topHex)
                val (sr, sg, sb) = parseHexColorRgb(type.sideHex)
                val (br, bg, bb) = parseHexColorRgb(type.bottomHex)
                val cx = b.bx.toFloat()
                val cy = b.by.toFloat() + 0.5f
                val cz = b.bz.toFloat()
                appendBox(
                    scratchBuffer, cx, cy, cz, 1f, 1f, 1f,
                    tr, tg, tb, sr, sg, sb, br, bg, bb
                )
                count += 36
            }
            scratchBuffer.flip()
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.multiplyMM(tempMvp, 0, vpMatrix, 0, modelMatrix, 0)
            drawVertexBuffer(scratchBuffer, count, tempMvp, modelMatrix, alpha)
            idx = end
        }
    }

    private fun renderCreations(animSec: Float) {
        val list = creations
        for ((index, creation) in list.withIndex()) {
            val cacheKey = "${creation.id}_${creation.voxels.size}"
            val (buf, vCount) = creationMeshCache.getOrPut(cacheKey) {
                buildCreationBuffer(creation)
            }
            if (vCount <= 0) continue

            val wx = creation.worldX.toFloat()
            val wz = creation.worldZ.toFloat()
            val wy = groundHeightAt(wx, wz) + 0.05f
            val anim = AnimStyle.fromKey(creation.animStyle)
            val phase = animSec + index * 1.13f

            Matrix.setIdentityM(modelMatrix, 0)
            var bobY = 0f
            var rotY = 0f
            var tiltZ = 0f
            var scale = 0.42f

            when (anim) {
                AnimStyle.BOB -> bobY = 0.16f * sin(phase * 2.1f) + 0.14f
                AnimStyle.SPIN -> rotY = (phase * 28f) % 360f
                AnimStyle.PULSE -> scale = 0.42f * (1f + 0.06f * sin(phase * 2.8f))
                AnimStyle.SWAY -> tiltZ = 3.5f * sin(phase * 1.7f)
                AnimStyle.NONE -> {}
            }

            Matrix.translateM(modelMatrix, 0, wx, wy + bobY, wz)
            if (rotY != 0f) Matrix.rotateM(modelMatrix, 0, rotY, 0f, 1f, 0f)
            if (tiltZ != 0f) Matrix.rotateM(modelMatrix, 0, tiltZ, 0f, 0f, 1f)
            Matrix.scaleM(modelMatrix, 0, scale, scale, scale)

            Matrix.multiplyMM(tempMvp, 0, vpMatrix, 0, modelMatrix, 0)
            drawVertexBuffer(buf, vCount, tempMvp, modelMatrix, 1.0f)

            // Selection ring under active creation
            if (creation.id == selectedCreationId) {
                renderRing(wx, wy + 0.06f, wz, 1.8f, 0.12f, 0.12f, 0.56f, 0.36f, 0.9f)
            }
        }
    }

    private fun renderExplorers(animSec: Float) {
        val list = ArrayList<IslandExplorer>(explorers.size + 1)
        for (e in explorers) {
            if (e.userId == currentUserId) {
                if (cameraMode != CameraMode.WALK) list.add(e)
            } else {
                list.add(e)
            }
        }
        val self = localAvatar
        if (self != null && cameraMode != CameraMode.WALK && list.none { it.userId == self.userId }) {
            list.add(self)
        }

        for ((idx, exp) in list.withIndex()) {
            val (sr, sg, sb) = parseHexColorRgb(exp.shirtColor)
            val (skr, skg, skb) = parseHexColorRgb(exp.skinColor)
            val (hr, hg, hb) = parseHexColorRgb(exp.hairColor)
            val hat = HatStyle.fromKey(exp.hatStyle)

            scratchBuffer.clear()
            var vCount = 0
            // Legs
            appendUniformBox(scratchBuffer, -0.16f, 0.35f, 0f, 0.24f, 0.7f, 0.26f, 0.20f, 0.26f, 0.38f); vCount += 36
            appendUniformBox(scratchBuffer, 0.16f, 0.35f, 0f, 0.24f, 0.7f, 0.26f, 0.20f, 0.26f, 0.38f); vCount += 36
            // Torso
            appendUniformBox(scratchBuffer, 0f, 1.05f, 0f, 0.56f, 0.72f, 0.30f, sr, sg, sb); vCount += 36
            // Arms
            appendUniformBox(scratchBuffer, -0.40f, 1.04f, 0f, 0.20f, 0.66f, 0.24f, sr * 0.92f, sg * 0.92f, sb * 0.92f); vCount += 36
            appendUniformBox(scratchBuffer, 0.40f, 1.04f, 0f, 0.20f, 0.66f, 0.24f, sr * 0.92f, sg * 0.92f, sb * 0.92f); vCount += 36
            // Head
            appendUniformBox(scratchBuffer, 0f, 1.66f, 0f, 0.50f, 0.50f, 0.50f, skr, skg, skb); vCount += 36
            // Hair cap
            appendUniformBox(scratchBuffer, 0f, 1.92f, 0f, 0.53f, 0.14f, 0.53f, hr, hg, hb); vCount += 36

            when (hat) {
                HatStyle.CAP -> {
                    appendUniformBox(scratchBuffer, 0f, 2.02f, 0f, 0.54f, 0.14f, 0.54f, 0.16f, 0.59f, 0.85f); vCount += 36
                    appendUniformBox(scratchBuffer, 0f, 1.96f, -0.34f, 0.52f, 0.06f, 0.22f, 0.13f, 0.48f, 0.72f); vCount += 36
                }
                HatStyle.CROWN -> {
                    appendUniformBox(scratchBuffer, 0f, 2.04f, 0f, 0.52f, 0.14f, 0.52f, 0.95f, 0.76f, 0.16f); vCount += 36
                    appendUniformBox(scratchBuffer, -0.18f, 2.16f, -0.18f, 0.12f, 0.12f, 0.12f, 1.0f, 0.86f, 0.25f); vCount += 36
                    appendUniformBox(scratchBuffer, 0.18f, 2.16f, -0.18f, 0.12f, 0.12f, 0.12f, 1.0f, 0.86f, 0.25f); vCount += 36
                }
                HatStyle.HEADPHONES -> {
                    appendUniformBox(scratchBuffer, 0f, 2.04f, 0f, 0.58f, 0.08f, 0.14f, 0.18f, 0.20f, 0.24f); vCount += 36
                    appendUniformBox(scratchBuffer, -0.30f, 1.70f, 0f, 0.10f, 0.28f, 0.28f, 0.92f, 0.31f, 0.26f); vCount += 36
                    appendUniformBox(scratchBuffer, 0.30f, 1.70f, 0f, 0.10f, 0.28f, 0.28f, 0.92f, 0.31f, 0.26f); vCount += 36
                }
                HatStyle.NONE -> {}
            }

            scratchBuffer.flip()
            val px = exp.posX.toFloat()
            val pz = exp.posZ.toFloat()
            val py = groundHeightAt(px, pz) + 0.05f * sin(animSec * 2.5f + idx)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, px, py, pz)
            Matrix.rotateM(modelMatrix, 0, exp.yaw.toFloat(), 0f, 1f, 0f)
            Matrix.multiplyMM(tempMvp, 0, vpMatrix, 0, modelMatrix, 0)
            drawVertexBuffer(scratchBuffer, vCount, tempMvp, modelMatrix, 1.0f)
        }
    }

    private fun renderSpotBeacon(animSec: Float) {
        val wy = groundHeightAt(spotX, spotZ) + 0.06f
        val pulse = 1.0f + 0.18f * sin(animSec * 4.5f)
        renderRing(spotX, wy, spotZ, 1.3f * pulse, 0.14f, 0.12f, 0.56f, 0.36f, 0.88f)
        // Floating diamond marker above spot
        scratchBuffer.clear()
        appendUniformBox(scratchBuffer, 0f, 0f, 0f, 0.45f, 0.45f, 0.45f, 0.16f, 0.72f, 0.43f)
        scratchBuffer.flip()
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, spotX, wy + 1.1f + 0.2f * sin(animSec * 3.2f), spotZ)
        Matrix.rotateM(modelMatrix, 0, (animSec * 90f) % 360f, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, 45f, 1f, 0f, 1f)
        Matrix.multiplyMM(tempMvp, 0, vpMatrix, 0, modelMatrix, 0)
        drawVertexBuffer(scratchBuffer, 36, tempMvp, modelMatrix, 0.92f)
    }

    private fun renderTargetHighlight(hit: RaycastBlockTarget) {
        val tx: Float
        val ty: Float
        val tz: Float
        val hitBlock = hit.hitBlockId?.let { id -> blocks.firstOrNull { it.id == id } }
        if (hitBlock != null) {
            tx = hitBlock.bx.toFloat()
            ty = hitBlock.by.toFloat() + 0.5f
            tz = hitBlock.bz.toFloat()
        } else {
            tx = hit.placeX.toFloat()
            ty = hit.placeY.toFloat() - 0.5f
            tz = hit.placeZ.toFloat()
        }
        scratchBuffer.clear()
        appendUniformBox(scratchBuffer, tx, ty, tz, 1.04f, 1.04f, 1.04f, 1f, 1f, 1f)
        scratchBuffer.flip()
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.multiplyMM(tempMvp, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glDepthMask(false)
        drawVertexBuffer(scratchBuffer, 36, tempMvp, modelMatrix, 0.24f)
        GLES20.glDepthMask(true)
    }

    private fun renderRing(x: Float, y: Float, z: Float, radius: Float, thickness: Float, r: Float, g: Float, b: Float, a: Float) {
        scratchBuffer.clear()
        appendUniformBox(scratchBuffer, 0f, 0f, -radius, radius * 2f, thickness, thickness, r, g, b)
        appendUniformBox(scratchBuffer, 0f, 0f, radius, radius * 2f, thickness, thickness, r, g, b)
        appendUniformBox(scratchBuffer, -radius, 0f, 0f, thickness, thickness, radius * 2f, r, g, b)
        appendUniformBox(scratchBuffer, radius, 0f, 0f, thickness, thickness, radius * 2f, r, g, b)
        scratchBuffer.flip()
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.multiplyMM(tempMvp, 0, vpMatrix, 0, modelMatrix, 0)
        drawVertexBuffer(scratchBuffer, 144, tempMvp, modelMatrix, a)
    }

    private fun computeWalkRaycast(): RaycastBlockTarget? {
        val eyeX: Float
        val eyeY: Float
        val eyeZ: Float
        val dirX: Float
        val dirY: Float
        val dirZ: Float

        synchronized(stateLock) {
            eyeX = walkX
            eyeY = walkY + 1.68f
            eyeZ = walkZ
            val yawRad = Math.toRadians(walkYaw.toDouble())
            val pitchRad = Math.toRadians(walkPitch.toDouble())
            dirX = (-sin(yawRad) * cos(pitchRad)).toFloat()
            dirY = sin(pitchRad).toFloat()
            dirZ = (-cos(yawRad) * cos(pitchRad)).toFloat()
        }

        val currentBlockMap = blockMap
        var prevX = eyeX.roundToInt()
        var prevY = floor(eyeY).toInt()
        var prevZ = eyeZ.roundToInt()

        var t = 0.35f
        while (t <= 6.5f) {
            val sx = eyeX + dirX * t
            val sy = eyeY + dirY * t
            val sz = eyeZ + dirZ * t
            val gx = sx.roundToInt()
            val gy = floor(sy).toInt()
            val gz = sz.roundToInt()

            val existing = currentBlockMap[Triple(gx, gy, gz)]
            if (existing != null) {
                return RaycastBlockTarget(
                    placeX = prevX.coerceIn(-120, 120),
                    placeY = prevY.coerceIn(0, 40),
                    placeZ = prevZ.coerceIn(-120, 120),
                    hitBlockId = existing.id,
                    hitOwnBlock = existing.userId == currentUserId
                )
            }

            val terrainTop = groundHeightAt(gx.toFloat(), gz.toFloat())
            if (sy <= terrainTop) {
                val placeY = (floor(terrainTop + 0.05f).toInt()).coerceIn(0, 40)
                return RaycastBlockTarget(
                    placeX = gx.coerceIn(-120, 120),
                    placeY = placeY,
                    placeZ = gz.coerceIn(-120, 120),
                    hitBlockId = null,
                    hitOwnBlock = false
                )
            }

            prevX = gx
            prevY = gy
            prevZ = gz
            t += 0.14f
        }
        return null
    }

    private fun buildCreationBuffer(creation: IslandCreation): Pair<FloatBuffer, Int> {
        val cells = creation.parsedVoxels()
        if (cells.isEmpty()) {
            val emptyBuf = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            return emptyBuf to 0
        }
        val floatsPerCube = 36 * 9
        val fb = ByteBuffer
            .allocateDirect(cells.size * floatsPerCube * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        for (c in cells) {
            val r = c.r
            val g = c.g
            val b = c.b
            appendBox(
                fb,
                c.dx.toFloat(),
                c.dy.toFloat() + 0.5f,
                c.dz.toFloat(),
                1f, 1f, 1f,
                min(1f, r * 1.06f), min(1f, g * 1.06f), min(1f, b * 1.06f),
                r * 0.94f, g * 0.94f, b * 0.94f,
                r * 0.78f, g * 0.78f, b * 0.78f
            )
        }
        fb.flip()
        return fb to (cells.size * 36)
    }

    private fun buildTerrainMesh() {
        val boxes = ArrayList<FloatArray>()
        // Sunlit turquoise ocean plane around the island
        boxes.add(floatArrayOf(0f, -0.55f, 0f, 160f, 0.4f, 160f, 0.25f, 0.73f, 0.89f, 0.20f, 0.65f, 0.82f, 0.16f, 0.55f, 0.72f))

        // Sandy shore rim
        for (x in -24..24 step 2) {
            for (z in -24..24 step 2) {
                val dist = sqrt((x * x + z * z).toFloat())
                if (dist in 21.5f..25.5f) {
                    boxes.add(floatArrayOf(x.toFloat(), -0.15f, z.toFloat(), 2.0f, 0.5f, 2.0f, 0.94f, 0.85f, 0.62f, 0.84f, 0.74f, 0.52f, 0.72f, 0.62f, 0.42f))
                }
            }
        }

        // Lush meadow grass tiles with gentle voxel terraces & wildflower accents
        for (x in -21..21) {
            for (z in -21..21) {
                val dist = sqrt((x * x + z * z).toFloat())
                if (dist > 22.2f) continue
                val h = groundHeightAt(x.toFloat(), z.toFloat())
                val checker = ((x + z) and 1) == 0
                val tint = if (checker) 1.0f else 0.94f
                val topR = (0.33f + 0.04f * h) * tint
                val topG = (0.74f + 0.03f * h) * tint
                val topB = (0.28f + 0.02f * h) * tint
                boxes.add(
                    floatArrayOf(
                        x.toFloat(), h - 0.5f, z.toFloat(),
                        1.0f, 1.0f + max(0f, h - 0.5f), 1.0f,
                        min(1f, topR), min(1f, topG), min(1f, topB),
                        0.48f * tint, 0.34f * tint, 0.22f * tint,
                        0.38f * tint, 0.26f * tint, 0.17f * tint
                    )
                )

                // Scatter tiny decorative sunlit wildflowers deterministically
                val hash = abs((x * 73856093) xor (z * 19349663)) % 29
                if (hash == 0 && dist > 3.5f && dist < 19f) {
                    val petal = when ((x + z) % 3) {
                        0 -> floatArrayOf(1.0f, 0.85f, 0.25f)
                        1 -> floatArrayOf(0.98f, 0.97f, 0.92f)
                        else -> floatArrayOf(0.95f, 0.48f, 0.58f)
                    }
                    boxes.add(
                        floatArrayOf(
                            x.toFloat(), h + 0.15f, z.toFloat(),
                            0.22f, 0.30f, 0.22f,
                            petal[0], petal[1], petal[2],
                            0.26f, 0.64f, 0.24f,
                            0.22f, 0.52f, 0.20f
                        )
                    )
                }
            }
        }

        // Starter central sunlit plaza ring at origin
        for (angleDeg in 0 until 360 step 45) {
            val rad = Math.toRadians(angleDeg.toDouble())
            val sx = (cos(rad) * 3.2).roundToInt().toFloat()
            val sz = (sin(rad) * 3.2).roundToInt().toFloat()
            val sy = groundHeightAt(sx, sz)
            boxes.add(
                floatArrayOf(
                    sx, sy + 0.08f, sz,
                    0.75f, 0.16f, 0.75f,
                    0.96f, 0.93f, 0.82f,
                    0.82f, 0.78f, 0.68f,
                    0.70f, 0.66f, 0.58f
                )
            )
        }

        val floatsPerBox = 36 * 9
        val buf = ByteBuffer
            .allocateDirect(boxes.size * floatsPerBox * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        for (b in boxes) {
            appendBox(
                buf, b[0], b[1], b[2], b[3], b[4], b[5],
                b[6], b[7], b[8], b[9], b[10], b[11], b[12], b[13], b[14]
            )
        }
        buf.flip()
        terrainBuffer = buf
        terrainVertexCount = boxes.size * 36
    }

    private fun drawVertexBuffer(
        buffer: FloatBuffer,
        vertexCount: Int,
        mvpMatrix: FloatArray,
        mMatrix: FloatArray,
        alpha: Float
    ) {
        val strideBytes = 9 * 4
        buffer.position(0)
        GLES20.glEnableVertexAttribArray(aPosLoc)
        GLES20.glVertexAttribPointer(aPosLoc, 3, GLES20.GL_FLOAT, false, strideBytes, buffer)

        buffer.position(3)
        GLES20.glEnableVertexAttribArray(aNormalLoc)
        GLES20.glVertexAttribPointer(aNormalLoc, 3, GLES20.GL_FLOAT, false, strideBytes, buffer)

        buffer.position(6)
        GLES20.glEnableVertexAttribArray(aColorLoc)
        GLES20.glVertexAttribPointer(aColorLoc, 3, GLES20.GL_FLOAT, false, strideBytes, buffer)

        GLES20.glUniformMatrix4fv(uMvpLoc, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uModelLoc, 1, false, mMatrix, 0)
        GLES20.glUniform1f(uAlphaLoc, alpha)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount)

        GLES20.glDisableVertexAttribArray(aPosLoc)
        GLES20.glDisableVertexAttribArray(aNormalLoc)
        GLES20.glDisableVertexAttribArray(aColorLoc)
    }

    private fun appendUniformBox(
        buf: FloatBuffer,
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float
    ) {
        appendBox(
            buf, cx, cy, cz, sx, sy, sz,
            min(1f, r * 1.05f), min(1f, g * 1.05f), min(1f, b * 1.05f),
            r * 0.94f, g * 0.94f, b * 0.94f,
            r * 0.78f, g * 0.78f, b * 0.78f
        )
    }

    private fun appendBox(
        buf: FloatBuffer,
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        tr: Float, tg: Float, tb: Float,
        sr: Float, sg: Float, sb: Float,
        br: Float, bg: Float, bb: Float
    ) {
        val hx = sx * 0.5f
        val hy = sy * 0.5f
        val hz = sz * 0.5f
        val x0 = cx - hx; val x1 = cx + hx
        val y0 = cy - hy; val y1 = cy + hy
        val z0 = cz - hz; val z1 = cz + hz

        // Top (+Y)
        putTri(buf, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0f, 1f, 0f, tr, tg, tb)
        putTri(buf, x0, y1, z1, x1, y1, z0, x0, y1, z0, 0f, 1f, 0f, tr, tg, tb)
        // Bottom (-Y)
        putTri(buf, x0, y0, z0, x1, y0, z0, x1, y0, z1, 0f, -1f, 0f, br, bg, bb)
        putTri(buf, x0, y0, z0, x1, y0, z1, x0, y0, z1, 0f, -1f, 0f, br, bg, bb)
        // Front (+Z)
        putTri(buf, x0, y0, z1, x1, y0, z1, x1, y1, z1, 0f, 0f, 1f, sr, sg, sb)
        putTri(buf, x0, y0, z1, x1, y1, z1, x0, y1, z1, 0f, 0f, 1f, sr, sg, sb)
        // Back (-Z)
        putTri(buf, x1, y0, z0, x0, y0, z0, x0, y1, z0, 0f, 0f, -1f, sr, sg, sb)
        putTri(buf, x1, y0, z0, x0, y1, z0, x1, y1, z0, 0f, 0f, -1f, sr, sg, sb)
        // Right (+X)
        putTri(buf, x1, y0, z1, x1, y0, z0, x1, y1, z0, 1f, 0f, 0f, sr, sg, sb)
        putTri(buf, x1, y0, z1, x1, y1, z0, x1, y1, z1, 1f, 0f, 0f, sr, sg, sb)
        // Left (-X)
        putTri(buf, x0, y0, z0, x0, y0, z1, x0, y1, z1, -1f, 0f, 0f, sr, sg, sb)
        putTri(buf, x0, y0, z0, x0, y1, z1, x0, y1, z0, -1f, 0f, 0f, sr, sg, sb)
    }

    private fun putTri(
        buf: FloatBuffer,
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        cx: Float, cy: Float, cz: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float
    ) {
        buf.put(ax).put(ay).put(az).put(nx).put(ny).put(nz).put(r).put(g).put(b)
        buf.put(bx).put(by).put(bz).put(nx).put(ny).put(nz).put(r).put(g).put(b)
        buf.put(cx).put(cy).put(cz).put(nx).put(ny).put(nz).put(r).put(g).put(b)
    }

    private fun createProgram(vsSource: String, fsSource: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vsSource)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fsSource)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        return shader
    }

    companion object {
        fun groundHeightAt(x: Float, z: Float): Float {
            val dist = sqrt(x * x + z * z)
            if (dist < 4.8f) return 0.5f
            if (dist > 22.0f) return 0.0f
            val hill = 0.5f * (sin(x * 0.22f) * cos(z * 0.22f) + 0.35f * sin((x + z) * 0.14f))
            return if (hill > 0.35f) 1.0f else 0.5f
        }

        private const val VERTEX_SHADER = """
            uniform mat4 uMvpMatrix;
            uniform mat4 uModelMatrix;
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            attribute vec3 aColor;
            varying vec3 vColor;
            varying vec3 vWorldNormal;
            varying float vDepth;
            void main() {
                vec4 clipPos = uMvpMatrix * vec4(aPosition, 1.0);
                gl_Position = clipPos;
                vColor = aColor;
                vWorldNormal = normalize((uModelMatrix * vec4(aNormal, 0.0)).xyz);
                vDepth = clipPos.w;
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform float uAlpha;
            varying vec3 vColor;
            varying vec3 vWorldNormal;
            varying float vDepth;
            void main() {
                vec3 sunDir = normalize(vec3(0.52, 0.84, 0.40));
                float diff = max(dot(normalize(vWorldNormal), sunDir), 0.0);
                float hemi = 0.55 + 0.45 * vWorldNormal.y;
                vec3 lit = vColor * (0.48 * hemi + 0.62 * diff);
                float fog = clamp((vDepth - 48.0) / 88.0, 0.0, 0.65);
                vec3 sky = vec3(0.75, 0.91, 0.99);
                vec3 finalRgb = mix(lit, sky, fog);
                gl_FragColor = vec4(finalRgb, uAlpha);
            }
        """
    }
}
