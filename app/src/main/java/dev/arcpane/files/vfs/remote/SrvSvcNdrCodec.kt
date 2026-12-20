package dev.arcpane.files.vfs.remote

import java.nio.ByteBuffer
import java.nio.ByteOrder

data class SmbShareInfo(
    val name: String,
    val type: Int,
    val remark: String
) {
    val isDiskShare: Boolean
        get() = (type and 0x03) == STYPE_DISKTREE

    val isHiddenOrSpecial: Boolean
        get() = name.endsWith("$") || (type and STYPE_SPECIAL) != 0

    companion object {
        const val STYPE_DISKTREE = 0x00000000
        const val STYPE_SPECIAL = 0x80000000.toInt()
    }
}

/**
 * Pure Kotlin DCE/RPC v5.0 + NDR20 codec for MS-SRVS `NetrShareEnum` (Level 1, opnum 15)
 * over the SMB `\pipe\srvsvc` named pipe. Zero extra third-party dependencies.
 */
object SrvSvcNdrCodec {
    private const val RPC_VERSION: Byte = 5
    private const val RPC_MINOR: Byte = 0
    private const val PTYPE_REQUEST: Byte = 0
    private const val PTYPE_RESPONSE: Byte = 2
    private const val PTYPE_BIND: Byte = 11
    private const val PTYPE_BIND_ACK: Byte = 12
    const val PFC_FIRST_FRAG: Int = 0x01
    const val PFC_LAST_FRAG: Int = 0x02

    // SRVSVC UUID: 4b324fc8-1670-01d3-1278-5a47bf6ee188 v3.0 (mixed-endian wire format)
    private val SRVSVC_UUID = byteArrayOf(
        0xc8.toByte(), 0x4f, 0x32, 0x4b,
        0x70, 0x16,
        0xd3.toByte(), 0x01,
        0x12, 0x78,
        0x5a, 0x47, 0xbf.toByte(), 0x6e, 0xe1.toByte(), 0x88.toByte()
    )

    // NDR20 Transfer Syntax UUID: 8a885d04-1ceb-11c9-9fe8-08002b104860 v2.0
    private val NDR20_UUID = byteArrayOf(
        0x04, 0x5d, 0x88.toByte(), 0x8a.toByte(),
        0xeb.toByte(), 0x1c,
        0xc9.toByte(), 0x11,
        0x9f.toByte(), 0xe8.toByte(),
        0x08, 0x00, 0x2b, 0x10, 0x48, 0x60
    )

    fun buildBindPdu(callId: Int = 1): ByteArray {
        val buf = ByteBuffer.allocate(72).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(RPC_VERSION)
        buf.put(RPC_MINOR)
        buf.put(PTYPE_BIND)
        buf.put((PFC_FIRST_FRAG or PFC_LAST_FRAG).toByte())
        buf.putInt(0x00000010) // Little-endian ASCII IEEE data rep
        buf.putShort(72) // frag_length
        buf.putShort(0) // auth_length
        buf.putInt(callId)
        buf.putShort(4280) // max_xmit_frag
        buf.putShort(4280) // max_recv_frag
        buf.putInt(0) // assoc_group_id
        buf.put(1) // p_context_elem.n_context_elem
        buf.put(0); buf.putShort(0) // reserved
        buf.putShort(0) // context_id
        buf.put(1) // n_transfer_syn
        buf.put(0) // reserved
        buf.put(SRVSVC_UUID)
        buf.putShort(3); buf.putShort(0) // srvsvc v3.0
        buf.put(NDR20_UUID)
        buf.putInt(2) // NDR v2.0
        return buf.array()
    }

    fun isValidBindAck(pdu: ByteArray): Boolean {
        if (pdu.size < 24) return false
        return pdu[0] == RPC_VERSION && pdu[2] == PTYPE_BIND_ACK
    }

