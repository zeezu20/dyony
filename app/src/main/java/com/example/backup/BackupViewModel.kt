package com.example.backup

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.utils.AttachmentBackup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the backup screen is doing right now. */
enum class BackupOperation { NONE, PREPARING, WRITING, RESTORING }

/** Success notices (errors travel as [BackupError] and are mapped in the UI). */
enum class BackupNotice { CREATED, RESTORED, CANCELLED }

data class RestoreSummary(
    val createdAtUtc: String,
    val appVersion: String,
    val counts: Map<String, Int>,
    val warnings: Set<BackupWarning>,
    val pendingData: BackupData
)

data class BackupUiState(
    val operation: BackupOperation = BackupOperation.NONE,
    val error: BackupError? = null,
    val notice: BackupNotice? = null,
    /** Set when SAF must be launched; the screen calls [BackupViewModel.safHandled] right after. */
    val safRequest: BackupFileIo.BackupKind? = null,
    val askRestorePassword: Boolean = false,
    /** Wrong password: the password dialog stays open with this flag set. */
    val restorePasswordError: Boolean = false,
    val restoreSummary: RestoreSummary? = null
)

/**
 * Owns the backup/restore workflow. Heavy work runs on [Dispatchers.IO];
 * the UI only renders [BackupUiState]. The password lives in memory as a
 * [CharArray] for the duration of one operation and is wiped afterwards —
 * it is never logged or persisted.
 */
class BackupViewModel(app: Application) : AndroidViewModel(app) {

    private val db = AppDatabase.getDatabase(app)
    private val manager = BackupManager(
        db,
        attachmentCollector = { data ->
            AttachmentBackup.collect(app, data.debts, data.payments)
        },
        attachmentWriter = { files ->
            AttachmentBackup.writeBack(app, files)
        }
    )

    private val _state = MutableStateFlow(BackupUiState())
    val state: StateFlow<BackupUiState> = _state.asStateFlow()

    private var job: Job? = null

    // In-flight inputs, kept outside the UI state.
    private var pendingKind: BackupFileIo.BackupKind? = null
    private var pendingPassword: CharArray? = null
    private var pendingRestoreBytes: ByteArray? = null

    // ---- create -----------------------------------------------------------------

    /**
     * User confirmed the create dialog (password already validated by the UI).
     * Asks the screen to open the SAF picker; nothing is written yet.
     */
    fun requestCreate(kind: BackupFileIo.BackupKind, password: CharArray?) {
        wipePending()
        pendingKind = kind
        pendingPassword = password
        _state.update { it.copy(safRequest = kind, error = null, notice = null) }
    }

    /** The screen launched (or dismissed) the SAF picker. */
    fun safHandled() {
        _state.update { it.copy(safRequest = null) }
    }

    /** SAF returned a destination (null = the user cancelled the picker). */
    fun onCreateUriPicked(uri: Uri?) {
        if (uri == null) {
            // User cancelled: nothing happens, inputs are wiped.
            wipePending()
            return
        }
        val kind = pendingKind ?: return
        val password = pendingPassword // handed to the job, wiped when it ends
        pendingKind = null
        pendingPassword = null
        startCreateJob(uri, kind, password)
    }

