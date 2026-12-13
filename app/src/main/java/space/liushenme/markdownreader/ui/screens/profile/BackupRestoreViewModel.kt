package space.liushenme.markdownreader.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import space.liushenme.markdownreader.data.backup.BackupManager
import space.liushenme.markdownreader.data.backup.BookContentBatchResult
import space.liushenme.markdownreader.data.backup.BookContentSync
import space.liushenme.markdownreader.data.repository.WebDavConfig
import space.liushenme.markdownreader.data.repository.WebDavConfigRepository

sealed interface BackupUiEvent {
    /** 一键备份完成：元数据 + 正文补齐 一次做完。 */
    data class BackupSuccess(
        val fileName: String,
        val contentResult: BookContentBatchResult?,
        val contentError: String?,
    ) : BackupUiEvent
    data class BackupFailed(val detail: String) : BackupUiEvent
    data object RestoreListEmpty : BackupUiEvent
    data class RestoreListFailed(val detail: String) : BackupUiEvent

    /** 一键恢复完成：元数据合并 + 正文补齐；[contentFailed] > 0 时提示可重试。 */
    data class RestoreSuccess(
        val restoredBooks: Int,
        val contentFetched: Int,
        val contentFailed: Int,
    ) : BackupUiEvent
    data class RestoreFailed(val detail: String) : BackupUiEvent
}

@HiltViewModel
class BackupRestoreViewModel @Inject constructor(
    private val webDavConfigRepository: WebDavConfigRepository,
    private val backupManager: BackupManager,
    private val bookContentSync: BookContentSync,
) : ViewModel() {

    val config: StateFlow<WebDavConfig> = webDavConfigRepository.config.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WebDavConfig(),
    )

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _events = MutableStateFlow<BackupUiEvent?>(null)
    val events: StateFlow<BackupUiEvent?> = _events.asStateFlow()

    private val _restoreCandidates = MutableStateFlow<List<String>?>(null)
    val restoreCandidates: StateFlow<List<String>?> = _restoreCandidates.asStateFlow()

    fun clearEvent() {
        _events.value = null
    }

    fun dismissRestoreDialog() {
        _restoreCandidates.value = null
    }

    fun setUrl(url: String) {
        viewModelScope.launch { webDavConfigRepository.update(url = url) }
    }

    fun setAccount(account: String) {
        viewModelScope.launch { webDavConfigRepository.update(account = account) }
    }

    fun setPassword(password: String) {
        viewModelScope.launch { webDavConfigRepository.update(password = password) }
    }

    fun setDir(dir: String) {
        viewModelScope.launch { webDavConfigRepository.update(dir = dir) }
    }

    fun setDeviceName(name: String) {
        viewModelScope.launch { webDavConfigRepository.update(deviceName = name) }
    }

    fun setOnlyLatestBackup(enabled: Boolean) {
        viewModelScope.launch { webDavConfigRepository.update(onlyLatestBackup = enabled) }
    }

    fun setAutoCheckNewBackup(enabled: Boolean) {
        viewModelScope.launch { webDavConfigRepository.update(autoCheckNewBackup = enabled) }
    }

    /**
     * 一键备份：上传书架/进度/书签等元数据，并补齐云端还缺的书籍正文。
     *
     * 原先把「备份」和「备份正文」拆成两个按钮，用户只点前者会导致新设备恢复后没有正文、
     * 书打不开。这里合并成一次操作：元数据成功即算备份成功，正文补齐失败只作提示，不阻塞。
     */
    fun backupNow(
        url: String,
        account: String,
        password: String,
        dir: String,
        deviceName: String,
    ) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            persistConfig(url, account, password, dir, deviceName)
            val metaResult = backupManager.backup()
            metaResult.fold(
                onSuccess = { fileName ->
                    // 只补云端还没有的正文包：既有正文不会重复上传，备份耗时可控。
                    val content = bookContentSync.backupAllBookContents(onlyMissing = true)
                    _busy.value = false
                    _events.value = BackupUiEvent.BackupSuccess(
                        fileName = fileName,
                        contentResult = content.getOrNull(),
                        contentError = content.exceptionOrNull()?.localizedMessage,
                    )
                },
                onFailure = {
                    _busy.value = false
                    _events.value = BackupUiEvent.BackupFailed(
                        it.localizedMessage ?: it.toString(),
                    )
                },
            )
        }
    }

    fun prepareRestore(
        url: String,
        account: String,
        password: String,
        dir: String,
        deviceName: String,
    ) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            persistConfig(url, account, password, dir, deviceName)
            val result = backupManager.listRemoteBackups()
            _busy.value = false
            result.fold(
                onSuccess = { names ->
                    if (names.isEmpty()) {
                        _events.value = BackupUiEvent.RestoreListEmpty
                    } else {
                        _restoreCandidates.value = names
                    }
                },
                onFailure = {
                    _events.value = BackupUiEvent.RestoreListFailed(
                        it.localizedMessage ?: it.toString(),
                    )
                },
            )
        }
    }

    fun restore(fileName: String) {
        if (_busy.value) return
        _restoreCandidates.value = null
        viewModelScope.launch {
            _busy.value = true
            val result = backupManager.restore(fileName)
            _busy.value = false
            _events.value = result.fold(
                onSuccess = { outcome ->
                    BackupUiEvent.RestoreSuccess(
                        restoredBooks = outcome.restoredBooks,
                        contentFetched = outcome.contentFetched,
                        contentFailed = outcome.contentFailed,
                    )
                },
                onFailure = {
                    BackupUiEvent.RestoreFailed(it.localizedMessage ?: it.toString())
                },
            )
        }
    }

    /**
     * 恢复后仍有书缺正文时的一键补齐（源设备可能没备份过正文）。
     * 与恢复使用同一份 WebDAV 配置，不影响其它书籍。
     */
    fun retryMissingContents(
        url: String,
        account: String,
        password: String,
        dir: String,
        deviceName: String,
    ) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            persistConfig(url, account, password, dir, deviceName)
            val result = bookContentSync.restoreAllBookContents(onlyMissing = true)
            _busy.value = false
            _events.value = result.fold(
                onSuccess = { batch ->
                    BackupUiEvent.RestoreSuccess(
                        restoredBooks = 0,
                        contentFetched = batch.success,
                        contentFailed = batch.failed,
                    )
                },
                onFailure = {
                    BackupUiEvent.RestoreFailed(it.localizedMessage ?: it.toString())
                },
            )
        }
    }

    private suspend fun persistConfig(
        url: String,
        account: String,
        password: String,
        dir: String,
        deviceName: String,
    ) {
        webDavConfigRepository.update(
            url = url,
            account = account,
            password = password,
            dir = dir,
            deviceName = deviceName,
        )
    }
}
