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
            .putBoolean("has_place", true)
            .putBoolean("auto_place", false)
            .apply()
    }

    /** True once the app knows where it is, from the phone or from the city list. */
    fun hasPlace(ctx: Context): Boolean = sp(ctx).getBoolean("has_place", false)

    /** True when the place came from the phone's location rather than the city list. */
    fun autoPlace(ctx: Context): Boolean = sp(ctx).getBoolean("auto_place", false)

    fun setPlace(ctx: Context, name: String, gov: String, lat: Double, lon: Double, auto: Boolean) {
        sp(ctx).edit()
            .putString("city_name", name)
            .putString("city_gov", gov)
            .putFloat("lat", lat.toFloat())
            .putFloat("lon", lon.toFloat())
            .putBoolean("has_place", true)
            .putBoolean("auto_place", auto)
            .apply()
    }

    /**
     * The bundled muezzin recordings. Both are free licences; see the credit lines in settings.
     * [VOICE_ANDREWLER] is the default when nothing has been chosen yet.
     */
    const val VOICE_ANDREWLER = "andrewler"
    const val VOICE_MEDINA = "medina"

    /** Per-prayer value meaning "use the global default". */
    const val VOICE_DEFAULT = "default"

    /**
     * The app-wide voice: a bundled voice id, "tone" (the phone's alarm sound),
     * or "custom" (a file the user picked from the phone).
     */
    fun muezzin(ctx: Context): String {
        val v = sp(ctx).getString("muezzin", VOICE_ANDREWLER) ?: VOICE_ANDREWLER
        // The phone alarm tone is gone from the app; an old choice falls back to the default voice.
        return if (v == "tone") VOICE_ANDREWLER else v
    }
    fun setMuezzin(ctx: Context, v: String) { sp(ctx).edit().putString("muezzin", v).apply() }

    /** One prayer's own voice: [VOICE_DEFAULT] or a bundled voice id. Silence is [enabled] = false. */
    fun prayerVoice(ctx: Context, key: String): String =
        sp(ctx).getString("voice_" + key, VOICE_DEFAULT) ?: VOICE_DEFAULT
    fun setPrayerVoice(ctx: Context, key: String, v: String) {
        sp(ctx).edit().putString("voice_" + key, v).apply()
    }

    /** The voice that actually plays for one prayer, resolving the per-prayer override. */
    fun voiceFor(ctx: Context, key: String): String {
        val own = prayerVoice(ctx, key)
        return if (own == VOICE_ANDREWLER || own == VOICE_MEDINA) own else muezzin(ctx)
    }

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
