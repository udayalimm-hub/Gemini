package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BlockType
import com.example.ui.theme.MeadowEmerald
import com.example.ui.theme.PineInk
import com.example.ui.theme.SilkscreenFontFamily
import kotlin.math.hypot

@Composable
fun WalkControlsOverlay(
    selectedSlot: Int,
    sfxEnabled: Boolean,
    canBreakTarget: Boolean,
    onJoystickMove: (strafe: Float, forward: Float) -> Unit,
    onSelectSlot: (Int) -> Unit,
    onPlaceBlock: () -> Unit,
    onBreakBlock: () -> Unit,
    onToggleSfx: () -> Unit,
    onExitWalk: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Center Crosshair
        Canvas(
            modifier = Modifier
                .align(Alignment.Center)
                .size(22.dp)
        ) {
            val midX = size.width / 2f
            val midY = size.height / 2f
            val arm = 8.dp.toPx()
            drawLine(
                color = Color.White.copy(alpha = 0.92f),
                start = Offset(midX - arm, midY),
                end = Offset(midX + arm, midY),
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color.White.copy(alpha = 0.92f),
                start = Offset(midX, midY - arm),
                end = Offset(midX, midY + arm),
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Bottom Walk HUD: Joystick (left) + Hotbar & Actions (center/right)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                WalkJoystick(
                    onVectorChanged = onJoystickMove,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                )

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WalkActionChip(
                        icon = Icons.AutoMirrored.Rounded.ExitToApp,
                        label = stringResource(R.string.exit_walk),
                        containerColor = Color.White.copy(alpha = 0.94f),
                        contentColor = PineInk,
                        onClick = onExitWalk,
                        modifier = Modifier.testTag("exit_walk_btn")
                    )
                    WalkActionChip(
                        icon = if (sfxEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        label = stringResource(if (sfxEnabled) R.string.sfx_on else R.string.sfx_off),
                        containerColor = Color.White.copy(alpha = 0.94f),
                        contentColor = PineInk,
                        onClick = onToggleSfx,
                        modifier = Modifier.testTag("mc_mute_btn")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WalkActionChip(
                            icon = Icons.Rounded.DeleteOutline,
                            label = stringResource(R.string.break_block),
                            containerColor = if (canBreakTarget) Color(0xFFFFEFEA) else Color.White.copy(alpha = 0.85f),
                            contentColor = if (canBreakTarget) Color(0xFFC23B2B) else PineInk,
                            onClick = onBreakBlock,
                            modifier = Modifier.testTag("mc_break_btn")
                        )
                        WalkActionChip(
                            icon = Icons.Rounded.AddBox,
                            label = stringResource(R.string.place_block),
                            containerColor = MeadowEmerald,
                            contentColor = Color.White,
                            onClick = onPlaceBlock,
                            modifier = Modifier.testTag("mc_place_btn")
                        )
                    }
                }
            }

            // Held Block Label
            val heldBlock = BlockType.entries.getOrElse(selectedSlot) { BlockType.GRASS }
            Surface(
                color = Color(0xCC16221B),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = heldBlock.displayName,
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                )
            }

            // 9-Slot Voxel Hotbar
            Surface(
                color = Color(0xE81B2620),
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BlockType.entries.forEachIndexed { idx, blockType ->
                        val isActive = idx == selectedSlot
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isActive) Color(0x45FFFFFF) else Color(0x1EFFFFFF)
                                )
                                .border(
                                    width = if (isActive) 2.dp else 1.dp,
                                    color = if (isActive) Color(0xFFFFE14D) else Color.White.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { onSelectSlot(idx) }
                                .testTag("hotbar_slot_$idx"),
                            contentAlignment = Alignment.Center
                        ) {
                            IsometricBlockIcon(
                                blockType = blockType,
                                modifier = Modifier.size(30.dp)
                            )
                            Text(
                                text = "${idx + 1}",
                                fontFamily = SilkscreenFontFamily,
                                fontSize = 9.sp,
                                color = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(start = 4.dp, top = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WalkActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        shadowElevation = 3.dp,
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor
            )
        }
    }
}

