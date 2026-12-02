package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.model.HatStyle
import com.example.model.IslandExplorer
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.MeadowEmerald
import com.example.ui.theme.PineInk

private val SHIRT_PALETTE = listOf("#1E8E5A", "#2A97D8", "#E89D24", "#D94E43", "#7B52AB", "#283630")
private val SKIN_PALETTE = listOf("#F9D9B8", "#F1C27D", "#C68642", "#8D5524", "#5C3820")
private val HAIR_PALETTE = listOf("#261F1E", "#5A3B28", "#C78E45", "#D94E43", "#2A97D8", "#EAEAE6")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CharacterDialog(
    initialAvatar: IslandExplorer,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, HatStyle) -> Unit,
    onSignOut: () -> Unit
) {
    var name by remember { mutableStateOf(initialAvatar.displayName) }
    var shirt by remember { mutableStateOf(initialAvatar.shirtColor) }
    var skin by remember { mutableStateOf(initialAvatar.skinColor) }
    var hair by remember { mutableStateOf(initialAvatar.hairColor) }
    var hat by remember { mutableStateOf(HatStyle.fromKey(initialAvatar.hatStyle)) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.character_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = PineInk
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close character customizer"
                        )
                    }
                }

                // Live 2D Voxel Avatar Preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFFE7F5ED)),
                    contentAlignment = Alignment.Center
                ) {
                    VoxelAvatarPreview(
                        shirtHex = shirt,
                        skinHex = skin,
                        hairHex = hair,
                        hatStyle = hat,
                        modifier = Modifier.size(92.dp)
                    )
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(30) },
                    label = { Text(stringResource(R.string.nickname_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("character_name_input")
                )

                ColorSwatchRow("Shirt Color", SHIRT_PALETTE, shirt) { shirt = it }
                ColorSwatchRow("Skin Tone", SKIN_PALETTE, skin) { skin = it }
                ColorSwatchRow("Hair Color", HAIR_PALETTE, hair) { hair = it }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Hat Style",
                        style = MaterialTheme.typography.labelLarge,
                        color = PineInk
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        HatStyle.entries.forEach { style ->
                            FilterChip(
                                selected = hat == style,
                                onClick = { hat = style },
                                label = { Text(style.label) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = { onSave(name, shirt, skin, hair, hat) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MeadowEmerald),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("save_character_button")
                ) {
                    Text(stringResource(R.string.save_character))
                }

                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        tint = CoralAlert,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.sign_out),
                        color = CoralAlert
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorSwatchRow(
    label: String,
    colors: List<String>,
    selectedHex: String,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = PineInk)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            colors.forEach { hex ->
                val color = Color(android.graphics.Color.parseColor(hex))
                val isSelected = hex.equals(selectedHex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(color)
                        .then(
                            if (isSelected) Modifier.border(3.dp, PineInk, CircleShape)
                            else Modifier.border(1.dp, Color.Black.copy(alpha = 0.15f), CircleShape)
                        )
                        .clickable { onSelect(hex) }
                )
            }
        }
    }
}

@Composable
private fun VoxelAvatarPreview(
    shirtHex: String,
    skinHex: String,
    hairHex: String,
    hatStyle: HatStyle,
    modifier: Modifier = Modifier
) {
    val shirt = Color(android.graphics.Color.parseColor(shirtHex))
    val skin = Color(android.graphics.Color.parseColor(skinHex))
    val hair = Color(android.graphics.Color.parseColor(hairHex))
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Hat / Hair
        when (hatStyle) {
            HatStyle.CAP -> {
                drawRect(Color(0xFF2A97D8), Offset(w * 0.30f, h * 0.08f), Size(w * 0.40f, h * 0.11f))
                drawRect(Color(0xFF1F74A8), Offset(w * 0.25f, h * 0.16f), Size(w * 0.45f, h * 0.05f))
            }
            HatStyle.CROWN -> {
                drawRect(Color(0xFFF3C328), Offset(w * 0.31f, h * 0.08f), Size(w * 0.38f, h * 0.11f))
                drawRect(Color(0xFFFFD84D), Offset(w * 0.32f, h * 0.03f), Size(w * 0.09f, h * 0.06f))
                drawRect(Color(0xFFFFD84D), Offset(w * 0.59f, h * 0.03f), Size(w * 0.09f, h * 0.06f))
            }
            HatStyle.HEADPHONES -> {
                drawRect(Color(0xFF2D3138), Offset(w * 0.26f, h * 0.10f), Size(w * 0.48f, h * 0.06f))
                drawRect(Color(0xFFE84F42), Offset(w * 0.22f, h * 0.24f), Size(w * 0.08f, h * 0.14f))
                drawRect(Color(0xFFE84F42), Offset(w * 0.70f, h * 0.24f), Size(w * 0.08f, h * 0.14f))
            }
            HatStyle.NONE -> {}
        }
        // Hair strip
        drawRect(hair, Offset(w * 0.31f, h * 0.17f), Size(w * 0.38f, h * 0.09f))
        // Head
        drawRect(skin, Offset(w * 0.31f, h * 0.24f), Size(w * 0.38f, h * 0.24f))
        // Eyes
        drawRect(PineInk, Offset(w * 0.39f, h * 0.34f), Size(w * 0.05f, h * 0.05f))
        drawRect(PineInk, Offset(w * 0.56f, h * 0.34f), Size(w * 0.05f, h * 0.05f))
        // Shirt torso & arms
        drawRect(shirt, Offset(w * 0.28f, h * 0.49f), Size(w * 0.44f, h * 0.26f))
        drawRect(shirt.copy(alpha = 0.88f), Offset(w * 0.16f, h * 0.49f), Size(w * 0.10f, h * 0.24f))
        drawRect(shirt.copy(alpha = 0.88f), Offset(w * 0.74f, h * 0.49f), Size(w * 0.10f, h * 0.24f))
        // Legs
        drawRect(Color(0xFF33415C), Offset(w * 0.30f, h * 0.76f), Size(w * 0.17f, h * 0.20f))
        drawRect(Color(0xFF33415C), Offset(w * 0.53f, h * 0.76f), Size(w * 0.17f, h * 0.20f))
    }
}
