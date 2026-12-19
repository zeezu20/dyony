package com.example.utils

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Biometric (fingerprint / face) app lock backed by an Android Keystore AES-GCM key.
 *
 * The vault holds a random 32-byte token encrypted with a key that requires
 * biometric authentication for every use. The PIN itself is never stored here.
 * Vault location: noBackupFilesDir/biometric_vault/vault.bin (never backed up).
 */
object BiometricLock {

    private const val KEY_ALIAS = "diwani_biometric_key"
    private const val VAULT_DIR = "biometric_vault"
    private const val VAULT_FILE = "vault.bin"
    private const val GCM_TAG_BITS = 128
    private const val IV_BYTES = 12
    private const val TOKEN_BYTES = 32
    private const val AAD = "diwani.biometric.v1"

    private fun vaultFile(context: Context): File =
        File(File(context.noBackupFilesDir, VAULT_DIR), VAULT_FILE)

    fun isBiometricAvailable(context: Context): Boolean {
        return try {
            BiometricManager.from(context)
                .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
                BiometricManager.BIOMETRIC_SUCCESS
        } catch (_: Exception) {
            false
        }
    }

    fun hasVault(context: Context): Boolean {
        val f = vaultFile(context)
        return f.exists() && f.length() > IV_BYTES
    }

    /** Active only when the user enabled it AND a vault file exists. */
    fun isActive(context: Context): Boolean = hasVault(context)

    private fun keyStore(): KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun getKey(): SecretKey? =
        (keyStore().getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey

    private fun createKey(): SecretKey? {
        val ks = keyStore()
        if (ks.containsAlias(KEY_ALIAS)) ks.deleteEntry(KEY_ALIAS)
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val builder = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setRandomizedEncryptionRequired(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            builder.setInvalidatedByBiometricEnrollment(true)
        }
        generator.init(builder.build())
        return generator.generateKey()
    }

    /** Deletes the keystore key and the vault file. Safe to call at any time. */
    fun disable(context: Context) {
        try {
            val ks = keyStore()
            if (ks.containsAlias(KEY_ALIAS)) ks.deleteEntry(KEY_ALIAS)
        } catch (_: Exception) {
        }
        try {
            vaultFile(context).delete()
            File(context.noBackupFilesDir, VAULT_DIR).delete()
        } catch (_: Exception) {
        }
    }

    private fun prompt(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        cipher: Cipher,
        onSuccess: (Cipher) -> Unit,
        onError: (String) -> Unit
    ) {
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val authed = result.cryptoObject?.cipher
                    if (authed != null) {
                        try {
                            onSuccess(authed)
                        } catch (e: KeyPermanentlyInvalidatedException) {
                            disable(activity)
                            onError("تغيرت البصمات المسجلة — أعد تفعيل القفل البيومتري")
                        } catch (e: Exception) {
                            onError("تعذر فتح الخزنة الحيوية")
                        }
                    } else {
                        onError("تعذر التحقق من البصمة")
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                        errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.ERROR_CANCELED
                    ) {
                        onError("تم إلغاء التحقق بالبصمة")
                    } else {
                        onError(errString.toString())
                    }
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText("استخدام رمز PIN")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setConfirmationRequired(false)
            .build()
        prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
    }

    /** Enables biometric lock: prompts once, then stores the encrypted random token. */
    fun enable(activity: FragmentActivity, onResult: (Boolean, String?) -> Unit) {
        if (!isBiometricAvailable(activity)) {
            onResult(false, "البصمة أو الوجه غير متاح على هذا الجهاز")
            return
        }
        try {
            val key = createKey()
            if (key == null) {
                onResult(false, "تعذر إنشاء مفتاح الأمان")
                return
            }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            cipher.updateAAD(AAD.toByteArray())
            prompt(
                activity = activity,
                title = "تفعيل القفل بالبصمة",
                subtitle = "أكد هويتك لتفعيل فتح ديوني بالبصمة أو الوجه",
                cipher = cipher,
                onSuccess = { authed ->
                    try {
                        val token = ByteArray(TOKEN_BYTES).also { SecureRandom().nextBytes(it) }
                        val encrypted = authed.doFinal(token)
                        val iv = authed.iv
                        if (iv == null || iv.size != IV_BYTES) {
                            disable(activity)
                            onResult(false, "تعذر تجهيز الخزنة الحيوية")
                            return@prompt
                        }
                        val dir = File(activity.noBackupFilesDir, VAULT_DIR)
                        dir.mkdirs()
                        val out = File(dir, VAULT_FILE)
                        out.outputStream().use { os ->
                            os.write(iv)
                            os.write(encrypted)
                        }
                        token.fill(0)
                        onResult(true, null)
                    } catch (e: Exception) {
                        disable(activity)
                        onResult(false, "تعذر حفظ الخزنة الحيوية")
                    }
                },
                onError = { message ->
                    disable(activity)
                    onResult(false, message)
                }
            )
        } catch (e: Exception) {
            disable(activity)
            onResult(false, "تعذر تهيئة البصمة على هذا الجهاز")
        }
    }

    /**
     * Prompts biometric authentication and verifies the encrypted token.
     * [onInvalidated] fires when the key was invalidated (e.g. new fingerprint enrolled).
     */
    fun authenticate(
        activity: FragmentActivity,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit,
        onInvalidated: () -> Unit = { disable(activity) }
    ) {
        val file = vaultFile(activity)
        if (!file.exists()) {
            onFailure("القفل البيومتري غير مفعّل")
            return
        }
        val key = getKey()
        if (key == null) {
            disable(activity)
            onFailure("مفتاح البصمة غير موجود — استخدم رمز PIN")
            return
        }
        try {
            val data = file.readBytes()
            if (data.size <= IV_BYTES) {
                disable(activity)
                onFailure("الخزنة الحيوية تالفة — استخدم رمز PIN")
                return
            }
            val iv = data.copyOfRange(0, IV_BYTES)
            val ciphertext = data.copyOfRange(IV_BYTES, data.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(AAD.toByteArray())
            prompt(
                activity = activity,
                title = "فتح ديوني",
                subtitle = "تحقق بهويتك للمتابعة",
                cipher = cipher,
                onSuccess = { authed ->
                    try {
                        val token = authed.doFinal(ciphertext)
                        val valid = token.size == TOKEN_BYTES
                        token.fill(0)
                        if (valid) onSuccess() else onFailure("بيانات التحقق غير صالحة")
                    } catch (e: KeyPermanentlyInvalidatedException) {
                        disable(activity)
                        onInvalidated()
                    } catch (e: Exception) {
                        onFailure("فشل التحقق بالبصمة — استخدم رمز PIN")
                    }
                },
                onError = { message -> onFailure(message) }
            )
        } catch (e: KeyPermanentlyInvalidatedException) {
            disable(activity)
            onInvalidated()
        } catch (e: Exception) {
            // A key that needs re-auth throws UserNotAuthenticatedException at init;
            // other keystore errors mean the vault cannot be used anymore.
            if (e is android.security.keystore.UserNotAuthenticatedException) {
                onFailure("تعذر بدء التحقق بالبصمة — استخدم رمز PIN")
            } else {
                disable(activity)
                onFailure("تعذر تهيئة التحقق بالبصمة — استخدم رمز PIN")
            }
        }
    }
}
