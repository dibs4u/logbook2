package com.medhanta.lead.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * The signed-in user's credentials, encrypted with the Android Keystore.
 * Used to complete the e-signature step in the background; cleared on logout.
 */
object Creds {
    private fun prefs(ctx: Context): SharedPreferences? = try {
        val key = MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            ctx, "medhanta_creds", key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (_: Exception) {
        ctx.deleteSharedPreferences("medhanta_creds"); null
    }

    fun save(ctx: Context, user: String, pass: String) {
        prefs(ctx)?.edit()?.putString("u", user)?.putString("p", pass)?.apply()
    }
    fun user(ctx: Context): String? = prefs(ctx)?.getString("u", null)
    fun pass(ctx: Context): String? = prefs(ctx)?.getString("p", null)
    fun clear(ctx: Context) { prefs(ctx)?.edit()?.clear()?.apply() }
}
