package com.mg4.streams

import org.json.JSONArray
import org.json.JSONObject

/**
 * The last radio station and the ones around it, kept by the player so SnapeOS can start it at car
 * start without the app's screen, which is what reads the playlists. TV and USB videos are never
 * kept: a car start shouldn't start their sound.
 */
data class LastStation(val stations: List<Channel>, val index: Int) {

    fun encode(): String = JSONObject().put("v", 1).put("i", index).put(
        "s",
        JSONArray().apply {
            stations.forEach { c ->
                // Absent when null (JSONObject.put drops the key)
                put(
                    JSONObject().put("n", c.name).put("u", c.url).put("g", c.group).put("l", c.logo)
                        .put("t", c.tvgId).put("a", c.userAgent).put("r", c.referrer).put("c", c.source.name),
                )
            }
        },
    ).toString()

    companion object {
        /** Where it is kept, in the app's prefs file. */
        const val PREF = "lastRadio"
        /** Stations kept each side of the last one, for the wheel's next and previous. */
        const val AROUND = 20

        fun isRadio(channel: Channel): Boolean =
            StationLists.tabOf(channel) != Tab.TV && channel.source != Tab.USB && channel.url.startsWith("http", true)

        /** [index] in [playlist] with the radio stations around it, or null if it isn't a radio station. */
        fun of(playlist: List<Channel>, index: Int): LastStation? {
            val channel = playlist.getOrNull(index)?.takeIf(::isRadio) ?: return null
            val near = playlist.subList(maxOf(0, index - AROUND), minOf(playlist.size, index + AROUND + 1))
            val before = playlist.subList(maxOf(0, index - AROUND), index).count(::isRadio)
            return LastStation(near.filter(::isRadio), before).takeIf { it.stations[before] == channel }
        }

        fun decode(text: String?): LastStation? = runCatching {
            val o = JSONObject(text ?: return null)
            if (o.optInt("v") != 1) return null
            val a = o.getJSONArray("s")
            val stations = (0 until a.length()).map { i ->
                val s = a.getJSONObject(i)
                fun text(key: String) = if (s.has(key)) s.getString(key) else null
                Channel(s.getString("n"), s.getString("u"), text("g"), text("l"), text("t"), text("a"), text("r"), Tab.fromName(text("c")))
            }
            LastStation(stations, o.getInt("i")).takeIf { it.index in stations.indices && stations.all(::isRadio) }
        }.getOrNull()
    }
}
