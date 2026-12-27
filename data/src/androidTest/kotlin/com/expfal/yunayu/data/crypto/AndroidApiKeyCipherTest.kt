package com.expfal.yunayu.data.crypto

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** [AndroidApiKeyCipher] 的设备端测试（真实 AndroidKeyStore AES-GCM 与 Base64）。 */
@RunWith(AndroidJUnit4::class)
class AndroidApiKeyCipherTest {

    private val cipher = AndroidApiKeyCipher()

    @Test
    fun roundTrip_encryptsWithPrefixAndDecryptsBack() {
        val plain = "sk-yunayu-test-123456"
        val encrypted = cipher.encrypt(plain)

        assertTrue(cipher.isEncrypted(encrypted))
        assertNotEquals(plain, encrypted)
        assertEquals(plain, cipher.decrypt(encrypted))
    }

    @Test
    fun emptyAndPlaintextInputs_behaveSafely() {
        assertEquals("", cipher.encrypt(""))
        assertEquals("", cipher.decrypt(""))
        assertFalse(cipher.isEncrypted("sk-legacy-plain"))
        assertEquals("sk-legacy-plain", cipher.decrypt("sk-legacy-plain"))
    }

    @Test
    fun corruptedCiphertext_throws() {
        assertThrows(Exception::class.java) {
            cipher.decrypt("enc:v1:AAAA")
        }
    }
}
