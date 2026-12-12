package com.afilishop.app.data

import org.junit.Assert.*
import org.junit.Test
import java.io.DataOutputStream
import java.io.File

class VapMetadataTest {
    private fun fixture(config: String?): File = File.createTempFile("vap-test", ".mp4").apply {
        DataOutputStream(outputStream()).use { output ->
            fun box(type: String, payload: ByteArray) {
                output.writeInt(8 + payload.size)
                output.writeBytes(type)
                output.write(payload)
            }
            box("ftyp", byteArrayOf(0,0,0,0)); box("moov", byteArrayOf()); box("mdat", byteArrayOf(1))
            if (config != null) box("vapc", config.toByteArray())
        }
    }
    private val valid = """{"info":{"v":2,"isVapx":0,"orien":0,"w":720,"h":704,"videoW":1440,"videoH":704,"fps":30,"f":150,"rgbFrame":[0,0,720,704],"aFrame":[720,0,720,704]}}"""
    @Test fun readsSeparateAlphaAndRgb() {
        val f = fixture(valid)
        try { assertEquals(150, VapMetadata.read(f).frames) } finally { f.delete() }
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsNormalMp4() {
        val f = fixture(null)
        try { VapMetadata.read(f) } finally { f.delete() }
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsOverlappingRegions() {
        val f = fixture(valid.replace("[720,0,720,704]", "[700,0,720,704]"))
        try { VapMetadata.read(f) } finally { f.delete() }
    }
}
