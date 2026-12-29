package com.codenytra.amme.dermaxrai.core.utils

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class LastScan(val time: Long, val results: List<Pair<String, Int>>)

object LastScanStore {
    private fun prefs(context: Context) =
        context.getSharedPreferences("last_scan", Context.MODE_PRIVATE)

    fun save(context: Context, results: List<Pair<String, Int>>) {
        val array = JSONArray()
        results.forEach { (name, percent) ->
            array.put(JSONObject().put("name", name).put("percent", percent))
        }
        prefs(context).edit()
            .putLong("time", System.currentTimeMillis())
            .putString("results", array.toString())
            .apply()
    }

    fun load(context: Context): LastScan? {
        val json = prefs(context).getString("results", null) ?: return null
        val array = JSONArray(json)
        val results = List(array.length()) {
            val item = array.getJSONObject(it)
            item.getString("name") to item.getInt("percent")
        }
        return LastScan(prefs(context).getLong("time", 0), results)
    }
}