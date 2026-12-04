package app.mauzi.player.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Saves favourites, playlists, lyrics choices and equalizer settings on the phone. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("mauzi", Context.MODE_PRIVATE)

    fun favorites(): Set<Long> =
        (prefs.getStringSet("favorites", emptySet()) ?: emptySet())
            .mapNotNull { it.toLongOrNull() }
            .toSet()

    fun saveFavorites(ids: Set<Long>) {
        prefs.edit().putStringSet("favorites", ids.map { it.toString() }.toSet()).apply()
    }

    fun playlists(): Map<String, List<Long>> {
        val raw = prefs.getString("playlists", null) ?: return emptyMap()
        val result = linkedMapOf<String, List<Long>>()
        try {
            val json = JSONObject(raw)
            for (name in json.keys()) {
                val array = json.getJSONArray(name)
                result[name] = (0 until array.length()).map { array.getLong(it) }
            }
        } catch (e: Exception) {
            return emptyMap()
        }
        return result
    }

    fun savePlaylists(playlists: Map<String, List<Long>>) {
        val json = JSONObject()
        for ((name, ids) in playlists) {
            json.put(name, JSONArray(ids))
        }
        prefs.edit().putString("playlists", json.toString()).apply()
    }

    /** Song id -> address of the .lrc lyrics file the user picked for it. */
    fun lyricsFiles(): Map<Long, String> {
        val raw = prefs.getString("lyrics", null) ?: return emptyMap()
        val result = hashMapOf<Long, String>()
        try {
            val json = JSONObject(raw)
            for (key in json.keys()) {
                val id = key.toLongOrNull() ?: continue
                result[id] = json.getString(key)
            }
        } catch (e: Exception) {
            return emptyMap()
        }
        return result
    }

    fun saveLyricsFile(songId: Long, uri: String) {
        val map = lyricsFiles().toMutableMap()
        map[songId] = uri
        val json = JSONObject()
        for ((id, value) in map) json.put(id.toString(), value)
        prefs.edit().putString("lyrics", json.toString()).apply()
    }

    fun eqLevels(): List<Int>? =
        prefs.getString("eqLevels", null)
            ?.split(",")
            ?.mapNotNull { it.toIntOrNull() }
            ?.takeIf { it.isNotEmpty() }

    fun eqEnabled(): Boolean = prefs.getBoolean("eqEnabled", false)

    fun saveEq(levels: List<Int>, enabled: Boolean) {
        prefs.edit()
            .putString("eqLevels", levels.joinToString(","))
            .putBoolean("eqEnabled", enabled)
            .apply()
    }
}
