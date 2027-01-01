package com.example.localpilot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommandMatcherTest {

    @Test
    fun torch() {
        listOf(
            "turn on flash", "Turn on the flashlight.", "turn the torch on", "torch on",
            "can you please switch on the flash light?", "torch on karo", "enable flashlight",
            "hey pilot, turn on the torch"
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
            "call me Sam", "call of duty tips", "call Riya on WhatsApp", "who invented the torch", "tell me a joke",
            "how do I open YouTube", "search for the meaning of life", ""
        ).forEach { assertNull(it, CommandMatcher.match(it)) }
    }

    @Test
    fun call() {
        mapOf(
            "call Kala Ayush new" to "Kala Ayush new", "Call mum now" to "mum",
            "make a call to Ayush" to "Ayush", "Ayush ko call karo" to "Ayush",
            "dial 98765 43210" to "98765 43210"
        ).forEach { (said, to) -> assertEquals(DeviceAction.Call(to), CommandMatcher.match(said)) }
    }

    @Test
    fun whatsApp() {
        listOf(
            "open WhatsApp and search for Jaanvi Khetri and message her hi",
            "open WhatsApp and message Jaanvi Khetri saying hi",
            "open WhatsApp and send hi to Jaanvi Khetri",
            "message Jaanvi Khetri on WhatsApp saying hi",
            "send hi to Jaanvi Khetri on WhatsApp",
            "send hi on WhatsApp to Jaanvi Khetri",
            "send a WhatsApp message to Jaanvi Khetri saying hi",
            "message Jaanvi Khetri saying hi"
        ).forEach {
            assertEquals(it, DeviceAction.WhatsApp("Jaanvi Khetri", "hi"), CommandMatcher.match(it))
        }

        listOf("open WhatsApp and message Jaanvi Khetri hi", "message Jaanvi Khetri hi on WhatsApp")
            .forEach {
                assertEquals(it, DeviceAction.WhatsApp("Jaanvi Khetri hi", null), CommandMatcher.match(it))
            }
    }

    @Test
    fun confirmingACall() {
        listOf("Yes.", "okay", "haan").forEach { assertEquals(it, true, CommandMatcher.yesOrNo(it)) }
        listOf("No", "cancel", "nahi").forEach { assertEquals(it, false, CommandMatcher.yesOrNo(it)) }
        assertNull(CommandMatcher.yesOrNo("yesterday was fun"))
    }

    @Test
    fun contactNames() {
        val names = listOf("Kala Ayush New", "Ayush Office", "Jaanvi Khetri", "Mum")
        assertEquals(listOf("Kala Ayush New"), matchNames("Kala Ayush new", names))
        assertEquals(listOf("Jaanvi Khetri"), matchNames("Janvi Khatri", names))
        assertEquals(listOf("Kala Ayush New", "Ayush Office"), matchNames("Ayush", names))
        assertEquals(emptyList<String>(), matchNames("Rahul", names))
        assertEquals(listOf("Jaanvi Khetri") to "hi", splitNameAndMessage("Jaanvi Khetri hi", names))
        assertEquals(listOf("Jaanvi Khetri") to "see you", splitNameAndMessage("Janvi see you", names))
        assertEquals(listOf("Mum") to "", splitNameAndMessage("mum", names))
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
