package com.ringgitwise.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The drawn decoration a character gets when there is no picture of them, and the particles around them. */
enum class Motif(val key: String) {
    HALO("halo"),
    EMBERS("embers"),
    CAMELLIA("camellia"),
    BUTTERFLIES("butterflies"),
    CRYSTALS("crystals"),
    LIGHTNING("lightning");

    companion object {
        fun of(key: String?): Motif? = entries.find { it.key.equals(key?.trim(), ignoreCase = true) }
    }
}

/** One character in a theme pack: their colours, their decoration and, if added, their picture. */
data class PackCharacter(
    /** Letters, digits, - and _ only, so it is safe as a file name. */
    val id: String,
    val name: String,
    val subtitle: String,
    val motif: Motif,
    /** The card is a gradient from [deep] at the top right to [deeper] at the bottom left. */
    val deep: Color,
    val deeper: Color,
    /** Light colour for names, rings and sparks on the card, and the app's accent in dark mode. */
    val accent: Color,
    /** File name of their picture in the pack folder, if the pack names one. */
    val image: String? = null
) {
    /** Text on the card, which stays deep in every mode. */
    val ink: Color get() = Color(0xFFFFF8EC)

    private val darkAccent get() = SeasonAccent(accent, deeper, deep, lerp(accent, Color.White, 0.55f), lerp(deep, accent, 0.35f))
    private val lightAccent get() = SeasonAccent(deep, Color.White, lerp(accent, Color.White, 0.7f), deeper, accent)

    fun applyTo(base: ColorScheme, isDark: Boolean): ColorScheme = base.withAccent(if (isDark) darkAccent else lightAccent, isDark)
}

data class ThemePack(val name: String, val characters: List<PackCharacter>)

/** The theme pack in use, with the pictures that were added for it. */
data class PackLook(
    val pack: ThemePack,
    /** Sets the app's colours and leads the cards on Home. */
    val lead: PackCharacter,
    val images: Map<String, ImageBitmap> = emptyMap(),
    /** Characters with a picture, including any still loading. */
    val withPictures: Set<String> = images.keys
) {
    /** Cards take turns, starting with the lead. */
    fun characterFor(card: Int): PackCharacter {
        val all = pack.characters
        val start = all.indexOf(lead).coerceAtLeast(0)
        return all[(start + card).mod(all.size)]
    }

    fun imageOf(character: PackCharacter): ImageBitmap? = images[character.id]

    /** Whether to draw the character's decoration, which a picture takes the place of. */
    fun showsArt(character: PackCharacter): Boolean = character.id !in withPictures
}

/** The theme pack in use, or null. */
val LocalPackLook = staticCompositionLocalOf<PackLook?> { null }

object ThemePacks {
    const val MAX_CHARACTERS = 12
    const val PACK_FILE = "pack.json"
    val IMAGE_TYPES = listOf("png", "jpg", "jpeg", "webp")

    private fun c(hex: Long) = Color(hex)

    /** Colours and decorations inspired by the characters. Pictures are added by the user. */
    val WUTHERING_WAVES = ThemePack(
        "Wuthering Waves",
        listOf(
            PackCharacter("jinhsi", "Jinhsi", "Spectro", Motif.HALO, c(0xFF22406B), c(0xFF0E1E38), c(0xFFF4D58D)),
            PackCharacter("changli", "Changli", "Fusion", Motif.EMBERS, c(0xFF8C1C24), c(0xFF3A0910), c(0xFFFFB870)),
            PackCharacter("camellya", "Camellya", "Havoc", Motif.CAMELLIA, c(0xFF3A1426), c(0xFF10060C), c(0xFFFF7A90)),
            PackCharacter("shorekeeper", "Shorekeeper", "Spectro", Motif.BUTTERFLIES, c(0xFF26306E), c(0xFF0B1033), c(0xFFB7CCFF)),
            PackCharacter("carlotta", "Carlotta", "Glacio", Motif.CRYSTALS, c(0xFF24506E), c(0xFF12304A), c(0xFFD6F1FF)),
            PackCharacter("yinlin", "Yinlin", "Electro", Motif.LIGHTNING, c(0xFF57206E), c(0xFF210B30), c(0xFFE2A8FF))
        )
    )