    fun buildNetShareEnumRequestPdu(callId: Int, serverName: String): ByteArray {
        val stub = ByteBuffer.allocate(256).order(ByteOrder.LITTLE_ENDIAN)
        // ServerUnc unique pointer referent + conformant varying UTF-16LE string
        val unc = "\\\\$serverName\u0000"
        val utf16 = unc.toByteArray(Charsets.UTF_16LE)
        val charCount = unc.length
        stub.putInt(0x00020000) // ServerUnc referent id
        stub.putInt(charCount) // MaxCount
        stub.putInt(0) // Offset
        stub.putInt(charCount) // ActualCount
        stub.put(utf16)
        align4(stub)

        // InfoStruct: Level = 1, Switch = 1, SHARE_INFO_1_CONTAINER referent -> EntriesRead=0, Buffer=null
        stub.putInt(1) // Level
        stub.putInt(1) // Switch
        stub.putInt(0x00020004) // Container referent id
        stub.putInt(0) // EntriesRead
        stub.putInt(0) // Buffer NULL

        // PreferedMaximumLength
        stub.putInt(-1) // 0xFFFFFFFF
        // ResumeHandle referent -> 0
        stub.putInt(0x00020008)
        stub.putInt(0)

        val stubLen = stub.position()
        val stubBytes = ByteArray(stubLen).also {
            stub.flip()
            stub.get(it)
        }

        val headerLen = 24
        val pdu = ByteBuffer.allocate(headerLen + stubLen).order(ByteOrder.LITTLE_ENDIAN)
        pdu.put(RPC_VERSION)
        pdu.put(RPC_MINOR)
        pdu.put(PTYPE_REQUEST)
        pdu.put((PFC_FIRST_FRAG or PFC_LAST_FRAG).toByte())
        pdu.putInt(0x00000010)
        pdu.putShort((headerLen + stubLen).toShort())
        pdu.putShort(0) // auth_length
        pdu.putInt(callId)
        pdu.putInt(stubLen) // alloc_hint
        pdu.putShort(0) // p_cont_id
        pdu.putShort(15) // opnum: NetrShareEnum
        pdu.put(stubBytes)
        return pdu.array()
    }

    fun isLastFragment(pdu: ByteArray): Boolean {
        if (pdu.size < 4) return true
        return (pdu[3].toInt() and PFC_LAST_FRAG) != 0
    }

    fun extractResponseStub(pdu: ByteArray): ByteArray {
        if (pdu.size < 24 || pdu[2] != PTYPE_RESPONSE) return ByteArray(0)
        val bb = ByteBuffer.wrap(pdu).order(ByteOrder.LITTLE_ENDIAN)
        val fragLen = bb.getShort(8).toInt() and 0xFFFF
        val authLen = bb.getShort(10).toInt() and 0xFFFF
        val end = minOf(pdu.size, fragLen - authLen)
        return if (end > 24) pdu.copyOfRange(24, end) else ByteArray(0)
    }

    /**
     * Parses NDR20-encoded `NetrShareEnum` Level 1 response stub payload into [SmbShareInfo] entries.
     */
    fun parseNetShareEnumLevel1Stub(stub: ByteArray): List<SmbShareInfo> {
        if (stub.size < 24) return emptyList()
        val buf = ByteBuffer.wrap(stub).order(ByteOrder.LITTLE_ENDIAN)

        buf.int // level echo (expect 1)
        buf.int // switch echo (expect 1)
        val containerRef = buf.int
        if (containerRef == 0) return emptyList()

        val entriesRead = buf.int
        val arrayRef = buf.int
        if (entriesRead <= 0 || arrayRef == 0 || entriesRead > 4096) return emptyList()

        val maxCount = buf.int
        if (maxCount < entriesRead) return emptyList()

        data class RawRow(val nameRef: Int, val type: Int, val remarkRef: Int)
        val rows = ArrayList<RawRow>(entriesRead)
        for (i in 0 until entriesRead) {
            if (buf.remaining() < 12) return emptyList()
            rows += RawRow(
                nameRef = buf.int,
                type = buf.int,
                remarkRef = buf.int
            )
        }

        val result = ArrayList<SmbShareInfo>(entriesRead)
        for (row in rows) {
            val name = if (row.nameRef != 0) readConformantVaryingUtf16(buf) else ""
            val remark = if (row.remarkRef != 0) readConformantVaryingUtf16(buf) else ""
            if (name.isNotEmpty()) {
                result += SmbShareInfo(name = name, type = row.type, remark = remark)
            }
        }
        return result
    }

    private fun readConformantVaryingUtf16(buf: ByteBuffer): String {
        align4Read(buf)
        if (buf.remaining() < 12) return ""
        buf.int // maxCount
        val offset = buf.int
        val actualCount = buf.int
        if (actualCount <= 0 || actualCount > 16384) return ""
        val byteCount = actualCount * 2
        if (buf.remaining() < byteCount) return ""
        val bytes = ByteArray(byteCount)
        buf.get(bytes)
        align4Read(buf)
        val full = String(bytes, Charsets.UTF_16LE)
        val trimmed = if (offset in full.indices) full.substring(offset) else full
        return trimmed.trimEnd('\u0000')
    }

    private fun align4(buf: ByteBuffer) {
        val rem = buf.position() % 4
        if (rem != 0) {
            repeat(4 - rem) { buf.put(0) }
        }
    }

    private fun align4Read(buf: ByteBuffer) {
        val rem = buf.position() % 4
        if (rem != 0) {
            val skip = minOf(4 - rem, buf.remaining())
            buf.position(buf.position() + skip)
        }
    }
}
