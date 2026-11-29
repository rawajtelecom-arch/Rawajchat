package com.example.data.preferences

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.R
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.chatBgDataStore by preferencesDataStore(name = "rawj_chat_bg_prefs")

enum class ChatBackgroundMode {
    DEFAULT,
    COLOR,
    PRESET_IMAGE,
    IMAGE
}

data class PredefinedChatWallpaper(
    val id: String,
    @StringRes val labelResId: Int,
    @DrawableRes val drawableResId: Int
)

data class ChatRoomBackground(
    val mode: ChatBackgroundMode = ChatBackgroundMode.DEFAULT,
    val colorHex: String = "",
    val presetImageId: String = "",
    val imagePath: String = ""
)

class ChatBackgroundPreferences(private val context: Context) {

    private fun safeUserSegment(userId: String): String =
        userId.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_")

    private fun safeKey(userId: String, roomId: String): String =
        "${safeUserSegment(userId)}_${roomId.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_")}"

    private fun modeKey(key: String) = stringPreferencesKey("bg_mode_$key")
    private fun colorKey(key: String) = stringPreferencesKey("bg_color_$key")
    private fun presetKey(key: String) = stringPreferencesKey("bg_preset_$key")
    private fun imageKey(key: String) = stringPreferencesKey("bg_image_$key")

    private fun readBackgroundForKey(prefs: Preferences, key: String): ChatRoomBackground {
        val rawMode = prefs[modeKey(key)] ?: ChatBackgroundMode.DEFAULT.name
        val parsedMode = runCatching { ChatBackgroundMode.valueOf(rawMode) }
            .getOrDefault(ChatBackgroundMode.DEFAULT)
        val colorHex = prefs[colorKey(key)].orEmpty()
        val presetId = prefs[presetKey(key)].orEmpty()
        val imagePath = prefs[imageKey(key)].orEmpty()

        return when (parsedMode) {
            ChatBackgroundMode.COLOR -> {
                if (HEX_COLOR_REGEX.matches(colorHex)) {
                    ChatRoomBackground(mode = ChatBackgroundMode.COLOR, colorHex = colorHex)
                } else {
                    ChatRoomBackground()
                }
            }

            ChatBackgroundMode.PRESET_IMAGE -> {
                if (findPresetById(presetId) != null) {
                    ChatRoomBackground(mode = ChatBackgroundMode.PRESET_IMAGE, presetImageId = presetId)
                } else {
                    ChatRoomBackground()
                }
            }

            ChatBackgroundMode.IMAGE -> {
                if (imagePath.isNotBlank() && File(imagePath).exists()) {
                    ChatRoomBackground(mode = ChatBackgroundMode.IMAGE, imagePath = imagePath)
                } else {
                    ChatRoomBackground()
                }
            }

            ChatBackgroundMode.DEFAULT -> ChatRoomBackground()
        }
    }

    fun observeGlobalBackground(userId: String): Flow<ChatRoomBackground> {
        val globalKey = safeKey(userId, GLOBAL_ROOM_KEY)
        return context.chatBgDataStore.data.map { prefs ->
            readBackgroundForKey(prefs, globalKey)
        }
    }

    fun observeRoomBackground(userId: String, roomId: String): Flow<ChatRoomBackground> {
        val roomKey = safeKey(userId, roomId)
        val globalKey = safeKey(userId, GLOBAL_ROOM_KEY)
        return context.chatBgDataStore.data.map { prefs ->
            val roomBg = readBackgroundForKey(prefs, roomKey)
            if (roomBg.mode != ChatBackgroundMode.DEFAULT) {
                roomBg
            } else {
                readBackgroundForKey(prefs, globalKey)
            }
        }
    }

    suspend fun setGlobalBackgroundColor(userId: String, colorHex: String) {
        setRoomBackgroundColor(userId, GLOBAL_ROOM_KEY, colorHex)
    }

    suspend fun setGlobalBackgroundPresetImage(userId: String, presetImageId: String) {
        setRoomBackgroundPresetImage(userId, GLOBAL_ROOM_KEY, presetImageId)
    }

    suspend fun setGlobalBackgroundImage(userId: String, sourceUri: Uri): Result<Unit> =
        setRoomBackgroundImage(userId, GLOBAL_ROOM_KEY, sourceUri)

    suspend fun resetGlobalBackground(userId: String) {
        resetRoomBackground(userId, GLOBAL_ROOM_KEY)
    }

    suspend fun clearAllPerRoomOverrides(userId: String) {
        val userPrefix = safeUserSegment(userId) + "_"
        val globalKey = safeKey(userId, GLOBAL_ROOM_KEY)
        val oldImagePaths = mutableListOf<String>()
        context.chatBgDataStore.edit { prefs ->
            val keysToRemove = prefs.asMap().keys.filter { prefKey ->
                val name = prefKey.name
                val matchedRoomKey = when {
                    name.startsWith("bg_mode_") -> name.removePrefix("bg_mode_")
                    name.startsWith("bg_color_") -> name.removePrefix("bg_color_")
                    name.startsWith("bg_preset_") -> name.removePrefix("bg_preset_")
                    name.startsWith("bg_image_") -> name.removePrefix("bg_image_")
                    else -> ""
                }
                matchedRoomKey.startsWith(userPrefix) && matchedRoomKey != globalKey
            }
            keysToRemove.forEach { prefKey ->
                if (prefKey.name.startsWith("bg_image_")) {
                    val path = prefs[prefKey] as? String
                    if (!path.isNullOrBlank()) oldImagePaths.add(path)
                }
                prefs.remove(prefKey)
            }
        }
        oldImagePaths.forEach { deleteFileIfExists(it) }
    }

    suspend fun setRoomBackgroundColor(userId: String, roomId: String, colorHex: String) {
        val normalized = colorHex.trim().uppercase()
        require(HEX_COLOR_REGEX.matches(normalized)) { "لون غير صالح" }
        val key = safeKey(userId, roomId)
        var oldImagePath: String? = null
        context.chatBgDataStore.edit { prefs ->
            oldImagePath = prefs[imageKey(key)]
            prefs[modeKey(key)] = ChatBackgroundMode.COLOR.name
            prefs[colorKey(key)] = normalized
            prefs.remove(presetKey(key))
            prefs.remove(imageKey(key))
        }
        deleteFileIfExists(oldImagePath)
    }

    suspend fun setRoomBackgroundPresetImage(userId: String, roomId: String, presetImageId: String) {
        val preset = findPresetById(presetImageId)
            ?: throw IllegalArgumentException("خلفية غير صالحة")
        val key = safeKey(userId, roomId)
        var oldImagePath: String? = null
        context.chatBgDataStore.edit { prefs ->
            oldImagePath = prefs[imageKey(key)]
            prefs[modeKey(key)] = ChatBackgroundMode.PRESET_IMAGE.name
            prefs[presetKey(key)] = preset.id
            prefs.remove(colorKey(key))
            prefs.remove(imageKey(key))
        }
        deleteFileIfExists(oldImagePath)
    }

    suspend fun setRoomBackgroundImage(userId: String, roomId: String, sourceUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            var targetFile: File? = null
            try {
                val key = safeKey(userId, roomId)
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                } ?: return@withContext Result.failure(IllegalStateException("تعذر فتح الصورة المختارة"))

                val origW = boundsOpts.outWidth.coerceAtLeast(1)
                val origH = boundsOpts.outHeight.coerceAtLeast(1)
                var sampleSize = 1
                while (origW / sampleSize > MAX_WALLPAPER_DIM_PX * 2 ||
                    origH / sampleSize > MAX_WALLPAPER_DIM_PX * 2
                ) {
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: return@withContext Result.failure(IllegalStateException("تعذر قراءة الصورة المختارة"))

                val scaled = scaleDownBitmap(decoded, MAX_WALLPAPER_DIM_PX)
                if (scaled !== decoded) decoded.recycle()

                val wallpaperDir = File(context.filesDir, WALLPAPER_DIR_NAME).apply { mkdirs() }
                val outputFile = File(wallpaperDir, "bg_${key}_${System.currentTimeMillis()}.jpg")
                targetFile = outputFile
                FileOutputStream(outputFile).use { output ->
                    if (!scaled.compress(Bitmap.CompressFormat.JPEG, 86, output)) {
                        throw IllegalStateException("تعذر حفظ صورة الخلفية")
                    }
                }
                scaled.recycle()

                var previousPath: String? = null
                context.chatBgDataStore.edit { prefs ->
                    previousPath = prefs[imageKey(key)]
                    prefs[modeKey(key)] = ChatBackgroundMode.IMAGE.name
                    prefs[imageKey(key)] = outputFile.absolutePath
                    prefs.remove(colorKey(key))
                    prefs.remove(presetKey(key))
                }
                if (!previousPath.isNullOrBlank() && previousPath != outputFile.absolutePath) {
                    deleteFileIfExists(previousPath)
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                runCatching { targetFile?.delete() }
                throw e
            } catch (e: Exception) {
                runCatching { targetFile?.delete() }
                Result.failure(e)
            }
        }

    suspend fun resetRoomBackground(userId: String, roomId: String) {
        val key = safeKey(userId, roomId)
        var oldImagePath: String? = null
        context.chatBgDataStore.edit { prefs ->
            oldImagePath = prefs[imageKey(key)]
            prefs.remove(modeKey(key))
            prefs.remove(colorKey(key))
            prefs.remove(presetKey(key))
            prefs.remove(imageKey(key))
        }
        deleteFileIfExists(oldImagePath)
    }

    private fun scaleDownBitmap(bitmap: Bitmap, maxDim: Int): Bitmap {
        val maxSide = max(bitmap.width, bitmap.height)
        if (maxSide <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val targetW = max(1, (bitmap.width * ratio).roundToInt())
        val targetH = max(1, (bitmap.height * ratio).roundToInt())
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun deleteFileIfExists(path: String?) {
        if (!path.isNullOrBlank()) {
            runCatching { File(path).delete() }
        }
    }

    companion object {
        private const val GLOBAL_ROOM_KEY = "global_default"
        private const val MAX_WALLPAPER_DIM_PX = 1600
        private const val WALLPAPER_DIR_NAME = "chat_wallpapers"
        private val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}$")

        val PREDEFINED_COLORS = listOf(
            "#0D2530",
            "#1B263B",
            "#241938",
            "#132A23",
            "#2D1E1E",
            "#E8F4FA",
            "#F1ECFA",
            "#FFF4E6"
        )

        val PREDEFINED_WALLPAPERS = listOf(
            PredefinedChatWallpaper(
                id = "aurora",
                labelResId = R.string.chat_bg_preset_aurora,
                drawableResId = R.drawable.img_chat_bg_aurora
            ),
            PredefinedChatWallpaper(
                id = "geometric",
                labelResId = R.string.chat_bg_preset_geometric,
                drawableResId = R.drawable.img_chat_bg_geometric
            ),
            PredefinedChatWallpaper(
                id = "botanical",
                labelResId = R.string.chat_bg_preset_botanical,
                drawableResId = R.drawable.img_chat_bg_botanical
            ),
            PredefinedChatWallpaper(
                id = "dunes",
                labelResId = R.string.chat_bg_preset_dunes,
                drawableResId = R.drawable.img_chat_bg_dunes
            )
        )

        fun findPresetById(id: String): PredefinedChatWallpaper? =
            PREDEFINED_WALLPAPERS.firstOrNull { it.id == id }
    }
}
