package com.rigtex.nav

import android.content.Context

object DirectionArt {

    // Pengisi gelap agar posisi panah berbasis blok emoji tidak di-trim oleh layar Huawei Band.
    private const val D = "⬛"
    // Spasi penuh CJK agar perataan garis rambu tanpa blok gelap tetap terjaga di firmware Huawei.
    private const val S = "\u3000"

    data class FormattedNav(
        val title: String,
        val art: String,
        val shortRoad: String,
        val shortEta: String,
        val body: String
    )

    enum class Style(val shortTitle: String, val badgeGlyph: String, val caption: String) {
        LED_AMBER("LED Kuning", "🟨◀", "Mata panah utuh satu warna"),
        HIGHWAY_GREEN("Tol Hijau", "🟩⬜", "Kepala hijau + batang putih"),
        TRIPLE_ARROW("Panah 3x", "⬅️⬅️", "Satu baris ringkas, ETA lega"),
        CLEAN_LINE("Garis Rambu", "◄━┓", "Garis tegas tanpa kotak hitam"),
        COLORED_POSITIONED("Aksen Kuning", "🟨▶", "Gaya klasik kuning + putih"),
        WHITE_POSITIONED("Putih Minimal", "⬜▶", "Gaya klasik blok putih"),
        CLEAN_EMOJI("Emoji Tunggal", "⬅️", "Gaya klasik satu ikon")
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
        Style.LED_AMBER -> renderLedAmber(type)
        Style.HIGHWAY_GREEN -> renderHighwayGreen(type)
        Style.TRIPLE_ARROW -> renderTripleArrow(type)
        Style.CLEAN_LINE -> renderCleanLine(type)
        Style.COLORED_POSITIONED -> renderColoredPositioned(type)
        Style.WHITE_POSITIONED -> renderWhitePositioned(type)
        Style.CLEAN_EMOJI -> renderCleanEmoji(type)
    }

    private fun renderLedAmber(type: Type): String = when (type) {
        Type.LEFT -> """
            ${D}🟨${D}${D}${D}
            🟨🟨🟨🟨🟨
            ${D}🟨${D}${D}${D}
            ${D}${D}${D}${D}🟨
        """.trimIndent()

        Type.RIGHT -> """
            ${D}${D}${D}🟨${D}
            🟨🟨🟨🟨🟨
            ${D}${D}${D}🟨${D}
            🟨${D}${D}${D}${D}
        """.trimIndent()

        Type.U_TURN -> """
            ${D}🟨🟨🟨${D}
            🟨${D}${D}${D}🟨
            🟨${D}${D}${D}🟨
            🔻${D}${D}${D}🟨
        """.trimIndent()

        Type.ROUNDABOUT -> """
            ${D}${D}🔺${D}${D}
            ${D}🟨${D}🟨${D}
            ${D}🟨${D}🟨${D}
            ${D}${D}🟨${D}${D}
        """.trimIndent()

        Type.STRAIGHT -> """
            ${D}${D}🟨${D}${D}
            ${D}🟨🟨🟨${D}
            ${D}${D}🟨${D}${D}
            ${D}${D}🟨${D}${D}
        """.trimIndent()

        Type.SLIGHT_LEFT -> """
            🟨🟨🟨${D}${D}
            🟨🟨${D}${D}${D}
            🟨${D}🟨${D}${D}
            ${D}${D}${D}🟨${D}
        """.trimIndent()

        Type.SLIGHT_RIGHT -> """
            ${D}${D}🟨🟨🟨
            ${D}${D}${D}🟨🟨
            ${D}${D}🟨${D}🟨
            ${D}🟨${D}${D}${D}
        """.trimIndent()

        Type.DESTINATION -> """
            ${D}🏁🏁🏁${D}
            ${D}🏁🟨🏁${D}
            ${D}${D}🟨${D}${D}
            ${D}${D}🟨${D}${D}
        """.trimIndent()

        Type.DEFAULT -> """
            ${D}${D}🟨${D}${D}
            ${D}🟨⬜🟨${D}
            ${D}${D}🟨${D}${D}
        """.trimIndent()
    }

