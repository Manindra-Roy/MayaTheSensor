package com.maya.sentinel

import com.maya.sentinel.data.MayaPreferences
import org.junit.Assert.assertEquals
import org.junit.Test

class MayaPreferencesTest {
    @Test
    fun normalizeUrl_handlesBlankHostIpSlashesAndHttps() {
        assertEquals(MayaPreferences.DEFAULT_DEVICE_URL, MayaPreferences.normalizeUrl(""))
        assertEquals(MayaPreferences.DEFAULT_DEVICE_URL, MayaPreferences.normalizeUrl("   "))
        assertEquals("http://maya.local", MayaPreferences.normalizeUrl("maya.local"))
        assertEquals("http://192.168.1.42", MayaPreferences.normalizeUrl("192.168.1.42"))
        assertEquals("http://192.168.1.42", MayaPreferences.normalizeUrl("http://192.168.1.42///"))
        assertEquals("https://maya.example.com", MayaPreferences.normalizeUrl("https://maya.example.com/"))
    }
}
