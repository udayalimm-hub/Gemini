package com.example.render

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.CameraMode
import com.example.model.IslandBlock
import com.example.model.IslandCreation
import com.example.model.IslandExplorer
import kotlin.math.abs

class VoxelWorldGLSurfaceView(
    context: Context,
    val renderer: VoxelWorldRenderer
) : GLSurfaceView(context) {

    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private var isMultiTouch = false

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                renderer.handlePinch(detector.scaleFactor)
                return true
            }
        }
    )

    init {
        setEGLContextClientVersion(2)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
                downX = event.x
                downY = event.y
                downTime = System.currentTimeMillis()
                isMultiTouch = false
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                isMultiTouch = true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isMultiTouch && event.pointerCount == 1 && !scaleDetector.isInProgress) {
                    val dx = event.x - lastX
                    val dy = event.y - lastY
                    renderer.handleDrag(dx, dy)
                    lastX = event.x
                    lastY = event.y
                }
            }
            MotionEvent.ACTION_UP -> {
                val moved = abs(event.x - downX) + abs(event.y - downY)
                val duration = System.currentTimeMillis() - downTime
                if (!isMultiTouch && moved < 24f && duration < 300L) {
                    renderer.handleTap(event.x, event.y)
                }
            }
        }
        return true
    }
}

@Composable
fun VoxelWorldCanvas(
    modifier: Modifier = Modifier,
    renderer: VoxelWorldRenderer,
    cameraMode: CameraMode,
    isPickingSpot: Boolean,
    spotX: Float,
    spotZ: Float,
    selectedCreationId: String?,
    currentUserId: String,
    creations: List<IslandCreation>,
    blocks: List<IslandBlock>,
    explorers: List<IslandExplorer>,
    localAvatar: IslandExplorer?
) {
    val context = LocalContext.current
    val glView = remember {
        VoxelWorldGLSurfaceView(context, renderer)
    }

    LaunchedEffect(cameraMode) {
        renderer.onModeChanged(cameraMode)
    }
    LaunchedEffect(isPickingSpot, spotX, spotZ, selectedCreationId, currentUserId) {
        renderer.isPickingSpot = isPickingSpot
        renderer.spotX = spotX
        renderer.spotZ = spotZ
        renderer.selectedCreationId = selectedCreationId
        renderer.currentUserId = currentUserId
    }
    LaunchedEffect(creations, blocks, explorers, localAvatar) {
        renderer.updateWorldData(creations, blocks, explorers, localAvatar)
    }

    DisposableEffect(glView) {
        glView.onResume()
        onDispose {
            glView.onPause()
        }
    }

    AndroidView(
        factory = { glView },
        modifier = modifier
    )
}
