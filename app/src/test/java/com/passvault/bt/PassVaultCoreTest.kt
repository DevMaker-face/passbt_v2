package com.passvault.bt

import com.passvault.bt.hid.AutoTypeParser
import com.passvault.bt.hid.AutoTypeStep
import com.passvault.bt.hid.HidDescriptors
import com.passvault.bt.hid.HidKeyboardMapper
import com.passvault.bt.hid.HidModifiers
import com.passvault.bt.hid.SpecialKeyCode
import com.passvault.bt.vault.Base32Decoder
import com.passvault.bt.vault.Entry
import com.passvault.bt.vault.EntryType
import com.passvault.bt.vault.ImportFormat
import com.passvault.bt.vault.KeyboardLayout
import com.passvault.bt.vault.OtpAuthMigrationDecoder
import com.passvault.bt.vault.Vault
import com.passvault.bt.vault.VaultImporters
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.util.Base64

class PassVaultCoreTest {

    @Test
    fun testOpenHidDescriptorLength() {
        assertEquals(161, HidDescriptors.COMPOSITE_REPORT_DESCRIPTOR.size)
    }

    @Test
    fun testBase32AndTotpGeneration() {
        val decoded = Base32Decoder.decode("JBSWY3DPEHPK3PXP")
        assertNotNull(decoded)
        assertArrayEquals(
            byteArrayOf(0x48, 0x65, 0x6C, 0x6C, 0x6F, 0x21, 0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte()),
            decoded
        )

        val entry = Entry(
            title = "GitHub",
            entryType = EntryType.TOTP,
            totpSecret = "JBSWY3DPEHPK3PXP"
        )
        // RFC 6238 test check at t = 59s -> counter = 1, SHA1
        val code = entry.generateTotp(nowMillis = 59_000L)
        assertNotNull(code)
        assertEquals(6, code!!.code.length)
        assertTrue(code.code.all { it.isDigit() })
    }

    @Test
    fun testAutoTypeParser() {
        val entry = Entry(
            title = "Bank",
            username = "alice",
            password = "s3cr3t!",
            totpSecret = "JBSWY3DPEHPK3PXP"
        )
        val steps = AutoTypeParser.parse("{USERNAME}{TAB}{PASSWORD}{DELAY:250}{ENTER}", entry)
        assertEquals(5, steps.size)
        assertEquals("alice", (steps[0] as AutoTypeStep.TypeText).text)
        assertEquals(SpecialKeyCode.TAB, (steps[1] as AutoTypeStep.PressSpecialKey).key)
        assertEquals("s3cr3t!", (steps[2] as AutoTypeStep.TypeText).text)
        assertEquals(250L, (steps[3] as AutoTypeStep.Delay).millis)
        assertEquals(SpecialKeyCode.ENTER, (steps[4] as AutoTypeStep.PressSpecialKey).key)
    }

    @Test
    fun testHidKeyMapper() {
        assertEquals(HidModifiers.NONE to 0x04, HidKeyboardMapper.charToHid('a'))
        assertEquals(HidModifiers.LEFT_SHIFT to 0x04, HidKeyboardMapper.charToHid('A'))
        assertEquals(HidModifiers.LEFT_SHIFT to 0x1E, HidKeyboardMapper.charToHid('!'))

        // Verify '@' across layouts (root cause of '@' typing as '"' on Spanish PCs)
        assertEquals(HidModifiers.LEFT_SHIFT to 0x1F, HidKeyboardMapper.charToHid('@', KeyboardLayout.US))
        assertEquals(HidModifiers.RIGHT_ALT to 0x1F, HidKeyboardMapper.charToHid('@', KeyboardLayout.ES_ES))
        assertEquals(HidModifiers.RIGHT_ALT to 0x14, HidKeyboardMapper.charToHid('@', KeyboardLayout.ES_LA))
        assertEquals(HidModifiers.LEFT_SHIFT to 0x34, HidKeyboardMapper.charToHid('@', KeyboardLayout.EN_GB))

        // Verify quotes, slash, hyphen, angle brackets on Spanish (ES-ES)
        assertEquals(HidModifiers.LEFT_SHIFT to 0x1F, HidKeyboardMapper.charToHid('"', KeyboardLayout.ES_ES))
        assertEquals(HidModifiers.LEFT_SHIFT to 0x24, HidKeyboardMapper.charToHid('/', KeyboardLayout.ES_ES))
        assertEquals(HidModifiers.NONE to 0x38, HidKeyboardMapper.charToHid('-', KeyboardLayout.ES_ES))
        assertEquals(HidModifiers.NONE to 0x64, HidKeyboardMapper.charToHid('<', KeyboardLayout.ES_ES))

        // Dead keys in ES-ES emit dead key + Space
        assertEquals(
            listOf(HidModifiers.LEFT_SHIFT to 0x2F, HidModifiers.NONE to SpecialKeyCode.SPACE.usageId),
            HidKeyboardMapper.charToHidSequence('^', KeyboardLayout.ES_ES)
        )
    }

