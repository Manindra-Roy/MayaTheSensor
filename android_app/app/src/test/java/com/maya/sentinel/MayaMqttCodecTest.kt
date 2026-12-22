package com.maya.sentinel

import com.maya.sentinel.data.MayaMqttCodec
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

class MayaMqttCodecTest {
    @Test
    fun encodeConnectPacket_producesValidMqtt311Connect() {
        val pkt = MayaMqttCodec.encodeConnectPacket("maya-test-12", keepAliveSec = 30)
        assertEquals(0x10, pkt[0].toInt() and 0xFF)
        val (remLen, lenBytes) = MayaMqttCodec.decodeRemainingLength(pkt, 1)
        assertEquals(pkt.size - 1 - lenBytes, remLen)
        val start = 1 + lenBytes
        // "MQTT"
        assertEquals(0x00, pkt[start].toInt() and 0xFF)
        assertEquals(0x04, pkt[start + 1].toInt() and 0xFF)
        assertEquals("MQTT", String(pkt, start + 2, 4, StandardCharsets.UTF_8))
        assertEquals(4, pkt[start + 6].toInt() and 0xFF) // protocol level 3.1.1
        assertEquals(0x02, pkt[start + 7].toInt() and 0xFF) // clean session
        assertEquals(30, ((pkt[start + 8].toInt() and 0xFF) shl 8) or (pkt[start + 9].toInt() and 0xFF))
    }

    @Test
    fun encodeSubscribePacket_producesValidSubscribeHeader() {
        val pkt = MayaMqttCodec.encodeSubscribePacket(packetId = 258, topic = "maya/test/telemetry")
        assertEquals(0x82, pkt[0].toInt() and 0xFF)
        val (remLen, lenBytes) = MayaMqttCodec.decodeRemainingLength(pkt, 1)
        assertEquals(pkt.size - 1 - lenBytes, remLen)
        val start = 1 + lenBytes
        assertEquals(258, ((pkt[start].toInt() and 0xFF) shl 8) or (pkt[start + 1].toInt() and 0xFF))
        assertEquals(0x00, pkt[pkt.size - 1].toInt() and 0xFF)
    }

    @Test
    fun publishAndExtract_roundtripsShortLongAndConcatenatedFrames() {
        val shortPayload = """{"airTemp":25.4,"comfort":91}"""
        val longPayload = """{"insight":"${"A".repeat(260)}","comfort":88}"""

        val p1 = MayaMqttCodec.encodePublishPacket("maya/id/telemetry", shortPayload)
        val p2 = MayaMqttCodec.encodePublishPacket("maya/id/telemetry", longPayload)

        val combined = ByteArrayOutputStream().apply {
            write(p1)
            write(p2)
        }.toByteArray()

        val extracted = MayaMqttCodec.extractPublishPayloads(combined)
        assertEquals(listOf(shortPayload, longPayload), extracted)
    }

    @Test
    fun extractPublishPayloads_handlesQos1PacketIdSkipping() {
        val topic = "t/1".toByteArray(StandardCharsets.UTF_8)
        val msg = "hello".toByteArray(StandardCharsets.UTF_8)
        val body = ByteArrayOutputStream().apply {
            write(0)
            write(topic.size)
            write(topic)
            // 2-byte QoS1 packet id
            write(0x00)
            write(0x2A)
            write(msg)
        }.toByteArray()
        val packet = ByteArrayOutputStream().apply {
            write(0x32) // PUBLISH QoS 1
            write(body.size)
            write(body)
        }.toByteArray()

        val extracted = MayaMqttCodec.extractPublishPayloads(packet)
        assertEquals(listOf("hello"), extracted)
    }

    @Test
    fun buildCommandJson_escapesQuotesAndBackslashes() {
        val jsonStr = MayaMqttCodec.buildCommandJson("""say"hi""", """a\b"c""")
        val parsed = JSONObject(jsonStr)
        assertEquals("""say"hi""", parsed.getString("cmd"))
        assertEquals("""a\b"c""", parsed.getString("val"))
        assertTrue(jsonStr.startsWith("{"))
    }
}
