package com.rigtex.nav

import android.content.Context

object DirectionArt {

    // Pengisi gelap agar posisi panah ke tengah/kanan tidak di-trim oleh layar Huawei Band.
    private const val D = "⬛"

    data class FormattedNav(
        val title: String,
        val art: String,
        val shortRoad: String,
        val shortEta: String,
        val body: String
    )

    enum class Style(val shortTitle: String, val caption: String) {
        COLORED_POSITIONED("Aksen Kuning", "Blok kuning + posisi arah"),
        WHITE_POSITIONED("Putih Minimal", "Blok putih kontras tinggi"),
        CLEAN_EMOJI("Emoji Tunggal", "Ikon ringkas satu baris")
    }

    enum class Type(val shortLabel: String) {
        U_TURN("PUTAR BALIK"),
        ROUNDABOUT("BUNDARAN"),
        SLIGHT_LEFT("SERONG KIRI"),
        SLIGHT_RIGHT("SERONG KANAN"),
        LEFT("BELOK KIRI"),
        RIGHT("BELOK KANAN"),
        STRAIGHT("LURUS"),
        DESTINATION("TUJUAN"),
        DEFAULT("NAVIGASI")
    }

    private val RULES: List<Pair<List<String>, Type>> = listOf(
        listOf("putar balik", "balik arah", "u-turn", "make a u-turn") to Type.U_TURN,
        listOf("bundaran", "roundabout", "rotary", "keluar ke-") to Type.ROUNDABOUT,
        listOf(
            "serong kiri", "tetap di kiri", "ambil jalur kiri",
            "slight left", "keep left", "bear left"
        ) to Type.SLIGHT_LEFT,
        listOf(
            "serong kanan", "tetap di kanan", "ambil jalur kanan",
            "slight right", "keep right", "bear right"
        ) to Type.SLIGHT_RIGHT,
        listOf("belok tajam kiri", "belok kiri", "sharp left", "turn left", "kiri", "left") to Type.LEFT,
        listOf("belok tajam kanan", "belok kanan", "sharp right", "turn right", "kanan", "right") to Type.RIGHT,
        listOf("lurus", "terus", "lanjut", "straight", "continue", "head ") to Type.STRAIGHT,
        listOf("tujuan", "tiba", "sampai", "arrived", "destination") to Type.DESTINATION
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

    fun formatParts(
        context: Context,
        distance: String?,
        direction: Type,
        roadOrDetail: String,
        etaSummary: String = ""
    ): FormattedNav = formatParts(
        style = getSelectedStyle(context),
        distance = distance,
        direction = direction,
        roadOrDetail = roadOrDetail,
        etaSummary = if (NavPreferences.isShowEtaEnabled(context)) etaSummary else ""
    )

    fun formatParts(
        style: Style,
        distance: String?,
        direction: Type,
        roadOrDetail: String,
        etaSummary: String = ""
    ): FormattedNav {
        val title = if (!distance.isNullOrBlank()) {
            "$distance · ${direction.shortLabel}"
        } else {
            direction.shortLabel
        }

        val art = renderArt(direction, style)
        val shortRoad = roadOrDetail.trim().take(28)
        val shortEta = etaSummary.trim().take(28)
        val body = buildString {
            append(art)
            if (shortRoad.isNotBlank()) {
                append('\n')
                append(shortRoad)
            }
            if (shortEta.isNotBlank()) {
                append('\n')
                append(shortEta)
            }
        }
        return FormattedNav(
            title = title,
            art = art,
            shortRoad = shortRoad,
            shortEta = shortEta,
            body = body
        )
    }

    private fun renderArt(type: Type, style: Style): String = when (style) {
        Style.COLORED_POSITIONED -> renderColoredPositioned(type)
        Style.WHITE_POSITIONED -> renderWhitePositioned(type)
        Style.CLEAN_EMOJI -> renderCleanEmoji(type)
    }

    private fun renderColoredPositioned(type: Type): String = when (type) {
        Type.LEFT -> """
            ◀️🟨⬜⬜
            ${D}${D}${D}⬜
            ${D}${D}${D}⬜
            ${D}${D}${D}⬜
        """.trimIndent()

        Type.RIGHT -> """
            ${D}${D}⬜⬜🟨▶️
            ${D}${D}⬜
            ${D}${D}⬜
            ${D}${D}⬜
        """.trimIndent()

        Type.U_TURN -> """
            ${D}🟨🟨🟨
            ${D}🟨${D}⬜
            ${D}🔽${D}⬜
            ${D}${D}${D}⬜
        """.trimIndent()

        Type.ROUNDABOUT -> """
            ${D}${D}🔼
            ${D}🟨${D}🟨
            ${D}⬜${D}⬜
            ${D}${D}⬜
        """.trimIndent()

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
