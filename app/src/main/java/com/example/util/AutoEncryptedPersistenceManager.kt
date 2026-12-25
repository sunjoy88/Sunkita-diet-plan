package com.example.util

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.example.data.ClinicalSettings
import com.example.data.MeasurementSystem
import com.example.data.ThemeMode
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Automatically seals all user-authored clinical records, settings, and preferences
 * inside an app-private AES-256-GCM encrypted snapshot protected by Android Keystore.
 *
 * The encryption key never leaves the Keystore (TEE/StrongBox where available), so
 * the file can only be decrypted by Sunkita itself. Writes are atomic (temp -> rename)
 * so app upgrades or sudden termination never corrupt the snapshot.
 */
object AutoEncryptedPersistenceManager {
    private const val KEY_ALIAS = "sunkita_auto_persistence_aes256_v1"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val IV_LENGTH_BYTES = 12
    private const val MAGIC_HEADER = 0x534B5431 // "SKT1"
    private const val SNAPSHOT_DIR = "auto_backup"
    private const val SNAPSHOT_FILE = "sunkita_state.enc"
    private const val MAX_SNAPSHOT_BYTES = 25 * 1024 * 1024

    data class SealedPayload(
        val snapshot: BackupSnapshot,
        val lastSyncLabel: String,
        val lastBackupLabel: String,
        val usdaApiKey: String,
        val customDatasetsUrl: String,
    )

    private fun snapshotFile(context: Context): File {
        val dir = File(context.noBackupFilesDir, SNAPSHOT_DIR).apply { mkdirs() }
        return File(dir, SNAPSHOT_FILE)
    }

    fun hasSnapshot(context: Context): Boolean = runCatching {
        val f = snapshotFile(context)
        f.exists() && f.length() > IV_LENGTH_BYTES + 8
    }.getOrDefault(false)

    fun saveEncryptedSnapshot(
        context: Context,
        snapshot: BackupSnapshot,
        settings: ClinicalSettings,
    ): Result<Unit> = runCatching {
        val envelope = JSONObject().apply {
            put("snapshot", EncryptedBackupManager.encodeSnapshot(snapshot))
            put("extraSettings", JSONObject().apply {
                put("lastSyncLabel", settings.lastSyncLabel)
                put("lastBackupLabel", settings.lastBackupLabel)
                put("usdaApiKey", settings.usdaApiKey)
                put("customDatasetsUrl", settings.customDatasetsUrl)
                put("measurementSystem", settings.measurementSystem.name)
                put("biometricLockEnabled", settings.biometricLockEnabled)
                put("themeMode", settings.themeMode.name)
                put("useDynamicColor", settings.useDynamicColor)
                put("defaultEquation", settings.defaultEquation)
                put("hideLabsOnPdf", settings.hideLabsOnPdf)
                put("autoSyncOnWifi", settings.autoSyncOnWifi)
                put("showMacrosOnPdfDefault", settings.showMacrosOnPdfDefault)
                put("dietitianName", settings.dietitianName)
                put("dietitianDesignation", settings.dietitianDesignation)
                put("dietitianPhone", settings.dietitianPhone)
                put("dietitianEmail", settings.dietitianEmail)
            })
        }
        val plaintext = envelope.toString().toByteArray(StandardCharsets.UTF_8)
        require(plaintext.size <= MAX_SNAPSHOT_BYTES) { "Snapshot exceeds size cap." }
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(plaintext)

            val packed = ByteBuffer.allocate(4 + 4 + iv.size + ciphertext.size).apply {
                putInt(MAGIC_HEADER)
                putInt(iv.size)
                put(iv)
                put(ciphertext)
            }.array()

            val target = snapshotFile(context)
            val tmp = File(target.parentFile, "$SNAPSHOT_FILE.tmp")
            tmp.outputStream().use { out ->
                out.write(packed)
                out.fd.sync()
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        } finally {
            Arrays.fill(plaintext, 0.toByte())
        }
    }