    @Test
    fun testCsvAndBitwardenImporters() {
        val emptyVault = Vault(name = "Test")
        val csv = """
            title,username,password,url,notes,tags
            "Correo, Trabajo",user@corp.com,"p@ss,123",https://mail.corp.com,"Nota 1",work;email
        """.trimIndent()
        val (afterCsv, csvRes) = VaultImporters.importData(ImportFormat.CSV, csv.toByteArray(), emptyVault)
        assertEquals(1, csvRes.entriesImported)
        assertEquals("Correo, Trabajo", afterCsv.entries[0].title)
        assertEquals("p@ss,123", afterCsv.entries[0].password)
        assertEquals(listOf("work", "email"), afterCsv.entries[0].tags)

        val bitwardenJson = """
            {
              "folders": [{"id": "f1", "name": "Dev"}],
              "items": [
                {
                  "type": 1,
                  "folderId": "f1",
                  "name": "GitHub",
                  "login": {
                    "username": "dev1",
                    "password": "pw1",
                    "totp": "JBSWY3DPEHPK3PXP",
                    "uris": [{"uri": "https://github.com"}]
                  }
                }
              ]
            }
        """.trimIndent()
        val (afterBw, bwRes) = VaultImporters.importData(ImportFormat.BITWARDEN, bitwardenJson.toByteArray(), afterCsv)
        assertEquals(1, bwRes.entriesImported)
        assertEquals(1, bwRes.groupsCreated)
        assertEquals(2, afterBw.entries.size)
        assertEquals("https://github.com", afterBw.entries[1].url)
    }

    @Test
    fun testGoogleAuthMigrationAndStandardOtpUri() {
        val secretRaw = Base32Decoder.decode("JBSWY3DPEHPK3PXP")!!
        assertEquals("JBSWY3DPEHPK3PXP", Base32Decoder.encode(secretRaw))

        // Build valid Google Authenticator MigrationPayload protobuf with 2 TOTP accounts + 1 HOTP account
        fun lenField(fieldNum: Int, data: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            out.write((fieldNum shl 3) or 2)
            out.write(data.size)
            out.write(data)
            return out.toByteArray()
        }

        fun varintField(fieldNum: Int, value: Int): ByteArray =
            byteArrayOf(((fieldNum shl 3) or 0).toByte(), value.toByte())

        val otp1 = ByteArrayOutputStream().apply {
            write(lenField(1, secretRaw))
            write(lenField(2, "GitHub:dev@example.com".toByteArray(Charsets.UTF_8)))
            write(lenField(3, "GitHub".toByteArray(Charsets.UTF_8)))
            write(varintField(4, 1)) // SHA1
            write(varintField(5, 1)) // 6 digits
            write(varintField(6, 2)) // TOTP
        }.toByteArray()

        val secret2 = Base32Decoder.decode("GEZDGNBVGY3TQOJQ")!!
        val otp2 = ByteArrayOutputStream().apply {
            write(lenField(1, secret2))
            write(lenField(2, "alice@corp.com".toByteArray(Charsets.UTF_8)))
            write(lenField(3, "CorpVPN".toByteArray(Charsets.UTF_8)))
            write(varintField(4, 2)) // SHA256
            write(varintField(5, 2)) // 8 digits
            write(varintField(6, 2)) // TOTP
        }.toByteArray()

        val hotpSkipped = ByteArrayOutputStream().apply {
            write(lenField(1, secretRaw))
            write(lenField(2, "LegacyToken".toByteArray(Charsets.UTF_8)))
            write(varintField(6, 1)) // HOTP
        }.toByteArray()

        val payload = ByteArrayOutputStream().apply {
            write(lenField(1, otp1))
            write(lenField(1, otp2))
            write(lenField(1, hotpSkipped))
            write(varintField(2, 1)) // version
            write(varintField(3, 2)) // batch_size = 2
            write(varintField(4, 0)) // batch_index = 0
        }.toByteArray()

        val b64 = Base64.getEncoder().encodeToString(payload)
        val uri = "otpauth-migration://offline?data=${URLEncoder.encode(b64, "UTF-8")}"

        val preview = OtpAuthMigrationDecoder.parseQrContent(uri).getOrThrow()
        assertEquals(2, preview.batchSize)
        assertEquals(0, preview.batchIndex)
        assertEquals(1, preview.skippedHotpCount)
        assertEquals(2, preview.accounts.size)

        assertEquals("GitHub", preview.accounts[0].title)
        assertEquals("dev@example.com", preview.accounts[0].username)
        assertEquals("JBSWY3DPEHPK3PXP", preview.accounts[0].secretBase32)
        assertEquals("SHA1", preview.accounts[0].algorithm)
        assertEquals(6, preview.accounts[0].digits)

        assertEquals("CorpVPN", preview.accounts[1].title)
        assertEquals("alice@corp.com", preview.accounts[1].username)
        assertEquals("SHA256", preview.accounts[1].algorithm)
        assertEquals(8, preview.accounts[1].digits)

        // Merge into vault & verify duplicate prevention
        val initialVault = Vault(name = "Test")
        val (mergedVault, res1) = OtpAuthMigrationDecoder.mergeIntoVault(preview.accounts, initialVault)
        assertEquals(2, res1.entriesImported)
        assertEquals(2, mergedVault.entries.size)
        assertNotNull(mergedVault.entries[0].generateTotp(59_000L))

        val (_, res2) = OtpAuthMigrationDecoder.mergeIntoVault(preview.accounts, mergedVault)
        assertEquals(0, res2.entriesImported)
        assertEquals(2, res2.entriesSkipped)

        // Also test standard otpauth://totp QR URI
        val stdPreview = OtpAuthMigrationDecoder.parseQrContent(
            "otpauth://totp/Cloudflare:ops@site.io?secret=JBSWY3DPEHPK3PXP&issuer=Cloudflare&digits=6&period=30"
        ).getOrThrow()
        assertEquals(1, stdPreview.accounts.size)
        assertEquals("Cloudflare", stdPreview.accounts[0].title)
        assertEquals("ops@site.io", stdPreview.accounts[0].username)
    }
}
