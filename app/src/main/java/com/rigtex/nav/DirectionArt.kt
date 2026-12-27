package com.rigtex.nav

import android.content.Context

/**
 * Menyediakan representasi panah besar berbasis blok emoji berwarna & segitiga arah
 * dengan perataan posisi mengikuti arah belokan untuk layar Huawei Band 11 Pro.
 */
object DirectionArt {

    private const val PREFS_NAME = "rigtexnav_prefs"
    private const val KEY_STYLE = "arrow_style"

    // Pengisi gelap untuk menggeser posisi panah ke tengah/kanan tanpa di-trim oleh Band
    private const val D = "⬛"

    enum class Style(val label: String) {
        COLORED_POSITIONED("Aksen Kuning + Posisi Arah (🟨▶)"),
        WHITE_POSITIONED("Putih + Posisi Arah (⬜▶)"),
        CLEAN_EMOJI("Emoji Tunggal")
    }

    enum class Type(val shortLabel: String) {
        U_TURN("PUTAR"),
        ROUNDABOUT("BUNDARAN"),
        SLIGHT_LEFT("SERONG KIRI"),
        SLIGHT_RIGHT("SERONG KANAN"),
        LEFT("KIRI"),
        RIGHT("KANAN"),
        STRAIGHT("LURUS"),
        DESTINATION("TUJUAN"),
        DEFAULT("NAVIGASI")
    }

    private val RULES: List<Pair<List<String>, Type>> = listOf(
        listOf("putar balik", "u-turn") to Type.U_TURN,
        listOf("bundaran", "roundabout") to Type.ROUNDABOUT,
        listOf("serong kiri", "slight left", "keep left") to Type.SLIGHT_LEFT,
        listOf("serong kanan", "slight right", "keep right") to Type.SLIGHT_RIGHT,
        listOf("belok kiri", "turn left", "kiri", "left") to Type.LEFT,
        listOf("belok kanan", "turn right", "kanan", "right") to Type.RIGHT,
        listOf("lurus", "straight", "continue") to Type.STRAIGHT,
        listOf("tujuan", "arrived", "destination") to Type.DESTINATION
    )

    fun resolve(instruction: String): Type {
        for ((keywords, type) in RULES) {
            if (keywords.any { keyword -> instruction.contains(keyword, ignoreCase = true) }) {
                return type
            }
        }
        return Type.DEFAULT
    }

    fun getSelectedStyle(context: Context): Style =
        NavPreferences.getArrowStyle(context)

    fun setSelectedStyle(context: Context, style: Style) {
        NavPreferences.setArrowStyle(context, style)
    }

    fun formatNotification(
        context: Context,
        distance: String?,
        direction: Type,
        roadOrDetail: String
    ): Pair<String, String> {
        val style = getSelectedStyle(context)
        val title = if (!distance.isNullOrBlank()) {
            "$distance · ${direction.shortLabel}"
        } else {
            direction.shortLabel
        }

        val art = renderArt(direction, style)
        val shortRoad = roadOrDetail.trim().take(28)
        val body = if (shortRoad.isNotBlank()) "$art\n$shortRoad" else art
        return title to body
    }

    private fun renderArt(type: Type, style: Style): String = when (style) {
        Style.COLORED_POSITIONED -> renderColoredPositioned(type)
        Style.WHITE_POSITIONED -> renderWhitePositioned(type)
        Style.CLEAN_EMOJI -> renderCleanEmoji(type)
    }

