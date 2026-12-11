package com.bapa.core.backup

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object BackupCrypto {
    const val MAX_BYTES = 32 * 1024 * 1024
    private val magic = "BAPA0001".toByteArray(Charsets.US_ASCII)
    private const val HEADER = 36
    private fun cipher(password: CharArray, header: ByteArray, mode: Int): Cipher {
        require(password.size in 12..256) { "Use a password of 12–256 characters." }
        val spec = PBEKeySpec(password, header.copyOfRange(8,24), 600000, 256)
        val key = try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
        return try { Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key,"AES"), GCMParameterSpec(128,header.copyOfRange(24,36)))
            updateAAD(header)
        } } finally { key.fill(0) }
    }
    fun encrypt(data: ByteArray, password: CharArray): ByteArray {
        require(data.size <= MAX_BYTES - HEADER - 16)
        val header = ByteArray(HEADER).also { SecureRandom().nextBytes(it); magic.copyInto(it) }
        return header + cipher(password,header,Cipher.ENCRYPT_MODE).doFinal(data)
    }
    fun decrypt(data: ByteArray, password: CharArray): ByteArray {
        require(data.size in (HEADER+16)..MAX_BYTES && data.copyOfRange(0,8).contentEquals(magic)) { "Unsupported backup format." }
        return cipher(password,data.copyOfRange(0,HEADER),Cipher.DECRYPT_MODE).doFinal(data,HEADER,data.size-HEADER)
    }
}
