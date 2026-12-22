package com.ringgitwise.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.ringgitwise.app.data.Backups
import com.ringgitwise.app.ui.theme.AppThemeMode
import com.ringgitwise.app.ui.theme.Motif
import com.ringgitwise.app.ui.theme.PackLook
import com.ringgitwise.app.ui.theme.ThemePacks
import com.ringgitwise.app.ui.theme.Warning
import com.ringgitwise.app.ui.theme.colorSchemeFor
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ThemePackTest {
    private val pack = ThemePacks.WUTHERING_WAVES

    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun `text stays readable with every character`() {
        val problems = mutableListOf<String>()
        fun check(what: String, text: Color, on: Color, least: Float = 4.5f) {
            val found = contrast(text, on)
            if (found < least) problems += "$what is $found, needs $least"
        }
        for (character in pack.characters) {
            for (mode in AppThemeMode.entries) {
                val c = colorSchemeFor(mode, null, character)
                val name = "${character.name} $mode"
                check("$name button", c.onPrimary, c.primary)
                check("$name container", c.onPrimaryContainer, c.primaryContainer)
                check("$name selected icon", c.primary, c.primaryContainer, 3f)
                check("$name chip", c.onSecondaryContainer, c.secondaryContainer)
                for ((place, surface) in listOf("page" to c.background, "card" to c.surfaceContainer, "high card" to c.surfaceContainerHigh)) {
                    check("$name text on $place", c.onSurface, surface, 7f)
                    check("$name quiet text on $place", c.onSurfaceVariant, surface)
                    check("$name accent on $place", c.primary, surface)
                }
            }
            for (stop in listOf(character.deep, character.deeper)) {
                check("${character.name} card text", character.ink, stop, 7f)
                check("${character.name} name", character.accent, stop)
                check("${character.name} over budget", Color(0xFFFFB4AB), stop)
                check("${character.name} budget warning", Warning, stop, 3f)
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `the pack has at least five characters, each with their own look`() {
        assertTrue(pack.characters.size >= 5)
        assertEquals(pack.characters.size, pack.characters.map { it.id }.toSet().size)
        assertEquals(Motif.entries.toSet(), pack.characters.map { it.motif }.toSet())
    }

    @Test
    fun `the folder in the repository matches the pack in the app`() {
        val file = File("../../theme-packs/wuthering-waves/pack.json")
        assertEquals(pack, ThemePacks.parse(file.readText()))
        assertEquals(pack, ThemePacks.parse(ThemePacks.write(pack)))
    }

    @Test
    fun `pictures are matched to characters by file name`() {
        fun owner(name: String) = ThemePacks.characterForFile(pack, name)?.id
        assertEquals("jinhsi", owner("Jinhsi.PNG"))
        assertEquals("shorekeeper", owner("shore-keeper.webp"))
        assertEquals("camellya", owner("camellya.jpeg"))
        assertNull(owner("jinhsi.gif"))
        assertNull(owner("pack.json"))
        assertNull(owner("rover.png"))
        assertNull(owner(".png"))
        val named = ThemePacks.parse("""{"characters":[{"id":"jinhsi","name":"Jinhsi","image":"art/Gold.png"}]}""")
        assertEquals("jinhsi", ThemePacks.characterForFile(named, "gold.png")?.id)
        assertNull(ThemePacks.characterForFile(named, "jinhsi.png"))
    }

    @Test
    fun `a pack file from someone else is made safe`() {
        val parsed = ThemePacks.parse(
            """{"name":"Mine","characters":[
              {"id":"../../evil","name":"Evil"},
              {"id":"changli","name":"Changli"},
              {"id":"changli","name":"Copy"},
              {"name":"New One","deep":"#123456","accent":"nonsense","motif":"waves"},
              {"id":"","name":""}
            ]}"""
        )
        assertEquals("Mine", parsed.name)
        assertEquals(listOf("evil", "changli", "newone"), parsed.characters.map { it.id })
        // A known character keeps their colours, a new one gets a set of colours that works
        assertEquals(pack.characters[1], parsed.characters[1])
        assertEquals(Color(0xFF123456), parsed.characters[2].deep)
        assertEquals(pack.characters[3].accent, parsed.characters[2].accent)
        assertEquals(pack.characters[3].motif, parsed.characters[2].motif)

        val crowd = ThemePacks.parse("""{"characters":[${(1..20).joinToString(",") { """{"name":"C$it"}""" }}]}""")
        assertEquals(ThemePacks.MAX_CHARACTERS, crowd.characters.size)

        for (bad in listOf("", "not json", """{"characters":[]}""", """{"name":"Empty"}""")) {
            try {
                ThemePacks.parse(bad)
                fail("$bad should not be accepted")
            } catch (expected: IllegalArgumentException) {
            }
        }
    }

    @Test
    fun `colours are read from hex`() {
        assertEquals(Color(0xFFF4D58D), ThemePacks.parseColor("#f4d58d"))
        assertEquals(Color(0xFFF4D58D), ThemePacks.parseColor(" #80F4D58D "))
        listOf(null, "", "#12345", "#GGGGGG", "red").forEach { assertNull(ThemePacks.parseColor(it)) }
    }

    @Test
    fun `cards take turns starting with the main character`() {
        val look = PackLook(pack, ThemePacks.lead(pack, "carlotta"))
        assertEquals(listOf("carlotta", "yinlin", "jinhsi", "changli"), (0..3).map { look.characterFor(it).id })
        assertEquals("jinhsi", ThemePacks.lead(pack, "someone-removed").id)
        assertEquals("jinhsi", ThemePacks.lead(pack, null).id)
    }

    @Test
    fun `the main character sets the colours`() {
        val dark = colorSchemeFor(AppThemeMode.DARK, null, pack.characters[0])
        assertEquals(pack.characters[0].accent, dark.primary)
        assertEquals(Color.Black, dark.background)
        assertEquals(pack.characters[0].deep, colorSchemeFor(AppThemeMode.LIGHT, null, pack.characters[0]).primary)
    }

    @Test
    fun `backup carries the theme pack and older ones still open`() {
        val entry = """"transactions":[{"id":"a","title":"Teh","amount":2.0,"category":"Food","date":"2026-12-20","method":"Cash"}]"""
        val bundle = Backups.parse("""{$entry,"themePackOn":true,"themePackLead":"yinlin"}""").getOrThrow()
        assertEquals(true, bundle.themePackOn)
        assertEquals("yinlin", bundle.themePackLead)
        assertNull(Backups.parse("{$entry}").getOrThrow().themePackOn)
    }
}
