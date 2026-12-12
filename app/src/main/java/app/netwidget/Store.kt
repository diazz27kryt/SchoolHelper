package app.netwidget

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

data class Credentials(val url: String, val schoolId: Int, val user: String, val password: String)

class Store(ctx: Context) {
    private val app = ctx.applicationContext
    private val plain: SharedPreferences = app.getSharedPreferences("nsw", Context.MODE_PRIVATE)

    // Логин и пароль лежат в зашифрованном хранилище (ключ в Android Keystore).
    private val secure: SharedPreferences = try {
        val key = MasterKey.Builder(app).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            app,
            "nsw_secure",
            key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    } catch (e: Exception) {
        app.getSharedPreferences("nsw_secure_fallback", Context.MODE_PRIVATE)
    }

    var credentials: Credentials?
        get() {
            val url = secure.getString("url", null) ?: return null
            val user = secure.getString("user", null) ?: return null
            val pass = secure.getString("pass", null) ?: return null
            val id = secure.getInt("school", -1)
            if (id < 0) return null
            return Credentials(url, id, user, pass)
        }
        set(v) {
            val e = secure.edit()
            if (v == null) {
                e.clear()
            } else {
                e.putString("url", v.url).putInt("school", v.schoolId)
                    .putString("user", v.user).putString("pass", v.password)
            }
            e.apply()
        }

    var schoolName: String
        get() = plain.getString("school_name", "") ?: ""
        set(v) {
            plain.edit().putString("school_name", v).apply()
        }

    var page: Int
        get() = plain.getInt("page", 0)
        set(v) {
            plain.edit().putInt("page", v).apply()
        }

    var snapshot: Snapshot?
        get() = plain.getString("snap", null)?.let { Snapshot.fromJson(it) }
        set(v) {
            val e = plain.edit()
            if (v == null) e.remove("snap") else e.putString("snap", v.toJson())
            e.apply()
        }

    var lastError: String
        get() = plain.getString("error", "") ?: ""
        set(v) {
            plain.edit().putString("error", v).apply()
        }

    var syncing: Boolean
        get() = plain.getBoolean("syncing", false)
        set(v) {
            plain.edit().putBoolean("syncing", v).apply()
        }

    fun wipe() {
        credentials = null
        plain.edit().clear().apply()
    }
}
