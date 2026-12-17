package io.github.nagelp.phonetrackviewer.api

import kotlin.test.Test
import kotlin.test.assertEquals

class ParsingTest {
    @Test
    fun serverUrlIsNormalized() {
        assertEquals("https://cloud.example.org", normalizeServerUrl(" cloud.example.org/ "))
        assertEquals("https://cloud.example.org/nc", normalizeServerUrl("https://cloud.example.org/nc/index.php/"))
        assertEquals("http://192.168.1.2", normalizeServerUrl("http://192.168.1.2"))
    }

    @Test
    fun sessionsAreParsedAndTokensIgnored() {
        val json = """
            {
              "7": {"id": 7, "name": "Phone 2024", "token": "secret", "publicviewtoken": "secret",
                    "devices": {"12": {"id": 12, "name": "pixel", "alias": "", "color": "#00ff00", "enabled": 1}}},
              "3": {"id": "3", "name": "empty session", "devices": []}
            }
        """
        val sessions = parseSessions(json)
        assertEquals(listOf("empty session", "Phone 2024"), sessions.map { it.name })
        assertEquals(emptyList(), sessions[0].devices)
        assertEquals(TrackDevice(sessionId = "7", id = "12", name = "pixel", color = "#00ff00"), sessions[1].devices.single())
        // Nothing secret ends up in the model.
        assertEquals(false, sessions.toString().contains("secret"))
    }

    @Test
    fun pointsAcceptNumbersAndStrings() {
        val json = """[
            {"id": 1, "timestamp": 1700000000, "lat": 50.1, "lon": 10.5, "speed": null},
            {"id": "2", "timestamp": "1700000060", "lat": "50.2", "lon": "10.6"},
            {"id": 3, "timestamp": 1700000120, "lat": null, "lon": 11.7}
        ]"""
        assertEquals(
            listOf(TrackPoint(1, 1700000000, 50.1, 10.5), TrackPoint(2, 1700000060, 50.2, 10.6)),
            parsePoints(json),
        )
    }
}
