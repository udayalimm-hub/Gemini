package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.AnimStyle
import com.example.model.VoxelCell
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class SculptedVoxelResult(
    val title: String,
    val animStyle: AnimStyle,
    val statusText: String,
    val encodedVoxels: List<String>
)

class VoxelSculptService {

    private val voxelSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short playful 2-4 word title for the 3D voxel creation."),
            "animStyle" to Schema.enumeration(
                values = listOf("bob", "spin", "pulse", "sway", "none"),
                description = "Subtle animation style fitting the object."
            ),
            "statusText" to Schema.string(description = "Short 3-8 word poetic or playful caption about the creation."),
            "voxels" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "x" to Schema.integer(description = "Integer X offset from -6 to 6"),
                        "y" to Schema.integer(description = "Integer Y height from 0 to 16 (0 is ground level)"),
                        "z" to Schema.integer(description = "Integer Z offset from -6 to 6"),
                        "hex" to Schema.string(description = "6-digit hex color like #E63946")
                    )
                ),
                description = "35 to 220 voxel blocks forming a recognizable, cohesive 3D sculpture sitting on y=0."
            )
        )
    )

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = voxelSchema
                temperature = 0.7f
            }
        )
    }

    suspend fun sculptCreation(
        prompt: String,
        referenceBitmap: Bitmap?
    ): Result<SculptedVoxelResult> {
        val cleanPrompt = prompt.trim()
        val instruction = buildString {
            appendLine("You are a master 3D voxel sculptor on GeminIsland, a sunlit meadow island.")
            appendLine("Design a charming, recognizable, brightly colored 3D voxel sculpture.")
            if (cleanPrompt.isNotEmpty()) {
                appendLine("User request: \"$cleanPrompt\"")
            }
            if (referenceBitmap != null) {
                appendLine("Use the attached reference photo for shape, silhouette, and color palette inspiration.")
            }
            appendLine("Rules:")
            appendLine("- Generate between 40 and 200 distinct voxel cubes so the object looks rich and well-proportioned.")
            appendLine("- Coordinates: x in [-6, 6], z in [-6, 6], y in [0, 16].")
            appendLine("- Ground the base on y = 0 so it sits naturally on the grass.")
            appendLine("- Use vivid, harmonious hex colors (#RRGGBB) with subtle shading variations.")
            appendLine("- Keep title under 40 chars and statusText under 65 chars.")
        }

        return try {
            val response = withTimeout(60_000L) {
                if (referenceBitmap != null) {
                    model.generateContent(
                        content {
                            image(referenceBitmap)
                            text(instruction)
                        }
                    )
                } else {
                    model.generateContent(instruction)
                }
            }
            val rawJson = response.text?.takeIf { it.isNotBlank() }
                ?: return Result.failure(IllegalStateException("Gemini returned an empty voxel blueprint."))

            val json = JSONObject(rawJson)
            val title = json.optString("title", "Voxel Creation").trim().take(55).ifEmpty { "Voxel Creation" }
            val animKey = json.optString("animStyle", "bob").trim().lowercase()
            val animStyle = AnimStyle.fromKey(animKey)
            val statusText = json.optString("statusText", "Sculpted on GeminIsland").trim().take(75)
            val voxelArray = json.optJSONArray("voxels")
                ?: return Result.failure(IllegalStateException("Missing voxels in Gemini response."))

            val dedup = LinkedHashMap<Triple<Int, Int, Int>, VoxelCell>()
            for (i in 0 until voxelArray.length()) {
                if (dedup.size >= 360) break
                val item = voxelArray.optJSONObject(i) ?: continue
                val x = item.optInt("x", 0).coerceIn(-8, 8)
                val y = item.optInt("y", 0).coerceIn(0, 20)
                val z = item.optInt("z", 0).coerceIn(-8, 8)
                val hex = item.optString("hex", "#58B947").trim()
                val cell = VoxelCell.fromHex(x, y, z, hex)
                dedup[Triple(cell.dx, cell.dy, cell.dz)] = cell
            }

            if (dedup.isEmpty()) {
                return Result.failure(IllegalStateException("Sculpture contained no valid voxels."))
            }

            Result.success(
                SculptedVoxelResult(
                    title = title,
                    animStyle = animStyle,
                    statusText = statusText,
                    encodedVoxels = dedup.values.map { it.encode() }
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Voxel sculpting timed out", e)
            Result.failure(IllegalStateException("Sculpting timed out after 60 seconds. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Voxel sculpting failed", e)
            Result.failure(e)
        }
    }

    private companion object {
        const val TAG = "VoxelSculptService"
    }
}
