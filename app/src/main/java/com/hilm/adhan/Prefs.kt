package com.hilm.adhan

import android.content.Context

/** All user settings, stored in one SharedPreferences file. */
object Prefs {
    private const val FILE = "hilm_prefs"

    private fun sp(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun cityName(ctx: Context): String = sp(ctx).getString("city_name", "الغردقة") ?: "الغردقة"
    fun cityGov(ctx: Context): String = sp(ctx).getString("city_gov", "البحر الأحمر") ?: "البحر الأحمر"
    fun lat(ctx: Context): Double = sp(ctx).getFloat("lat", 27.2579f).toDouble()
    fun lon(ctx: Context): Double = sp(ctx).getFloat("lon", 33.8116f).toDouble()

    fun setCity(ctx: Context, name: String, gov: String, lat: Double, lon: Double) {
        sp(ctx).edit()
            .putString("city_name", name)
            .putString("city_gov", gov)
            .putFloat("lat", lat.toFloat())
            .putFloat("lon", lon.toFloat())
            .apply()
    }

    /** "builtin" (bundled CC0 recording), "tone" (phone alarm sound) or "custom" (a file the user picked). */
    fun muezzin(ctx: Context): String = sp(ctx).getString("muezzin", "builtin") ?: "builtin"
    fun setMuezzin(ctx: Context, v: String) { sp(ctx).edit().putString("muezzin", v).apply() }

    fun customUri(ctx: Context): String = sp(ctx).getString("custom_uri", "") ?: ""
    fun setCustomUri(ctx: Context, v: String) { sp(ctx).edit().putString("custom_uri", v).apply() }

    fun hour24(ctx: Context): Boolean = sp(ctx).getBoolean("hour24", false)
    fun setHour24(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean("hour24", v).apply() }

    fun vibrate(ctx: Context): Boolean = sp(ctx).getBoolean("vibrate", true)
    fun setVibrate(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean("vibrate", v).apply() }

    fun hijriAdjust(ctx: Context): Int = sp(ctx).getInt("hijri_adj", 0)
    fun setHijriAdjust(ctx: Context, v: Int) { sp(ctx).edit().putInt("hijri_adj", v).apply() }

    fun enabled(ctx: Context, key: String): Boolean = sp(ctx).getBoolean("on_" + key, true)
    fun setEnabled(ctx: Context, key: String, v: Boolean) {
        sp(ctx).edit().putBoolean("on_" + key, v).apply()
    }
}
