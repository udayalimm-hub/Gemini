package com.example.model

import android.graphics.Color
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class CameraMode {
    PAN,
    ORBIT,
    WALK
}

enum class BlockType(
    val displayName: String,
    val topHex: String,
    val sideHex: String,
    val bottomHex: String,
    val isTranslucent: Boolean = false,
    val isEmissive: Boolean = false
) {
    GRASS("Grass Block", "#58B947", "#7D5838", "#6B4B2E"),
    DIRT("Dirt", "#8B5E3C", "#7A5233", "#644329"),
    COBBLESTONE("Cobblestone", "#8E9499", "#787E84", "#656A70"),
    OAK_PLANKS("Oak Planks", "#C6975C", "#B6864C", "#A1733E"),
    OAK_LOG("Oak Log", "#C59862", "#6A4B2F", "#C59862"),
    BRICKS("Bricks", "#B65241", "#A34535", "#8B392B"),
    GLASS("Glass", "#B7EAFA", "#9EDDF5", "#8ED0EC", isTranslucent = true),
    GOLD_BLOCK("Gold Block", "#FFE14D", "#F0BE24", "#D19D14"),
    GLOWSTONE("Glowstone", "#FFF1A8", "#FFD564", "#E6AC32", isEmissive = true);

    companion object {
        fun fromRaw(raw: String?): BlockType =
            entries.firstOrNull { it.name == raw } ?: GRASS
    }
}

enum class HatStyle(val key: String, val label: String) {
    NONE("none", "None"),
    CAP("cap", "Sun Cap"),
    CROWN("crown", "Gold Crown"),
    HEADPHONES("headphones", "Headset");

    companion object {
        fun fromKey(raw: String?): HatStyle =
            entries.firstOrNull { it.key == raw } ?: NONE
    }
}

enum class AnimStyle(val key: String, val label: String) {
    BOB("bob", "Floating"),
    SPIN("spin", "Spinning"),
    PULSE("pulse", "Pulsing"),
    SWAY("sway", "Swaying"),
    NONE("none", "Still");

    companion object {
        fun fromKey(raw: String?): AnimStyle =
            entries.firstOrNull { it.key == raw } ?: BOB
    }
}

data class VoxelCell(
    val dx: Int,
    val dy: Int,
    val dz: Int,
    val r: Float,
    val g: Float,
    val b: Float
) {
    fun encode(): String {
        val ri = (r * 255f).toInt().coerceIn(0, 255)
        val gi = (g * 255f).toInt().coerceIn(0, 255)
        val bi = (b * 255f).toInt().coerceIn(0, 255)
        val hex = String.format("#%02X%02X%02X", ri, gi, bi)
        return "$dx,$dy,$dz,$hex"
    }

    companion object {
        fun decode(raw: String): VoxelCell? {
            val parts = raw.split(',')
            if (parts.size != 4) return null
            val dx = parts[0].toIntOrNull() ?: return null
            val dy = parts[1].toIntOrNull() ?: return null
            val dz = parts[2].toIntOrNull() ?: return null
            val colorInt = runCatching { Color.parseColor(parts[3].trim()) }.getOrNull() ?: return null
            return VoxelCell(
                dx = dx.coerceIn(-12, 12),
                dy = dy.coerceIn(0, 24),
                dz = dz.coerceIn(-12, 12),
                r = Color.red(colorInt) / 255f,
                g = Color.green(colorInt) / 255f,
                b = Color.blue(colorInt) / 255f
            )
        }

        fun fromHex(dx: Int, dy: Int, dz: Int, hex: String): VoxelCell {
            val normalized = if (hex.startsWith("#")) hex else "#$hex"
            val colorInt = runCatching { Color.parseColor(normalized) }.getOrElse { Color.rgb(120, 200, 140) }
            return VoxelCell(
                dx = dx.coerceIn(-12, 12),
                dy = dy.coerceIn(0, 24),
                dz = dz.coerceIn(-12, 12),
                r = Color.red(colorInt) / 255f,
                g = Color.green(colorInt) / 255f,
                b = Color.blue(colorInt) / 255f
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Explorer",
    val shirtColor: String = "#1E8E5A",
    val skinColor: String = "#F1C27D",
    val hairColor: String = "#3B2F2F",
    val hatStyle: String = "cap",
    val sfxEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IslandCreation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val creatorName: String = "Explorer",
    val visibility: String = "public",
    val title: String = "",
    val prompt: String = "",
    val worldX: Double = 0.0,
    val worldZ: Double = 0.0,
    val animStyle: String = "bob",
    val statusText: String = "",
    val voxels: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedVoxels(): List<VoxelCell> = voxels.mapNotNull { VoxelCell.decode(it) }
}

@Keep
@IgnoreExtraProperties
data class IslandBlock(
    @DocumentId val id: String = "",
    val userId: String = "",
    val visibility: String = "public",
    val bx: Long = 0L,
    val by: Long = 0L,
    val bz: Long = 0L,
    val blockType: String = "GRASS",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        fun docIdFor(bx: Int, by: Int, bz: Int): String {
            fun enc(v: Int) = if (v < 0) "n${-v}" else "$v"
            return "b_${enc(bx)}_${enc(by)}_${enc(bz)}"
        }
    }
}

@Keep
@IgnoreExtraProperties
data class IslandExplorer(
    @DocumentId val id: String = "",
    val userId: String = "",
    val visibility: String = "public",
    val displayName: String = "Explorer",
    val posX: Double = 0.0,
    val posY: Double = 1.0,
    val posZ: Double = 6.0,
    val yaw: Double = 0.0,
    val shirtColor: String = "#1E8E5A",
    val skinColor: String = "#F1C27D",
    val hairColor: String = "#3B2F2F",
    val hatStyle: String = "cap",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

fun parseHexColorRgb(hex: String, fallback: Int = Color.rgb(30, 142, 90)): Triple<Float, Float, Float> {
    val c = runCatching { Color.parseColor(hex) }.getOrElse { fallback }
    return Triple(Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f)
}
