package net.controlfix.cmptemplate.feature.backup.domain

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Runs in the module's androidHostTest / jvmTest with the real JCA crypto (AndroidBackupCrypto is plain JCA,
 * copy it to the test source set or move it to a jvm-shared source set). Iterations are lowered through the
 * wrapKey parameter so the suite stays fast; the floor test uses the real constant.
 */
class BackupCodecTest {
    private val crypto: BackupCrypto = JcaBackupCrypto()
    private val app = "net.controlfix.example"
    private val fast = BackupCodec.MIN_ITERATIONS

    private fun file(password: String = "correct horse battery", payload: ByteArray = "{\"schema\":1,\"parts\":{}}".encodeToByteArray()): Pair<ByteArray, ByteArray> {
        val dek = BackupCodec.newContentKey(crypto)
        val wrap = BackupCodec.wrapKey(crypto, dek, password, app, fast)
        return dek to BackupCodec.encode(crypto, dek, wrap, "kid1", app, 1, "android", 1_700_000_000_000, payload)
    }

    @Test fun roundTripWithPassword() {
        val (_, bytes) = file()
        val h = assertIs<HeaderResult.Ok>(BackupCodec.readHeader(bytes, app))
        val dek = assertNotNull(BackupCodec.unwrapKey(crypto, h.header.wrap, "correct horse battery", app))
        assertEquals("{\"schema\":1,\"parts\":{}}", BackupCodec.decrypt(crypto, dek, bytes, h)?.decodeToString())
    }

    @Test fun wrongPasswordGivesNull() {
        val (_, bytes) = file()
        val h = assertIs<HeaderResult.Ok>(BackupCodec.readHeader(bytes, app))
        assertNull(BackupCodec.unwrapKey(crypto, h.header.wrap, "wrong password!", app))
    }

    @Test fun changedHeaderByteFailsBody() {
        val (dek, bytes) = file()
        val tampered = bytes.copyOf().also { it[20] = (it[20].toInt() xor 1).toByte() }
        val h = BackupCodec.readHeader(tampered, app)
        if (h is HeaderResult.Ok) assertNull(BackupCodec.decrypt(crypto, dek, tampered, h))
    }

    @Test fun changedBodyByteFails() {
        val (dek, bytes) = file()
        val tampered = bytes.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        val h = assertIs<HeaderResult.Ok>(BackupCodec.readHeader(tampered, app))
        assertNull(BackupCodec.decrypt(crypto, dek, tampered, h))
    }

    @Test fun otherAppIsBroken() {
        val (_, bytes) = file()
        assertEquals(HeaderResult.Broken, BackupCodec.readHeader(bytes, "net.controlfix.other"))
    }

    @Test fun wrapFromOtherAppDoesNotOpen() {
        val dek = BackupCodec.newContentKey(crypto)
        val wrap = BackupCodec.wrapKey(crypto, dek, "same password 123", "net.controlfix.other", fast)
        assertNull(BackupCodec.unwrapKey(crypto, wrap, "same password 123", app))
    }

    @Test fun iterationsBelowFloorOrAboveCapRefused() {
        val dek = BackupCodec.newContentKey(crypto)
        val wrap = BackupCodec.wrapKey(crypto, dek, "pw pw pw pw pw", app, fast)
        assertNull(BackupCodec.unwrapKey(crypto, wrap.copy(kdf = wrap.kdf.copy(iter = BackupCodec.MIN_ITERATIONS - 1)), "pw pw pw pw pw", app))
        assertNull(BackupCodec.unwrapKey(crypto, wrap.copy(kdf = wrap.kdf.copy(iter = BackupCodec.MAX_ITERATIONS + 1)), "pw pw pw pw pw", app))
        assertNull(BackupCodec.unwrapKey(crypto, wrap.copy(kdf = wrap.kdf.copy(alg = "MD5")), "pw pw pw pw pw", app))
    }

    @Test fun newerFormatIsReported() {
        val (_, bytes) = file()
        val text = bytes.decodeToString()
        val newer = text.replace("\"fmt\":1", "\"fmt\":2").encodeToByteArray()
        assertEquals(HeaderResult.Newer, BackupCodec.readHeader(newer, app))
    }

    @Test fun garbageAndTruncatedAreBroken() {
        assertEquals(HeaderResult.Broken, BackupCodec.readHeader(ByteArray(3), app))
        assertEquals(HeaderResult.Broken, BackupCodec.readHeader("CFBK\u007fÿÿÿ".encodeToByteArray(), app))
        val (_, bytes) = file()
        assertEquals(HeaderResult.Broken, BackupCodec.readHeader(bytes.copyOf(40), app))
    }

    @Test fun unicodePasswordNormalised() {
        // "é" precomposed vs "e" + combining accent: NFC makes them the same key on every platform.
        val dek = BackupCodec.newContentKey(crypto)
        val wrap = BackupCodec.wrapKey(crypto, dek, "café café café", app, fast)
        assertContentEquals(dek, BackupCodec.unwrapKey(crypto, wrap, "café café café", app))
    }

    /** Fixed vector: proves the iOS bridge derives the same key. Run the same input in the iOS test. */
    @Test fun pbkdf2KnownAnswer() {
        fun hex(b: ByteArray) = b.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
        assertEquals("120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b", hex(crypto.pbkdf2("password", "salt".encodeToByteArray(), 1)))
        assertEquals("c5e478d59288c841aa530db6845c4c8d962893a001ce4e11a4963873aa98134a", hex(crypto.pbkdf2("password", "salt".encodeToByteArray(), 4096)))
    }
}
