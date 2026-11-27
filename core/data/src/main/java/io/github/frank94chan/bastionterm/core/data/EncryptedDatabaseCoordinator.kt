package io.github.frank94chan.bastionterm.core.data

import android.content.Context
import io.github.frank94chan.bastionterm.core.common.di.IoDispatcher
import io.github.frank94chan.bastionterm.core.database.AppDatabase
import io.github.frank94chan.bastionterm.core.database.DatabaseKeyException
import io.github.frank94chan.bastionterm.core.domain.model.DatabaseSessionState
import io.github.frank94chan.bastionterm.core.domain.repository.DatabaseStateRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EncryptedDatabaseCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : DatabaseStateRepository {

    private val mutex = Mutex()
    private val _state = MutableStateFlow<DatabaseSessionState>(DatabaseSessionState.Loading)
    override val state: StateFlow<DatabaseSessionState> = _state.asStateFlow()

    private val _databaseFlow = MutableStateFlow<AppDatabase?>(null)
    val readyDatabaseFlow: Flow<AppDatabase> = _databaseFlow.filterNotNull()

    override suspend fun initializeIfNeeded() {
        if (_databaseFlow.value != null && _state.value is DatabaseSessionState.Ready) return
        unlockInternal()
    }

    override suspend fun retryUnlock() {
        unlockInternal()
    }

    override suspend fun quarantineAndReset(resetMasterKey: Boolean) {
        mutex.withLock {
            _state.value = DatabaseSessionState.Loading
            _databaseFlow.value = null
            withContext(ioDispatcher) {
                try {
                    val db = AppDatabase.quarantineAndReset(context, resetMasterKey)
                    _databaseFlow.value = db
                    _state.value = DatabaseSessionState.Ready
                } catch (t: Throwable) {
                    _databaseFlow.value = null
                    _state.value = DatabaseSessionState.RecoveryRequired(
                        message = t.localizedMessage ?: "隔离并重建数据库失败",
                        isKeystoreError = resetMasterKey || t is DatabaseKeyException
                    )
                }
            }
        }
    }

    suspend fun requireDatabase(): AppDatabase {
        _databaseFlow.value?.let { return it }
        initializeIfNeeded()
        return _databaseFlow.value ?: when (val s = _state.value) {
            is DatabaseSessionState.RecoveryRequired -> throw IllegalStateException(s.message)
            else -> throw IllegalStateException("加密数据库尚未就绪")
        }
    }

    private suspend fun unlockInternal() {
        mutex.withLock {
            if (_databaseFlow.value != null && _state.value is DatabaseSessionState.Ready) return
            _state.value = DatabaseSessionState.Loading
            withContext(ioDispatcher) {
                try {
                    val db = AppDatabase.getInstance(context)
                    _databaseFlow.value = db
                    _state.value = DatabaseSessionState.Ready
                } catch (e: DatabaseKeyException) {
                    _databaseFlow.value = null
                    _state.value = DatabaseSessionState.RecoveryRequired(
                        message = e.localizedMessage ?: "无法解锁 Android Keystore 数据库硬件密钥",
                        isKeystoreError = true
                    )
                } catch (e: AppDatabase.DatabaseCorruptedException) {
                    _databaseFlow.value = null
                    _state.value = DatabaseSessionState.RecoveryRequired(
                        message = e.localizedMessage ?: "加密资产数据库损坏或密钥不匹配",
                        isKeystoreError = false
                    )
                } catch (t: Throwable) {
                    _databaseFlow.value = null
                    _state.value = DatabaseSessionState.RecoveryRequired(
                        message = t.localizedMessage ?: "加密数据库初始化失败",
                        isKeystoreError = t.cause is DatabaseKeyException
                    )
                }
            }
        }
    }
}
