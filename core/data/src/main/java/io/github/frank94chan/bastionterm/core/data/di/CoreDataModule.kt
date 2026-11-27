package io.github.frank94chan.bastionterm.core.data.di

import android.content.Context
import io.github.frank94chan.bastionterm.core.common.di.KnownHostsFile
import io.github.frank94chan.bastionterm.core.common.di.MonotonicClock
import io.github.frank94chan.bastionterm.core.data.AndroidAppLockRepository
import io.github.frank94chan.bastionterm.core.data.AndroidCryptoKeyGateway
import io.github.frank94chan.bastionterm.core.data.AndroidKnownHostsRepository
import io.github.frank94chan.bastionterm.core.data.AndroidTerminalFontGateway
import io.github.frank94chan.bastionterm.core.data.AndroidVaultSyncRepository
import io.github.frank94chan.bastionterm.core.data.EncryptedDatabaseCoordinator
import io.github.frank94chan.bastionterm.core.data.PreferencesSettingsRepository
import io.github.frank94chan.bastionterm.core.data.RoomCredentialRepository
import io.github.frank94chan.bastionterm.core.data.RoomGroupRepository
import io.github.frank94chan.bastionterm.core.data.RoomHostRepository
import io.github.frank94chan.bastionterm.core.data.RoomPortForwardRepository
import io.github.frank94chan.bastionterm.core.data.RoomSnippetRepository
import io.github.frank94chan.bastionterm.core.data.serial.AndroidUsbSerialGateway
import io.github.frank94chan.bastionterm.core.domain.repository.AppLockRepository
import io.github.frank94chan.bastionterm.core.domain.repository.CredentialRepository
import io.github.frank94chan.bastionterm.core.domain.repository.CryptoKeyGateway
import io.github.frank94chan.bastionterm.core.domain.repository.DatabaseStateRepository
import io.github.frank94chan.bastionterm.core.domain.repository.GroupRepository
import io.github.frank94chan.bastionterm.core.domain.repository.HostRepository
import io.github.frank94chan.bastionterm.core.domain.repository.KnownHostsRepository
import io.github.frank94chan.bastionterm.core.domain.repository.PortForwardRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SerialPortGateway
import io.github.frank94chan.bastionterm.core.domain.repository.SettingsRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SnippetRepository
import io.github.frank94chan.bastionterm.core.domain.repository.TerminalFontGateway
import io.github.frank94chan.bastionterm.core.domain.repository.VaultSyncRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object CoreDataProvidesModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    @Provides
    @Singleton
    @KnownHostsFile
    fun provideKnownHostsFile(@ApplicationContext context: Context): File {
        return File(context.filesDir, "known_hosts")
    }

    @Provides
    @Singleton
    fun provideMonotonicClock(): MonotonicClock = MonotonicClock {
        android.os.SystemClock.elapsedRealtime()
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class CoreDataBindsModule {

    @Binds
    abstract fun bindDatabaseStateRepository(
        impl: EncryptedDatabaseCoordinator
    ): DatabaseStateRepository

    @Binds
    abstract fun bindHostRepository(
        impl: RoomHostRepository
    ): HostRepository

    @Binds
    abstract fun bindGroupRepository(
        impl: RoomGroupRepository
    ): GroupRepository

    @Binds
    abstract fun bindCredentialRepository(
        impl: RoomCredentialRepository
    ): CredentialRepository

    @Binds
    abstract fun bindPortForwardRepository(
        impl: RoomPortForwardRepository
    ): PortForwardRepository

    @Binds
    abstract fun bindSnippetRepository(
        impl: RoomSnippetRepository
    ): SnippetRepository

    @Binds
    abstract fun bindSettingsRepository(
        impl: PreferencesSettingsRepository
    ): SettingsRepository

    @Binds
    abstract fun bindKnownHostsRepository(
        impl: AndroidKnownHostsRepository
    ): KnownHostsRepository

    @Binds
    abstract fun bindCryptoKeyGateway(
        impl: AndroidCryptoKeyGateway
    ): CryptoKeyGateway

    @Binds
    abstract fun bindTerminalFontGateway(
        impl: AndroidTerminalFontGateway
    ): TerminalFontGateway

    @Binds
    abstract fun bindVaultSyncRepository(
        impl: AndroidVaultSyncRepository
    ): VaultSyncRepository

    @Binds
    abstract fun bindAppLockRepository(
        impl: AndroidAppLockRepository
    ): AppLockRepository

    @Binds
    abstract fun bindSerialPortGateway(
        impl: AndroidUsbSerialGateway
    ): SerialPortGateway
}
