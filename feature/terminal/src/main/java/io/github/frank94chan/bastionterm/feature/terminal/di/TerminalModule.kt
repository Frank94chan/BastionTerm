package io.github.frank94chan.bastionterm.feature.terminal.di

import android.content.Context
import io.github.frank94chan.bastionterm.core.common.di.IoDispatcher
import io.github.frank94chan.bastionterm.core.common.di.KnownHostsFile
import io.github.frank94chan.bastionterm.core.domain.repository.PortForwardRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SerialPortGateway
import io.github.frank94chan.bastionterm.core.domain.repository.SettingsRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SnippetRepository
import io.github.frank94chan.bastionterm.feature.terminal.model.HostKeyVerificationCoordinator
import io.github.frank94chan.bastionterm.feature.terminal.model.SerialDeviceSelectionCoordinator
import io.github.frank94chan.bastionterm.feature.terminal.model.TerminalSessionManager
import io.github.frank94chan.bastionterm.feature.terminal.sftp.AndroidSftpStreamGateway
import io.github.frank94chan.bastionterm.feature.terminal.sftp.SftpStreamGateway
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object TerminalModule {

    @Provides
    @Singleton
    fun provideTerminalSessionManager(
        @ApplicationContext context: Context,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
        snippetRepository: SnippetRepository,
        portForwardRepository: PortForwardRepository,
        settingsRepository: SettingsRepository,
        serialPortGateway: SerialPortGateway,
        @KnownHostsFile knownHostsFile: File,
        hostKeyCoordinator: HostKeyVerificationCoordinator,
        serialSelectionCoordinator: SerialDeviceSelectionCoordinator
    ): TerminalSessionManager {
        return TerminalSessionManager.getInstance(
            scope = CoroutineScope(SupervisorJob() + ioDispatcher),
            snippetResolver = { snippetId ->
                runCatching {
                    val snippet = snippetRepository.getSnippetById(snippetId)
                    if (snippet != null && snippet.command.isNotBlank()) {
                        snippet.command.split("\n").map { it.trimEnd('\r') }
                    } else {
                        null
                    }
                }.getOrNull()
            },
            portForwardRulesResolver = { hostId ->
                runCatching {
                    portForwardRepository.getRulesForHostOnce(hostId)
                }.getOrDefault(emptyList())
            },
            knownHostsFile = knownHostsFile,
            strictHostKeyChecking = true,
            onVerifyHostKey = { req -> hostKeyCoordinator.requestVerification(req) },
            serialPortGateway = serialPortGateway,
            localShellWorkingDir = context.filesDir,
            rttHudEnabledProvider = { settingsRepository.getSettings().showRttHudEnabled },
            appSettingsProvider = { settingsRepository.getSettings() },
            onSelectSerialDevice = { devices -> serialSelectionCoordinator.requestSelection(devices) }
        )
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class TerminalBindsModule {

    @Binds
    abstract fun bindSftpStreamGateway(
        impl: AndroidSftpStreamGateway
    ): SftpStreamGateway
}
