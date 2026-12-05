package com.agnoton.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import androidx.datastore.dataStore
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

val Context.foundationStore by dataStore(
    fileName = "foundation.v1.enc",
    serializer = EncryptedData(FoundationState(), FoundationState.serializer(), "foundation", FOUNDATION_FILE_LIMIT),
)

internal val Context.boardStore by dataStore(
    fileName = "boards.v1.enc",
    serializer = EncryptedData(BoardLibrary(), BoardLibrary.serializer(), "boards", BOARD_FILE_LIMIT),
)

internal class EncryptedData<T>(
    override val defaultValue: T,
    private val serializer: KSerializer<T>,
    store: String,
    private val fileLimit: Int,
) : Serializer<T> {
    private val json = Json { ignoreUnknownKeys = true }
    private val associatedData = "Agnoton $store v1".encodeToByteArray()
    private val keyAlias = "agnoton.$store.v1"
    private val lock = Any()

    @Suppress("ThrowsCount")
    override suspend fun readFrom(input: InputStream): T {
        val bytes = input.readBytes()
        if (bytes.size !in (IV_BYTES + 1)..fileLimit) {
            throw CorruptionException("Stored Agnoton data has an invalid size.")
        }
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
            cipher.updateAAD(associatedData)
            val plaintext = cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES)
            json.decodeFromString(serializer, plaintext.decodeToString())
        } catch (error: GeneralSecurityException) {
            throw CorruptionException("Agnoton could not unlock stored data.", error)
        } catch (error: SerializationException) {
            throw CorruptionException("Agnoton could not read stored data.", error)
        }
    }

    override suspend fun writeTo(
        t: T,
        output: OutputStream,
    ) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(associatedData)
        val ciphertext = cipher.doFinal(json.encodeToString(serializer, t).encodeToByteArray())
        check(cipher.iv.size == IV_BYTES && ciphertext.size + IV_BYTES <= fileLimit) { "Local storage is full." }
        output.write(cipher.iv)
        output.write(ciphertext)
    }

    private fun key(): SecretKey =
        synchronized(lock) {
            val keystore = KeyStore.getInstance(PROVIDER).apply { load(null) }
            val existing = keystore.getKey(keyAlias, null)
            if (existing is SecretKey) {
                existing
            } else {
                val spec =
                    KeyGenParameterSpec
                        .Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(KEY_BITS)
                        .build()
                KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
                    init(spec)
                    generateKey()
                }
            }
        }
}

private const val PROVIDER = "AndroidKeyStore"
private const val TRANSFORMATION = "AES/GCM/NoPadding"
private const val IV_BYTES = 12
private const val TAG_BITS = 128
private const val KEY_BITS = 256

private const val FOUNDATION_FILE_LIMIT = 4_500_000
