package dev.arcpane.files.vfs.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class SrvSvcNdrCodecTest {
    private fun writeUtf16String(buf: ByteBuffer, text: String) {
        val rem = buf.position() % 4
        if (rem != 0) repeat(4 - rem) { buf.put(0) }
        val z = text + "\u0000"
        val raw = z.toByteArray(Charsets.UTF_16LE)
        buf.putInt(z.length) // MaxCount
        buf.putInt(0) // Offset
        buf.putInt(z.length) // ActualCount
        buf.put(raw)
        val rem2 = buf.position() % 4
        if (rem2 != 0) repeat(4 - rem2) { buf.put(0) }
    }

    @Test
    fun buildsValidBindAndRequestAndParsesLevel1Shares() {
        val bind = SrvSvcNdrCodec.buildBindPdu(1)
        assertEquals(72, bind.size)
        assertEquals(5, bind[0].toInt())
        assertEquals(11, bind[2].toInt())

        val fakeBindAck = ByteArray(32).apply {
            this[0] = 5
            this[2] = 12
        }
        assertTrue(SrvSvcNdrCodec.isValidBindAck(fakeBindAck))
        assertFalse(SrvSvcNdrCodec.isValidBindAck(bind))

        val req = SrvSvcNdrCodec.buildNetShareEnumRequestPdu(2, "192.168.1.10")
        assertEquals(0, req[2].toInt()) // REQUEST
        assertTrue(SrvSvcNdrCodec.isLastFragment(req))

        // Build golden NetrShareEnum Level 1 stub response with 2 shares: Public (disk) and IPC$ (special)
        val stub = ByteBuffer.allocate(512).order(ByteOrder.LITTLE_ENDIAN)
        stub.putInt(1) // level
        stub.putInt(1) // switch
        stub.putInt(0x00020004) // container ref
        stub.putInt(2) // EntriesRead
        stub.putInt(0x00020008) // array ref
        stub.putInt(2) // MaxCount
        // Row 0: Public
        stub.putInt(0x0002000C) // name ref
        stub.putInt(SmbShareInfo.STYPE_DISKTREE)
        stub.putInt(0x00020010) // remark ref
        // Row 1: IPC$
        stub.putInt(0x00020014)
        stub.putInt(SmbShareInfo.STYPE_SPECIAL or 3)
        stub.putInt(0x00020018)

        writeUtf16String(stub, "Public")
        writeUtf16String(stub, "NAS Media")
        writeUtf16String(stub, "IPC$")
        writeUtf16String(stub, "Remote IPC")

        val stubBytes = ByteArray(stub.position()).also {
            stub.flip()
            stub.get(it)
        }
        val shares = SrvSvcNdrCodec.parseNetShareEnumLevel1Stub(stubBytes)
        assertEquals(2, shares.size)
        assertEquals("Public", shares[0].name)
        assertEquals("NAS Media", shares[0].remark)
        assertTrue(shares[0].isDiskShare)
        assertFalse(shares[0].isHiddenOrSpecial)
        assertEquals("IPC$", shares[1].name)
        assertTrue(shares[1].isHiddenOrSpecial)
    }
}
