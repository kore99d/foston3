package com.oficina.patinetetool.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/** Guarda os perfis criados na oficina no armazenamento interno do celular. */
class CustomProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("custom_profiles", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val KEY = "profiles_json"

    fun loadAll(): List<CustomProfileData> {
        val json = prefs.getString(KEY, null) ?: return emptyList()
        val type = object : TypeToken<List<CustomProfileData>>() {}.type
        return try {
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(profile: CustomProfileData) {
        val current = loadAll().filter { it.name != profile.name }
        val updated = current + profile
        prefs.edit().putString(KEY, gson.toJson(updated)).apply()
    }

    fun delete(name: String) {
        val updated = loadAll().filter { it.name != name }
        prefs.edit().putString(KEY, gson.toJson(updated)).apply()
    }
}