    private fun renderHighwayGreen(type: Type): String = when (type) {
        Type.LEFT -> """
            ${D}🟩${D}${D}${D}
            🟩🟩🟩⬜⬜
            ${D}🟩${D}${D}⬜
            ${D}${D}${D}${D}⬜
        """.trimIndent()

        Type.RIGHT -> """
            ${D}${D}${D}🟩${D}
            ⬜⬜🟩🟩🟩
            ⬜${D}${D}🟩${D}
            ⬜${D}${D}${D}${D}
        """.trimIndent()

        Type.U_TURN -> """
            ${D}🟩🟩⬜${D}
            🟩${D}${D}${D}⬜
            🟩${D}${D}${D}⬜
            🔻${D}${D}${D}⬜
        """.trimIndent()

        Type.ROUNDABOUT -> """
            ${D}${D}🟩${D}${D}
            ${D}🟩${D}🟩${D}
            ${D}⬜${D}⬜${D}
            ${D}${D}⬜${D}${D}
        """.trimIndent()

        Type.STRAIGHT -> """
            ${D}${D}🟩${D}${D}
            ${D}🟩🟩🟩${D}
            ${D}${D}⬜${D}${D}
            ${D}${D}⬜${D}${D}
        """.trimIndent()

        Type.SLIGHT_LEFT -> """
            🟩🟩🟩${D}${D}
            🟩🟩${D}${D}${D}
            🟩${D}⬜${D}${D}
            ${D}${D}${D}⬜${D}
        """.trimIndent()

        Type.SLIGHT_RIGHT -> """
            ${D}${D}🟩🟩🟩
            ${D}${D}${D}🟩🟩
            ${D}${D}⬜${D}🟩
            ${D}⬜${D}${D}${D}
        """.trimIndent()

        Type.DESTINATION -> """
            ${D}🏁🏁🏁${D}
            ${D}🏁🟩🏁${D}
            ${D}${D}⬜${D}${D}
            ${D}${D}⬜${D}${D}
        """.trimIndent()

        Type.DEFAULT -> """
            ${D}${D}🟩${D}${D}
            ${D}🟩⬜🟩${D}
            ${D}${D}⬜${D}${D}
        """.trimIndent()
    }

    private fun renderTripleArrow(type: Type): String = when (type) {
        Type.LEFT -> "⬅️⬅️⬅️"
        Type.RIGHT -> "➡️➡️➡️"
        Type.U_TURN -> "↩️↩️"
        Type.ROUNDABOUT -> "🔄🔄"
        Type.STRAIGHT -> "⬆️⬆️⬆️"
        Type.SLIGHT_LEFT -> "↖️↖️"
        Type.SLIGHT_RIGHT -> "↗️↗️"
        Type.DESTINATION -> "🏁🏁"
        Type.DEFAULT -> "🧭"
    }

    private fun renderCleanLine(type: Type): String = when (type) {
        Type.LEFT -> """
            ◄━━━┓
            ${S}${S}${S}┃
            ${S}${S}${S}┃
        """.trimIndent()

        Type.RIGHT -> """
            ┏━━━►
            ┃
            ┃
        """.trimIndent()

        Type.U_TURN -> """
            ┏━━┓
            ┃${S}┃
            ▼${S}┃
        """.trimIndent()

        Type.ROUNDABOUT -> """
            ${S}▲
            ┏┻┓
            ┗┳┛
            ${S}┃
        """.trimIndent()

        Type.STRAIGHT -> """
            ${S}▲
            ${S}┃
            ${S}┃
        """.trimIndent()

        Type.SLIGHT_LEFT -> """
            ↖━┓
            ${S}┃
            ${S}┃
        """.trimIndent()

        Type.SLIGHT_RIGHT -> """
            ┏━↗
            ┃
            ┃
        """.trimIndent()

        Type.DESTINATION -> """
            ${S}🏁
            ${S}┃
            ${S}┃
        """.trimIndent()

        Type.DEFAULT -> """
            ${S}▲
            ◄━╋━►
            ${S}▼
        """.trimIndent()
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
