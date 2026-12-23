package com.example.data.backup

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.data.local.CurrencyEntity
import com.example.data.local.SpendOptionEntity
import com.example.data.local.TransactionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class BackupSnapshot(
    val currencies: List<CurrencyEntity>,
    val spendOptions: List<SpendOptionEntity>,
    val transactions: List<TransactionEntity>,
)

class EncryptedCsvBackupManager(private val context: Context) {

    suspend fun writeBackup(
        uri: Uri,
        passphrase: String,
        snapshot: BackupSnapshot,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(passphrase.isNotBlank()) { "Passphrase is required." }
            val csv = encodeCsv(snapshot)
            val encrypted = encrypt(csv.toByteArray(Charsets.UTF_8), passphrase)
            val outputStream = context.contentResolver.openOutputStream(uri, "wt")
                ?: throw IllegalStateException("Could not open backup file for writing.")
            outputStream.use { stream ->
                stream.write(encrypted.toByteArray(Charsets.UTF_8))
                stream.flush()
            }
        }
    }

    suspend fun readBackup(
        uri: Uri,
        passphrase: String,
    ): Result<BackupSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            require(passphrase.isNotBlank()) { "Passphrase is required." }
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Could not open backup file for reading.")
            val raw = inputStream.use { it.readBytes().toString(Charsets.UTF_8) }.trim()
            val plaintext = decrypt(raw, passphrase)
            decodeCsv(String(plaintext, Charsets.UTF_8))
        }
    }

    fun queryDisplayName(uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) return cursor.getString(idx) ?: "pastelito_backup.enc"
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "pastelito_backup.enc"
    }

    private fun encrypt(plaintext: ByteArray, passphrase: String): String {
        val random = SecureRandom()
        val salt = ByteArray(SALT_LENGTH).also(random::nextBytes)
        val iv = ByteArray(IV_LENGTH).also(random::nextBytes)
        val key = deriveKey(passphrase, salt)

        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintext)

        val payload = ByteArray(salt.size + iv.size + ciphertext.size)
        System.arraycopy(salt, 0, payload, 0, salt.size)
        System.arraycopy(iv, 0, payload, salt.size, iv.size)
        System.arraycopy(ciphertext, 0, payload, salt.size + iv.size, ciphertext.size)

        return MAGIC_HEADER + Base64.encodeToString(payload, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String, passphrase: String): ByteArray {
        if (!encoded.startsWith(MAGIC_HEADER)) {
            throw IllegalArgumentException("This file is not a valid Pastelito encrypted backup.")
        }
        val b64 = encoded.removePrefix(MAGIC_HEADER)
        val payload = Base64.decode(b64, Base64.NO_WRAP)
        if (payload.size <= SALT_LENGTH + IV_LENGTH + 16) {
            throw IllegalArgumentException("Backup file is corrupted or incomplete.")
        }
        val salt = payload.copyOfRange(0, SALT_LENGTH)
        val iv = payload.copyOfRange(SALT_LENGTH, SALT_LENGTH + IV_LENGTH)
        val ciphertext = payload.copyOfRange(SALT_LENGTH + IV_LENGTH, payload.size)

        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return try {
            cipher.doFinal(ciphertext)
        } catch (e: Exception) {
            throw SecurityException("Incorrect passphrase or corrupted backup file.", e)
        }
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        val keyBytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun encodeCsv(snapshot: BackupSnapshot): String {
        val sb = StringBuilder()
        sb.appendLine("RECORD_TYPE,COL1,COL2,COL3,COL4,COL5,COL6,COL7")

        snapshot.currencies.forEach { c ->
            sb.appendLine(
                listOf(
                    "CURRENCY",
                    csvCell(c.code),
                    csvCell(c.name),
                    csvCell(c.symbol),
                    c.ratePerUsd.toString(),
                    c.isCustom.toString(),
                    c.sortOrder.toString(),
                    "",
                ).joinToString(",")
            )
        }

        snapshot.spendOptions.forEach { o ->
            sb.appendLine(
                listOf(
                    "OPTION",
                    o.id.toString(),
                    csvCell(o.name),
                    o.amountUsd.toString(),
                    o.createdAtMillis.toString(),
                    "",
                    "",
                    "",
                ).joinToString(",")
            )
        }

        snapshot.transactions.forEach { t ->
            sb.appendLine(
                listOf(
                    "TX",
                    t.id.toString(),
                    csvCell(t.type),
                    csvCell(t.name),
                    t.amountUsd.toString(),
                    t.isCustomSpend.toString(),
                    csvCell(t.originalCurrencySymbol),
                    "${t.originalAmount}|${t.timestampMillis}",
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    private fun decodeCsv(csv: String): BackupSnapshot {
        val currencies = mutableListOf<CurrencyEntity>()
        val options = mutableListOf<SpendOptionEntity>()
        val transactions = mutableListOf<TransactionEntity>()

        csv.lineSequence()
            .drop(1)
            .filter { it.isNotBlank() }
            .forEach { line ->
                val cols = parseCsvLine(line)
                if (cols.isEmpty()) return@forEach
                when (cols[0]) {
                    "CURRENCY" -> {
                        if (cols.size >= 7) {
                            val rate = cols[4].toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 } ?: 1.0
                            currencies += CurrencyEntity(
                                code = unescapeFormula(cols[1]),
                                name = unescapeFormula(cols[2]),
                                symbol = unescapeFormula(cols[3]),
                                ratePerUsd = rate,
                                isCustom = cols[5].toBooleanStrictOrNull() ?: false,
                                sortOrder = cols[6].toIntOrNull() ?: 0,
                            )
                        }
                    }
                    "OPTION" -> {
                        if (cols.size >= 5) {
                            val amount = cols[3].toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 } ?: 0.0
                            options += SpendOptionEntity(
                                id = cols[1].toLongOrNull() ?: 0L,
                                name = unescapeFormula(cols[2]),
                                amountUsd = amount,
                                createdAtMillis = cols[4].toLongOrNull() ?: System.currentTimeMillis(),
                            )
                        }
                    }
                    "TX" -> {
                        if (cols.size >= 8) {
                            val amount = cols[4].toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 } ?: 0.0
                            val meta = cols[7].split("|")
                            val origAmt = meta.getOrNull(0)?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: amount
                            val ts = meta.getOrNull(1)?.toLongOrNull() ?: System.currentTimeMillis()
                            transactions += TransactionEntity(
                                id = cols[1].toLongOrNull() ?: 0L,
                                type = unescapeFormula(cols[2]),
                                name = unescapeFormula(cols[3]),
                                amountUsd = amount,
                                isCustomSpend = cols[5].toBooleanStrictOrNull() ?: false,
                                originalCurrencySymbol = unescapeFormula(cols[6]),
                                originalAmount = origAmt,
                                timestampMillis = ts,
                            )
                        }
                    }
                }
            }

        return BackupSnapshot(
            currencies = currencies,
            spendOptions = options,
            transactions = transactions,
        )
    }

    private fun csvCell(raw: String): String {
        val neutralized = if (raw.isNotEmpty() && raw[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$raw"
        } else {
            raw
        }
        val escaped = neutralized.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    private fun unescapeFormula(value: String): String {
        return if (value.length >= 2 && value[0] == '\'' && value[1] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            value.substring(1)
        } else {
            value
        }
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < line.length && line[i + 1] == '"') {
                            current.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        current.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == ',' -> {
                    result += current.toString()
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result += current.toString()
        return result
    }

    companion object {
        private const val MAGIC_HEADER = "PASTELITO_ENC_V1:"
        private const val SALT_LENGTH = 16
        private const val IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128
        private const val KEY_LENGTH_BITS = 256
        private const val PBKDF2_ITERATIONS = 120_000
        private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