@Composable
private fun WalkJoystick(
    onVectorChanged: (strafe: Float, forward: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val maxRadiusPx = with(LocalDensity.current) { 42.dp.toPx() }
    var knobOffset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .size(124.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.28f))
            .border(1.5.dp, Color.White.copy(alpha = 0.55f), CircleShape)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = {
                        knobOffset = Offset.Zero
                        onVectorChanged(0f, 0f)
                    },
                    onDragCancel = {
                        knobOffset = Offset.Zero
                        onVectorChanged(0f, 0f)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val raw = knobOffset + dragAmount
                        val dist = hypot(raw.x, raw.y)
                        val clamped = if (dist > maxRadiusPx) {
                            Offset(raw.x / dist * maxRadiusPx, raw.y / dist * maxRadiusPx)
                        } else {
                            raw
                        }
                        knobOffset = clamped
                        onVectorChanged(
                            (clamped.x / maxRadiusPx).coerceIn(-1f, 1f),
                            (-clamped.y / maxRadiusPx).coerceIn(-1f, 1f)
                        )
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val chev = 42.dp.toPx()
            val arm = 6.dp.toPx()
            val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val chevColor = PineInk.copy(alpha = 0.45f)

            // Up chevron
            drawPath(Path().apply {
                moveTo(c.x - arm, c.y - chev + arm)
                lineTo(c.x, c.y - chev)
                lineTo(c.x + arm, c.y - chev + arm)
            }, chevColor, style = stroke)
            // Down chevron
            drawPath(Path().apply {
                moveTo(c.x - arm, c.y + chev - arm)
                lineTo(c.x, c.y + chev)
                lineTo(c.x + arm, c.y + chev - arm)
            }, chevColor, style = stroke)
            // Left chevron
            drawPath(Path().apply {
                moveTo(c.x - chev + arm, c.y - arm)
                lineTo(c.x - chev, c.y)
                lineTo(c.x - chev + arm, c.y + arm)
            }, chevColor, style = stroke)
            // Right chevron
            drawPath(Path().apply {
                moveTo(c.x + chev - arm, c.y - arm)
                lineTo(c.x + chev, c.y)
                lineTo(c.x + chev - arm, c.y + arm)
            }, chevColor, style = stroke)

            val knobCenter = c + knobOffset
            drawCircle(
                color = Color.Black.copy(alpha = 0.18f),
                radius = 22.dp.toPx(),
                center = knobCenter + Offset(0f, 2.dp.toPx())
            )
            drawCircle(
                color = Color.White,
                radius = 21.dp.toPx(),
                center = knobCenter
            )
            drawCircle(
                color = MeadowEmerald.copy(alpha = 0.25f),
                radius = 8.dp.toPx(),
                center = knobCenter
            )
        }
    }
}

@Composable
fun IsometricBlockIcon(
    blockType: BlockType,
    modifier: Modifier = Modifier
) {
    val top = Color(android.graphics.Color.parseColor(blockType.topHex))
    val side = Color(android.graphics.Color.parseColor(blockType.sideHex))
    val darkSide = Color(android.graphics.Color.parseColor(blockType.bottomHex))

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val r = w * 0.42f

        val topPath = Path().apply {
            moveTo(cx, cy - r * 0.95f)
            lineTo(cx + r, cy - r * 0.45f)
            lineTo(cx, cy + r * 0.05f)
            lineTo(cx - r, cy - r * 0.45f)
            close()
        }
        val leftPath = Path().apply {
            moveTo(cx - r, cy - r * 0.45f)
            lineTo(cx, cy + r * 0.05f)
            lineTo(cx, cy + r * 0.95f)
            lineTo(cx - r, cy + r * 0.45f)
            close()
        }
        val rightPath = Path().apply {
            moveTo(cx + r, cy - r * 0.45f)
            lineTo(cx, cy + r * 0.05f)
            lineTo(cx, cy + r * 0.95f)
            lineTo(cx + r, cy + r * 0.45f)
            close()
        }

        drawPath(topPath, top)
        drawPath(leftPath, side)
        drawPath(rightPath, darkSide)
    }
}
