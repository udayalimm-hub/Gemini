package com.example.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AnimStyle
import com.example.model.CameraMode
import com.example.model.IslandCreation
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.MeadowEmerald
import com.example.ui.theme.PineInk
import com.example.ui.theme.PineMuted
import com.example.ui.theme.SkyAzure

@Composable
fun TopIslandToolbar(
    cameraMode: CameraMode,
    compassYaw: Float,
    shirtColorHex: String,
    onlineCount: Int,
    onSelectMode: (CameraMode) -> Unit,
    onRecentre: () -> Unit,
    onOpenCharacter: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Mode switcher pill: Pan | Orbit | Walk
        Surface(
            color = Color.White.copy(alpha = 0.94f),
            shape = RoundedCornerShape(999.dp),
            shadowElevation = 4.dp
        ) {
            Row(
                modifier = Modifier.padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ModeChip(
                    icon = Icons.Rounded.OpenWith,
                    label = stringResource(R.string.cam_pan),
                    selected = cameraMode == CameraMode.PAN,
                    onClick = { onSelectMode(CameraMode.PAN) },
                    modifier = Modifier.testTag("cam_pan_btn")
                )
                ModeChip(
                    icon = Icons.Rounded.Autorenew,
                    label = stringResource(R.string.cam_orbit),
                    selected = cameraMode == CameraMode.ORBIT,
                    onClick = { onSelectMode(CameraMode.ORBIT) },
                    modifier = Modifier.testTag("cam_orbit_btn")
                )
                ModeChip(
                    icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                    label = stringResource(R.string.cam_walk),
                    selected = cameraMode == CameraMode.WALK,
                    onClick = { onSelectMode(CameraMode.WALK) },
                    modifier = Modifier.testTag("cam_walk_btn")
                )
            }
        }

        // Recentre with compass needle
        Surface(
            color = Color.White.copy(alpha = 0.94f),
            shape = RoundedCornerShape(999.dp),
            shadowElevation = 4.dp,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(999.dp))
                .clickable(onClick = onRecentre)
                .testTag("recenter_btn")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CompassNeedle(
                    yawDegrees = compassYaw,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.cam_recentre),
                    style = MaterialTheme.typography.labelLarge,
                    color = PineInk
                )
            }
        }

        // Character customizer button
        val swatchColor = runCatching {
            Color(android.graphics.Color.parseColor(shirtColorHex))
        }.getOrDefault(MeadowEmerald)

        Surface(
            color = Color.White.copy(alpha = 0.94f),
            shape = RoundedCornerShape(999.dp),
            shadowElevation = 4.dp,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(999.dp))
                .clickable(onClick = onOpenCharacter)
                .testTag("avatar_btn")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = stringResource(R.string.cam_character),
                    tint = PineInk,
                    modifier = Modifier.size(18.dp)
                )
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .border(1.dp, Color.Black.copy(alpha = 0.18f), CircleShape)
                )
                Text(
                    text = stringResource(R.string.cam_character),
                    style = MaterialTheme.typography.labelLarge,
                    color = PineInk
                )
            }
        }

        // Online explorers pill
        Surface(
            color = Color.White.copy(alpha = 0.94f),
            shape = RoundedCornerShape(999.dp),
            shadowElevation = 4.dp,
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(LiveGreen)
                )
                Text(
                    text = "${onlineCount.coerceAtLeast(1)} online",
                    style = MaterialTheme.typography.labelLarge,
                    color = PineInk
                )
            }
        }
    }
}

@Composable
private fun ModeChip(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) MeadowEmerald else Color.Transparent,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) Color.White else PineInk,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) Color.White else PineInk
            )
        }
    }
}

@Composable
private fun CompassNeedle(yawDegrees: Float, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.rotate(-yawDegrees)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.45f
        drawCircle(
            color = PineInk.copy(alpha = 0.16f),
            radius = r,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6.dp.toPx())
        )
        drawPath(
            Path().apply {
                moveTo(cx, cy - r * 0.85f)
                lineTo(cx + r * 0.30f, cy)
                lineTo(cx - r * 0.30f, cy)
                close()
            },
            color = CoralAlert
        )
        drawPath(
            Path().apply {
                moveTo(cx, cy + r * 0.85f)
                lineTo(cx + r * 0.30f, cy)
                lineTo(cx - r * 0.30f, cy)
                close()
            },
            color = PineInk.copy(alpha = 0.5f)
        )
    }
}