    /** Lower case letters and digits only, for matching file names to characters. */
    fun key(text: String): String = text.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }

    /** The character whose picture a file in the pack folder is, if any. */
    fun characterForFile(pack: ThemePack, fileName: String): PackCharacter? {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext !in IMAGE_TYPES) return null
        pack.characters.find { it.image != null && it.image.equals(fileName, ignoreCase = true) }?.let { return it }
        val stem = key(fileName.substringBeforeLast('.'))
        if (stem.isEmpty()) return null
        return pack.characters.find { it.image == null && (key(it.id) == stem || key(it.name) == stem) }
    }

    fun lead(pack: ThemePack, id: String?): PackCharacter = pack.characters.find { it.id == id } ?: pack.characters.first()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Serializable
    private class PackFile(val name: String = "", val characters: List<CharacterFile> = emptyList())

    @Serializable
    private class CharacterFile(
        val id: String = "",
        val name: String = "",
        val subtitle: String = "",
        val image: String? = null,
        val motif: String? = null,
        val deep: String? = null,
        val deeper: String? = null,
        val accent: String? = null
    )

    /**
     * Reads a pack folder's pack.json. Characters the app already knows keep their colours and
     * decoration unless the file sets them. Throws with a message for people if it can't be used.
     */
    fun parse(text: String, known: ThemePack = WUTHERING_WAVES): ThemePack {
        val file = runCatching { json.decodeFromString<PackFile>(text) }
            .getOrElse { throw IllegalArgumentException("pack.json isn't written correctly") }
        val seen = mutableSetOf<String>()
        val characters = file.characters.mapIndexedNotNull { i, raw ->
            val name = raw.name.trim().take(40)
            val id = raw.id.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_' }.take(40)
                .ifEmpty { key(name) }
            if (name.isEmpty() && id.isEmpty() || !seen.add(id)) return@mapIndexedNotNull null
            val base = known.characters.find { it.id == id } ?: WUTHERING_WAVES.characters[i % WUTHERING_WAVES.characters.size]
            val deep = parseColor(raw.deep) ?: base.deep
            PackCharacter(
                id = id,
                name = name.ifEmpty { base.name },
                subtitle = raw.subtitle.trim().take(40).ifEmpty { if (base.id == id) base.subtitle else "" },
                motif = Motif.of(raw.motif) ?: base.motif,
                deep = deep,
                deeper = parseColor(raw.deeper) ?: if (raw.deep != null) lerp(deep, Color.Black, 0.6f) else base.deeper,
                accent = parseColor(raw.accent) ?: base.accent,
                image = raw.image?.substringAfterLast('/')?.trim()?.takeIf { it.isNotEmpty() }
            )
        }.take(MAX_CHARACTERS)
        require(characters.isNotEmpty()) { "pack.json has no characters" }
        return ThemePack(file.name.trim().take(40).ifEmpty { "My theme pack" }, characters)
    }

    /** Writes a pack in the same form [parse] reads. */
    fun write(pack: ThemePack): String {
        fun hex(color: Color) = "#%06X".format(color.toArgb() and 0xFFFFFF)
        val file = PackFile(pack.name, pack.characters.map {
            CharacterFile(it.id, it.name, it.subtitle, it.image, it.motif.key, hex(it.deep), hex(it.deeper), hex(it.accent))
        })
        return Json { prettyPrint = true }.encodeToString(PackFile.serializer(), file)
    }

    /** "#RRGGBB" or "#AARRGGBB". Cards are never see-through, so the alpha is ignored. */
    fun parseColor(text: String?): Color? {
        val hex = text?.trim()?.removePrefix("#") ?: return null
        if (hex.length != 6 && hex.length != 8 || hex.any { it.lowercaseChar() !in "0123456789abcdef" }) return null
        return Color(0xFF000000 or hex.takeLast(6).toLong(16))
    }
}