    private fun startCreateJob(uri: Uri, kind: BackupFileIo.BackupKind, password: CharArray?) {
        job?.cancel()
        job = viewModelScope.launch {
            _state.update { it.copy(operation = BackupOperation.PREPARING, error = null, notice = null) }
            try {
                val snapshot = withContext(Dispatchers.IO) { manager.snapshot() }
                val json = withContext(Dispatchers.IO) { manager.encodeJson(snapshot) }

                val bytes = when (kind) {
                    BackupFileIo.BackupKind.JSON -> json.toByteArray(Charsets.UTF_8)
                    BackupFileIo.BackupKind.AZM -> {
                        val pw = password ?: throw BackupException(BackupError.IO_ERROR)
                        withContext(Dispatchers.IO) {
                            // encrypt() wipes the copy it is given.
                            AzmCodec.encrypt(json.toByteArray(Charsets.UTF_8), pw.copyOf())
                        }
                    }
                }

                // ---- from here on the file is being touched: not cancellable ----
                _state.update { it.copy(operation = BackupOperation.WRITING) }
                withContext(NonCancellable + Dispatchers.IO) {
                    BackupFileIo.writeAll(getApplication<Application>().contentResolver, uri, bytes)
                    // Read the file back and verify before declaring success.
                    val readBack = BackupFileIo.readAll(
                        getApplication<Application>().contentResolver,
                        uri,
                        AzmCodec.MAX_FILE_BYTES
                    )
                    verifyReadBack(kind, readBack, password, snapshot)
                }
                _state.update {
                    it.copy(operation = BackupOperation.NONE, notice = BackupNotice.CREATED)
                }
            } catch (e: CancellationException) {
                // Cancelled before the write started: nothing was written.
                _state.update {
                    it.copy(operation = BackupOperation.NONE, notice = BackupNotice.CANCELLED)
                }
                throw e
            } catch (e: BackupException) {
                BackupFileIo.deleteQuietly(getApplication<Application>().contentResolver, uri)
                _state.update {
                    it.copy(operation = BackupOperation.NONE, error = e.error)
                }
            } catch (e: Exception) {
                BackupFileIo.deleteQuietly(getApplication<Application>().contentResolver, uri)
                _state.update {
                    it.copy(operation = BackupOperation.NONE, error = BackupError.IO_ERROR)
                }
            } finally {
                password?.fill('\u0000')
            }
        }
    }

    /** Re-reads the written file, decrypts/parses it and compares row counts. */
    private fun verifyReadBack(
        kind: BackupFileIo.BackupKind,
        readBack: ByteArray,
        password: CharArray?,
        snapshot: BackupData
    ) {
        val decoded = when (kind) {
            BackupFileIo.BackupKind.JSON ->
                manager.decodeJson(BackupFileIo.decodeUtf8(readBack))
            BackupFileIo.BackupKind.AZM -> {
                val pw = password ?: throw BackupException(BackupError.IO_ERROR)
                val json = AzmCodec.decrypt(readBack, pw.copyOf())
                manager.decodeJson(BackupFileIo.decodeUtf8(json))
            }
        }
        if (decoded.data.recordCounts() != snapshot.recordCounts()) {
            throw BackupException(BackupError.COUNT_MISMATCH)
        }
    }

    // ---- restore ----------------------------------------------------------------

    /** SAF returned the file to restore (null = cancelled). */
    fun onRestoreUriPicked(uri: Uri?) {
        if (uri == null) return
        job?.cancel()
        job = viewModelScope.launch {
            _state.update { it.copy(operation = BackupOperation.PREPARING, error = null, notice = null) }
            try {
                val bytes = withContext(Dispatchers.IO) {
                    BackupFileIo.readAll(
                        getApplication<Application>().contentResolver,
                        uri,
                        AzmCodec.MAX_FILE_BYTES
                    )
                }
                when (BackupFileIo.detectKind(bytes)) {
                    null -> _state.update {
                        it.copy(operation = BackupOperation.NONE, error = BackupError.UNSUPPORTED_FILE)
                    }
                    BackupFileIo.BackupKind.AZM -> {
                        pendingRestoreBytes = bytes
                        _state.update {
                            it.copy(
                                operation = BackupOperation.NONE,
                                askRestorePassword = true,
                                restorePasswordError = false
                            )
                        }
                    }
                    BackupFileIo.BackupKind.JSON -> {
                        val decoded = withContext(Dispatchers.IO) {
                            manager.decodeJson(BackupFileIo.decodeUtf8(bytes))
                        }
                        _state.update {
                            it.copy(operation = BackupOperation.NONE, restoreSummary = toSummary(decoded))
                        }
                    }
                }
            } catch (e: BackupException) {
                _state.update { it.copy(operation = BackupOperation.NONE, error = e.error) }
            } catch (e: Exception) {
                _state.update {
                    it.copy(operation = BackupOperation.NONE, error = BackupError.IO_ERROR)
                }
            }
        }
    }