    fun loadEncryptedSnapshot(context: Context): Result<SealedPayload> = runCatching {
        val target = snapshotFile(context)
        require(target.exists() && target.length() <= MAX_SNAPSHOT_BYTES + 1024L) {
            "No valid encrypted snapshot present."
        }
        val packed = target.readBytes()
        val buf = ByteBuffer.wrap(packed)
        require(buf.remaining() > 8) { "Truncated snapshot header." }
        val magic = buf.int
        require(magic == MAGIC_HEADER) { "Invalid snapshot header." }
        val ivLen = buf.int
        require(ivLen == IV_LENGTH_BYTES && buf.remaining() > ivLen) { "Invalid snapshot IV." }
        val iv = ByteArray(ivLen).also { buf.get(it) }
        val ciphertext = ByteArray(buf.remaining()).also { buf.get(it) }

        val key = getExistingSecretKey() ?: error("Keystore key unavailable.")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plaintext = cipher.doFinal(ciphertext)
        try {
            val root = JSONObject(String(plaintext, StandardCharsets.UTF_8))
            val snapObj = root.getJSONObject("snapshot")
            val decoded = EncryptedBackupManager.decodeAndValidateSnapshot(snapObj)
            val extra = root.optJSONObject("extraSettings")

            val rawTheme = extra?.optString("themeMode") ?: decoded.themeMode.name
            val theme = ThemeMode.entries.firstOrNull { it.name == rawTheme } ?: decoded.themeMode
            val rawUnit = extra?.optString("measurementSystem") ?: decoded.measurementSystem.name
            val unit = MeasurementSystem.entries.firstOrNull { it.name == rawUnit } ?: decoded.measurementSystem

            val merged = decoded.copy(
                defaultEquation = extra?.optString("defaultEquation", decoded.defaultEquation) ?: decoded.defaultEquation,
                hideLabsOnPdf = extra?.optBoolean("hideLabsOnPdf", decoded.hideLabsOnPdf) ?: decoded.hideLabsOnPdf,
                autoSyncOnWifi = extra?.optBoolean("autoSyncOnWifi", decoded.autoSyncOnWifi) ?: decoded.autoSyncOnWifi,
                themeMode = theme,
                useDynamicColor = extra?.optBoolean("useDynamicColor", decoded.useDynamicColor) ?: decoded.useDynamicColor,
                measurementSystem = unit,
                biometricLockEnabled = extra?.optBoolean("biometricLockEnabled", decoded.biometricLockEnabled)
                    ?: decoded.biometricLockEnabled,
                showMacrosOnPdfDefault = extra?.optBoolean("showMacrosOnPdfDefault", decoded.showMacrosOnPdfDefault)
                    ?: decoded.showMacrosOnPdfDefault,
                dietitianName = extra?.optString("dietitianName", decoded.dietitianName) ?: decoded.dietitianName,
                dietitianDesignation = extra?.optString("dietitianDesignation", decoded.dietitianDesignation)
                    ?: decoded.dietitianDesignation,
                dietitianPhone = extra?.optString("dietitianPhone", decoded.dietitianPhone) ?: decoded.dietitianPhone,
                dietitianEmail = extra?.optString("dietitianEmail", decoded.dietitianEmail) ?: decoded.dietitianEmail,
            )

            SealedPayload(
                snapshot = merged,
                lastSyncLabel = extra?.optString("lastSyncLabel", "Not synced yet") ?: "Not synced yet",
                lastBackupLabel = extra?.optString("lastBackupLabel", "Never") ?: "Never",
                usdaApiKey = extra?.optString("usdaApiKey", "") ?: "",
                customDatasetsUrl = extra?.optString("customDatasetsUrl", "") ?: "",
            )
        } finally {
            Arrays.fill(plaintext, 0.toByte())
        }
    }

    private fun getExistingSecretKey(): SecretKey? {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }

    private fun getOrCreateSecretKey(): SecretKey {
        getExistingSecretKey()?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val builder = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .setUserAuthenticationRequired(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            builder.setUnlockedDeviceRequired(false)
        }
        keyGenerator.init(builder.build())
        return keyGenerator.generateKey()
    }
}