    private fun renderColoredPositioned(type: Type): String = when (type) {
        // Kiri: menempel ke sisi kiri
        Type.LEFT -> """
            ◀️🟨⬜⬜
            ${D}${D}${D}⬜
            ${D}${D}${D}⬜
            ${D}${D}${D}⬜
        """.trimIndent()

        // Kanan: digeser ke kanan
        Type.RIGHT -> """
            ${D}${D}⬜⬜🟨▶️
            ${D}${D}⬜
            ${D}${D}⬜
            ${D}${D}⬜
        """.trimIndent()

        // Putar balik: di tengah dengan aksen kuning
        Type.U_TURN -> """
            ${D}🟨🟨🟨
            ${D}🟨${D}⬜
            ${D}🔽${D}⬜
            ${D}${D}${D}⬜
        """.trimIndent()

        // Bundaran: di tengah dengan aksen kuning
        Type.ROUNDABOUT -> """
            ${D}${D}🔼
            ${D}🟨${D}🟨
            ${D}⬜${D}⬜
            ${D}${D}⬜
        """.trimIndent()

        // Lurus: di tengah dengan aksen kuning
        Type.STRAIGHT -> """
            ${D}${D}🔼
            ${D}🟨🟨🟨
            ${D}${D}⬜
            ${D}${D}⬜
        """.trimIndent()

        Type.SLIGHT_LEFT -> """
            ↖️🟨
            ${D}${D}⬜
            ${D}${D}${D}⬜
        """.trimIndent()

        Type.SLIGHT_RIGHT -> """
            ${D}${D}${D}🟨↗️
            ${D}${D}⬜
            ${D}⬜
        """.trimIndent()

        Type.DESTINATION -> """
            ${D}${D}🏁🟨
            ${D}${D}⬜
            ${D}${D}⬜
        """.trimIndent()

        Type.DEFAULT -> """
            ${D}${D}🧭
            ${D}${D}🟨
            ${D}${D}⬜
        """.trimIndent()
    }

    private fun renderWhitePositioned(type: Type): String = when (type) {
        Type.LEFT -> """
            ◀⬜⬜⬜
            ${D}${D}${D}⬜
            ${D}${D}${D}⬜
            ${D}${D}${D}⬜
        """.trimIndent()

        Type.RIGHT -> """
            ${D}${D}⬜⬜⬜▶
            ${D}${D}⬜
            ${D}${D}⬜
            ${D}${D}⬜
        """.trimIndent()

        Type.U_TURN -> """
            ${D}⬜⬜⬜
            ${D}⬜${D}⬜
            ${D}▼${D}⬜
            ${D}${D}${D}⬜
        """.trimIndent()

        Type.ROUNDABOUT -> """
            ${D}${D}▲
            ${D}⬜${D}⬜
            ${D}⬜${D}⬜
            ${D}${D}⬜
        """.trimIndent()

        Type.STRAIGHT -> """
            ${D}${D}▲
            ${D}⬜⬜⬜
            ${D}${D}⬜
            ${D}${D}⬜
        """.trimIndent()

        Type.SLIGHT_LEFT -> """
            ◤⬜
            ${D}${D}⬜
            ${D}${D}${D}⬜
        """.trimIndent()

        Type.SLIGHT_RIGHT -> """
            ${D}${D}${D}⬜◥
            ${D}${D}⬜
            ${D}⬜
        """.trimIndent()

        Type.DESTINATION -> """
            ${D}${D}🏁⬜
            ${D}${D}⬜
            ${D}${D}⬜
        """.trimIndent()

        Type.DEFAULT -> """
            ${D}${D}▲
            ${D}◀⬜▶
            ${D}${D}▼
        """.trimIndent()
    }

    private fun renderCleanEmoji(type: Type): String = when (type) {
        Type.LEFT -> "⬅️"
        Type.RIGHT -> "${D}${D}${D}${D}➡️"
        Type.U_TURN -> "${D}${D}↩️"
        Type.ROUNDABOUT -> "${D}${D}🔄"
        Type.STRAIGHT -> "${D}${D}⬆️"
        Type.SLIGHT_LEFT -> "↖️"
        Type.SLIGHT_RIGHT -> "${D}${D}${D}${D}↗️"
        Type.DESTINATION -> "${D}${D}🏁"
        Type.DEFAULT -> "${D}${D}🧭"
    }
}