@Composable
fun CreationInspectionCard(
    creation: IslandCreation,
    isOwner: Boolean,
    onFlyTo: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White.copy(alpha = 0.96f),
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 6.dp,
        modifier = modifier
            .widthIn(max = 360.dp)
            .padding(horizontal = 16.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = creation.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = PineInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "by ${creation.creatorName} · ${AnimStyle.fromKey(creation.animStyle).label}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PineMuted
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close inspection card"
                    )
                }
            }

            if (creation.statusText.isNotBlank()) {
                Text(
                    text = creation.statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SkyAzure
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onFlyTo,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 42.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Fly here")
                }

                if (isOwner) {
                    OutlinedButton(
                        onClick = onDelete,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 42.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete creation",
                            tint = CoralAlert,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Remove", color = CoralAlert)
                    }
                }
            }
        }
    }
}

@Composable
fun BottomExploreAndBuildDock(
    builderPhase: BuilderPhase,
    promptText: String,
    selectedPhoto: Bitmap?,
    formError: String?,
    readyCreationTitle: String?,
    hasOwnCreation: Boolean,
    onAddClick: () -> Unit,
    onCancelPickSpot: () -> Unit,
    onMoveSpot: () -> Unit,
    onCloseBuilder: () -> Unit,
    onPickPhoto: () -> Unit,
    onClearPhoto: () -> Unit,
    onPromptChange: (String) -> Unit,
    onBuildClick: () -> Unit,
    onFlyToReady: () -> Unit,
    onLocateMine: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when (builderPhase) {
            BuilderPhase.COLLAPSED -> {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasOwnCreation) {
                        Surface(
                            color = Color.White.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(999.dp),
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onLocateMine)
                                .testTag("locate_mine_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(LiveGreen)
                                )
                                Text(
                                    text = stringResource(R.string.locate_yours),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = PineInk
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onAddClick,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MeadowEmerald),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 5.dp),
                        modifier = Modifier
                            .heightIn(min = 50.dp)
                            .testTag("add_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Add creation",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }

            BuilderPhase.PICKING_SPOT -> {
                Surface(
                    color = PineInk,
                    shape = RoundedCornerShape(999.dp),
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier.padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MyLocation,
                            contentDescription = null,
                            tint = Color(0xFF66E29B),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.pick_spot_hint),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                        IconButton(onClick = onCancelPickSpot) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cancel spot selection",
                                tint = Color.White
                            )
                        }
                    }
                }
            }

            BuilderPhase.COMPOSING -> {
                Surface(
                    color = Color.White.copy(alpha = 0.97f),
                    shape = RoundedCornerShape(24.dp),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = Color(0xFFE7F5ED),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable(onClick = onMoveSpot)
                            ) {
                                Text(
                                    text = stringResource(R.string.move_spot),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MeadowEmerald,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }

                            IconButton(onClick = onCloseBuilder) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close builder"
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            // Photo Picker Tile
                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFFF1F6F3))
                                    .border(1.dp, MeadowEmerald.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                                    .clickable(onClick = onPickPhoto)
                                    .testTag("photo_picker_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selectedPhoto != null) {
                                    Image(
                                        bitmap = selectedPhoto.asImageBitmap(),
                                        contentDescription = "Selected photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.65f))
                                            .clickable(onClick = onClearPhoto),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove photo",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                } else {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AddPhotoAlternate,
                                            contentDescription = stringResource(R.string.photo_label),
                                            tint = MeadowEmerald,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.photo_label),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = PineMuted
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = promptText,
                                onValueChange = onPromptChange,
                                placeholder = { Text(stringResource(R.string.prompt_placeholder)) },
                                maxLines = 3,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("prompt_input")
                            )
                        }

                        if (!formError.isNullOrBlank()) {
                            Text(
                                text = formError,
                                color = CoralAlert,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }

                        Button(
                            onClick = onBuildClick,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MeadowEmerald),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("sculpt_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.build_action))
                        }
                    }
                }
            }

            BuilderPhase.BUILDING -> {
                Surface(
                    color = Color.White.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(999.dp),
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = MeadowEmerald
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.building_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = PineInk
                            )
                            Text(
                                text = stringResource(R.string.building_sub),
                                style = MaterialTheme.typography.bodyMedium,
                                color = PineMuted
                            )
                        }
                    }
                }
            }

            BuilderPhase.READY -> {
                Surface(
                    color = MeadowEmerald,
                    shape = RoundedCornerShape(999.dp),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onFlyToReady)
                        .testTag("ready_goto_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF9DF7C3))
                        )
                        Text(
                            text = if (!readyCreationTitle.isNullOrBlank()) {
                                "Ready · Fly to $readyCreationTitle"
                            } else {
                                stringResource(R.string.ready_goto)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WorldToastBanner(
    message: String?,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Surface(
            color = PineInk.copy(alpha = 0.90f),
            shape = RoundedCornerShape(999.dp),
            shadowElevation = 4.dp
        ) {
            Text(
                text = message.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}
