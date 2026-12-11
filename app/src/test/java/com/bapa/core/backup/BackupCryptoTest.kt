package com.bapa.core.backup
import org.junit.Test
import org.junit.Assert.*
class BackupCryptoTest {
    private val password = "synthetic-password-123".toCharArray()
    private val data = "synthetic financial records".toByteArray()
    @Test fun roundTrip() { assertArrayEquals(data,BackupCrypto.decrypt(BackupCrypto.encrypt(data,password),password)) }
    @Test fun randomSaltAndNonce() { assertFalse(BackupCrypto.encrypt(data,password).contentEquals(BackupCrypto.encrypt(data,password))) }
    @Test fun wrongPassword() { reject { BackupCrypto.decrypt(BackupCrypto.encrypt(data,password),"incorrect-password".toCharArray()) } }
    @Test fun tampering() { val b=BackupCrypto.encrypt(data,password); b[b.lastIndex]=(b.last().toInt() xor 1).toByte(); reject { BackupCrypto.decrypt(b,password) } }
    @Test fun truncated() { reject { BackupCrypto.decrypt(BackupCrypto.encrypt(data,password).copyOf(20),password) } }
    @Test fun shortPassword() { reject { BackupCrypto.encrypt(data,"short".toCharArray()) } }
    private fun reject(action: () -> Unit) { try { action(); fail("Expected rejection") } catch(e: Exception) { } }
}