    /** User submitted the AZM password dialog. */
    fun onRestorePassword(password: CharArray) {
        val bytes = pendingRestoreBytes ?: run {
            password.fill('\u0000')
            _state.update { it.copy(askRestorePassword = false) }
            return
        }
        job?.cancel()
        job = viewModelScope.launch {
            _state.update { it.copy(operation = BackupOperation.PREPARING, restorePasswordError = false) }
            try {
                val decoded = withContext(Dispatchers.IO) {
                    // decrypt() wipes the array it is given.
                    val json = AzmCodec.decrypt(bytes, password)
                    manager.decodeJson(BackupFileIo.decodeUtf8(json))
                }
                pendingRestoreBytes = null
                _state.update {
                    it.copy(
                        operation = BackupOperation.NONE,
                        askRestorePassword = false,
                        restorePasswordError = false,
                        restoreSummary = toSummary(decoded)
                    )
                }
            } catch (e: BackupException) {
                if (e.error == BackupError.WRONG_PASSWORD_OR_CORRUPTED) {
                    // Keep the dialog open with a clear message.
                    _state.update {
                        it.copy(operation = BackupOperation.NONE, restorePasswordError = true)
                    }
                } else {
                    pendingRestoreBytes = null
                    _state.update {
                        it.copy(
                            operation = BackupOperation.NONE,
                            askRestorePassword = false,
                            restorePasswordError = false,
                            error = e.error
                        )
                    }
                }
            } catch (e: CancellationException) {
                password.fill('\u0000')
                _state.update { it.copy(operation = BackupOperation.NONE) }
                throw e
            } catch (e: Exception) {
                pendingRestoreBytes = null
                _state.update {
                    it.copy(
                        operation = BackupOperation.NONE,
                        askRestorePassword = false,
                        restorePasswordError = false,
                        error = BackupError.IO_ERROR
                    )
                }
            } finally {
                password.fill('\u0000')
            }
        }
    }

    /** User dismissed the password dialog. */
    fun cancelRestorePassword() {
        job?.cancel()
        pendingRestoreBytes = null
        _state.update { it.copy(askRestorePassword = false, restorePasswordError = false) }
    }

    /** User confirmed the summary dialog: replace the data, atomically. */
    fun confirmRestore() {
        val summary = _state.value.restoreSummary ?: return
        job?.cancel()
        job = viewModelScope.launch {
            _state.update { it.copy(operation = BackupOperation.RESTORING, error = null) }
            try {
                withContext(Dispatchers.IO) { manager.restore(summary.pendingData) }
                _state.update {
                    it.copy(
                        operation = BackupOperation.NONE,
                        restoreSummary = null,
                        notice = BackupNotice.RESTORED
                    )
                }
            } catch (e: BackupException) {
                // The transaction rolled back; current data is untouched.
                _state.update {
                    it.copy(operation = BackupOperation.NONE, restoreSummary = null, error = e.error)
                }
            } catch (e: CancellationException) {
                _state.update { it.copy(operation = BackupOperation.NONE) }
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        operation = BackupOperation.NONE,
                        restoreSummary = null,
                        error = BackupError.RESTORE_FAILED
                    )
                }
            }
        }
    }

    fun cancelRestoreSummary() {
        _state.update { it.copy(restoreSummary = null) }
    }

    // ---- shared -----------------------------------------------------------------

    /** Cancels the in-flight job while it is still in the prepare phase. */
    fun cancelPending() {
        if (_state.value.operation == BackupOperation.PREPARING) job?.cancel()
    }

    fun dismissError() = _state.update { it.copy(error = null) }

    fun dismissNotice() = _state.update { it.copy(notice = null) }

    private fun toSummary(decoded: DecodedBackup) = RestoreSummary(
        createdAtUtc = decoded.createdAtUtc,
        appVersion = decoded.appVersion,
        counts = decoded.data.recordCounts(),
        warnings = decoded.warnings,
        pendingData = decoded.data
    )

    private fun wipePending() {
        pendingPassword?.fill('\u0000')
        pendingPassword = null
        pendingKind = null
    }

    override fun onCleared() {
        wipePending()
        pendingRestoreBytes = null
        super.onCleared()
    }
}
