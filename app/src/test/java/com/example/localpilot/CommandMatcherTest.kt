package com.example.localpilot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommandMatcherTest {

    @Test
    fun torch() {
        listOf(
            "turn on flash", "Turn on the flashlight.", "turn the torch on", "torch on",
            "can you please switch on the flash light?", "torch on karo", "enable flashlight"
        ).forEach { assertEquals(it, DeviceAction.Torch(true), CommandMatcher.match(it)) }

        listOf("turn off the torch", "flash off", "switch flashlight off please")
            .forEach { assertEquals(it, DeviceAction.Torch(false), CommandMatcher.match(it)) }
    }

    @Test
    fun youTubeSearch() {
        listOf(
            "open yt and search Arijit Singh songs", "Open YouTube and search for Arijit Singh songs",
            "open YouTube and then play Arijit Singh songs", "search Arijit Singh songs on YouTube",
            "play Arijit Singh songs on yt", "search YouTube for Arijit Singh songs",
            "search on youtube Arijit Singh songs", "youtube search Arijit Singh songs"
        ).forEach {
            assertEquals(it, DeviceAction.YouTubeSearch("Arijit Singh songs"), CommandMatcher.match(it))
        }
    }

    @Test
    fun openApp() {
        assertEquals(DeviceAction.OpenApp("YouTube"), CommandMatcher.match("open YouTube"))
        assertEquals(DeviceAction.OpenApp("WhatsApp"), CommandMatcher.match("Open the WhatsApp app please"))
        assertEquals(DeviceAction.OpenApp("Google Maps"), CommandMatcher.match("launch Google Maps"))
    }

    @Test
    fun normalQuestionsGoToTheModel() {
        listOf(
            "how does a flashlight work", "what is youtube", "open a bank account",
            "open WhatsApp and message mum", "who invented the torch", "tell me a joke",
            "how do I open YouTube", "search for the meaning of life", ""
        ).forEach { assertNull(it, CommandMatcher.match(it)) }
    }

    @Test
    fun appLabels() {
        val labels = listOf("YouTube Music", "YouTube", "Maps", "WhatsApp Business", "WhatsApp", "Instagram")
        assertEquals("YouTube", bestAppLabel("yt", labels))
        assertEquals("WhatsApp", bestAppLabel("whats app", labels))
        assertEquals("Maps", bestAppLabel("Google Maps", labels))
        assertEquals("Instagram", bestAppLabel("insta", labels))
        assertNull(bestAppLabel("Netflix", labels))
    }
}
