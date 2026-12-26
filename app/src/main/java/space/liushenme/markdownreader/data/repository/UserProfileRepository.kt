package space.liushenme.markdownreader.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import space.liushenme.markdownreader.R
import space.liushenme.markdownreader.data.preferences.readerPreferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class UserProfile(
    val nickname: String,
    val signature: String,
    val avatarPath: String?,
    /** 头像文件修改时间；文件路径不变时用来让 Compose 重新读取新头像。 */
    val avatarStamp: Long = 0L,
)

@Singleton
class UserProfileRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val dataStore = readerPreferencesDataStore(context)

    val defaultNickname: String
        get() = context.getString(R.string.profile_default_nickname)

    val defaultSignature: String
        get() = context.getString(R.string.profile_default_signature)

    val profile: Flow<UserProfile> = dataStore.data.map { prefs ->
        val avatarPath = prefs[KEY_AVATAR_PATH]?.takeIf { path -> File(path).exists() }
        UserProfile(
            nickname = prefs[KEY_NICKNAME] ?: defaultNickname,
            signature = prefs[KEY_SIGNATURE] ?: defaultSignature,
            avatarPath = avatarPath,
            avatarStamp = avatarPath?.let { File(it).lastModified() } ?: 0L,
        )
    }

    suspend fun setNickname(nickname: String) {
        val trimmed = nickname.trim().take(MAX_NICKNAME_LENGTH)
        dataStore.edit { prefs ->
            prefs[KEY_NICKNAME] = trimmed.ifEmpty { defaultNickname }
        }
    }

    suspend fun setSignature(signature: String) {
        val trimmed = signature.trim().take(MAX_SIGNATURE_LENGTH)
        dataStore.edit { prefs ->
            prefs[KEY_SIGNATURE] = trimmed.ifEmpty { defaultSignature }
        }
    }

    suspend fun saveAvatarFromUri(uri: Uri) {
        withContext(Dispatchers.IO) {
            val dest = avatarFile()
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: return@withContext
            dataStore.edit { prefs ->
                prefs[KEY_AVATAR_PATH] = dest.absolutePath
                prefs[KEY_AVATAR_VERSION] =
                    ((prefs[KEY_AVATAR_VERSION]?.toLongOrNull() ?: 0L) + 1L).toString()
            }
        }
    }

    /** 相机返回的缩略图直接压缩写入头像文件（无需 FileProvider）。 */
    suspend fun saveAvatarFromBitmap(bitmap: Bitmap) {
        withContext(Dispatchers.IO) {
            val dest = avatarFile()
            val saved = dest.outputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, output)
            }
            if (!saved) return@withContext
            dataStore.edit { prefs ->
                prefs[KEY_AVATAR_PATH] = dest.absolutePath
                prefs[KEY_AVATAR_VERSION] =
                    ((prefs[KEY_AVATAR_VERSION]?.toLongOrNull() ?: 0L) + 1L).toString()
            }
        }
    }

    suspend fun clearAvatar() {
        withContext(Dispatchers.IO) {
            avatarFile().delete()
            dataStore.edit { prefs ->
                prefs.remove(KEY_AVATAR_PATH)
                prefs[KEY_AVATAR_VERSION] =
                    ((prefs[KEY_AVATAR_VERSION]?.toLongOrNull() ?: 0L) + 1L).toString()
            }
        }
    }

    private fun avatarFile(): File = File(context.filesDir, AVATAR_FILE_NAME)

    companion object {
        const val MAX_NICKNAME_LENGTH = 20
        const val MAX_SIGNATURE_LENGTH = 60
        private const val AVATAR_FILE_NAME = "profile_avatar.jpg"

        private val KEY_NICKNAME = stringPreferencesKey("profile_nickname")
        private val KEY_SIGNATURE = stringPreferencesKey("profile_signature")
        private val KEY_AVATAR_PATH = stringPreferencesKey("profile_avatar_path")
        // 路径固定为 profile_avatar.jpg；另存一个版本号，保证同一路径覆盖写入后 Flow 会再次发射。
        private val KEY_AVATAR_VERSION = stringPreferencesKey("profile_avatar_version")
    }
}
