package io.github.frank94chan.bastionterm.core.database.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import io.github.frank94chan.bastionterm.core.model.AntiIdleMode;
import io.github.frank94chan.bastionterm.core.model.BackspaceMode;
import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol;
import io.github.frank94chan.bastionterm.core.model.Host;
import io.github.frank94chan.bastionterm.core.model.MoshConfig;
import io.github.frank94chan.bastionterm.core.model.SerialConfig;
import io.github.frank94chan.bastionterm.core.model.TelnetConfig;

import java.util.Collections;
import java.util.List;

@Entity(
    tableName = "hosts",
    foreignKeys = {
        @ForeignKey(
            entity = HostEntity.class,
            parentColumns = "id",
            childColumns = "jumpHostId",
            onDelete = ForeignKey.SET_NULL,
            onUpdate = ForeignKey.CASCADE
        ),
        @ForeignKey(
            entity = IdentityEntity.class,
            parentColumns = "id",
            childColumns = "identityId",
            onDelete = ForeignKey.SET_NULL,
            onUpdate = ForeignKey.CASCADE
        ),
        @ForeignKey(
            entity = HostGroupEntity.class,
            parentColumns = "id",
            childColumns = "groupId",
            onDelete = ForeignKey.SET_NULL,
            onUpdate = ForeignKey.CASCADE
        ),
        @ForeignKey(
            entity = SnippetEntity.class,
            parentColumns = "id",
            childColumns = "snippetId",
            onDelete = ForeignKey.SET_NULL,
            onUpdate = ForeignKey.CASCADE
        )
    },
    indices = {
        @Index("hostname"),
        @Index("groupId"),
        @Index("identityId"),
        @Index("snippetId"),
        @Index("jumpHostId")
    }
)
public class HostEntity {
    @PrimaryKey @NonNull
    public String id;
    public String label;
    public String hostname;
    public int port;
    public ConnectionProtocol protocol;
    public String identityId;
    public String jumpHostId;
    public String groupId;
    public List<String> tags;
    public String colorTagHex;
    public String snippetId;
    public List<String> autoRunCommands;
    public String customFont;
    public int fontSizeSp;
    public String colorSchemeName;
    public int keepAliveIntervalSeconds;
    public BackspaceMode backspaceMode;
    public String extraKeysProfileId;
    public String highlightGroupName;
    public String notes;
    public long createdAtEpochMs;
    public boolean legacyAlgorithmsEnabled;
    public SerialConfig serialConfig;
    public TelnetConfig telnetConfig;
    public MoshConfig moshConfig;
    public AntiIdleMode antiIdleMode;
    public Integer antiIdleIntervalSeconds;
    public String antiIdleCustomString;

    public HostEntity() {}

    @Ignore
    public HostEntity(@NonNull String id, String label, String hostname, int port,
                      ConnectionProtocol protocol, String identityId, String jumpHostId,
                      String groupId, List<String> tags, String colorTagHex, String snippetId,
                      List<String> autoRunCommands,
                      String customFont, int fontSizeSp, String colorSchemeName,
                      int keepAliveIntervalSeconds, BackspaceMode backspaceMode,
                      String extraKeysProfileId, String highlightGroupName, String notes, long createdAtEpochMs) {
        this(id, label, hostname, port, protocol, identityId, jumpHostId, groupId, tags, colorTagHex,
                snippetId, autoRunCommands, customFont, fontSizeSp, colorSchemeName,
                keepAliveIntervalSeconds, backspaceMode, extraKeysProfileId, highlightGroupName,
                notes, createdAtEpochMs, false, null, null, null);
    }

    @Ignore
    public HostEntity(@NonNull String id, String label, String hostname, int port,
                      ConnectionProtocol protocol, String identityId, String jumpHostId,
                      String groupId, List<String> tags, String colorTagHex, String snippetId,
                      List<String> autoRunCommands,
                      String customFont, int fontSizeSp, String colorSchemeName,
                      int keepAliveIntervalSeconds, BackspaceMode backspaceMode,
                      String extraKeysProfileId, String highlightGroupName, String notes,
                      long createdAtEpochMs, boolean legacyAlgorithmsEnabled) {
        this(id, label, hostname, port, protocol, identityId, jumpHostId, groupId, tags, colorTagHex,
                snippetId, autoRunCommands, customFont, fontSizeSp, colorSchemeName,
                keepAliveIntervalSeconds, backspaceMode, extraKeysProfileId, highlightGroupName,
                notes, createdAtEpochMs, legacyAlgorithmsEnabled, null, null, null);
    }

    @Ignore
    public HostEntity(@NonNull String id, String label, String hostname, int port,
                      ConnectionProtocol protocol, String identityId, String jumpHostId,
                      String groupId, List<String> tags, String colorTagHex, String snippetId,
                      List<String> autoRunCommands,
                      String customFont, int fontSizeSp, String colorSchemeName,
                      int keepAliveIntervalSeconds, BackspaceMode backspaceMode,
                      String extraKeysProfileId, String highlightGroupName, String notes,
                      long createdAtEpochMs, boolean legacyAlgorithmsEnabled,
                      SerialConfig serialConfig, TelnetConfig telnetConfig, MoshConfig moshConfig) {
        this(id, label, hostname, port, protocol, identityId, jumpHostId, groupId, tags, colorTagHex,
                snippetId, autoRunCommands, customFont, fontSizeSp, colorSchemeName,
                keepAliveIntervalSeconds, backspaceMode, extraKeysProfileId, highlightGroupName,
                notes, createdAtEpochMs, legacyAlgorithmsEnabled, serialConfig, telnetConfig, moshConfig,
                null, null, null);
    }

    @Ignore
    public HostEntity(@NonNull String id, String label, String hostname, int port,
                      ConnectionProtocol protocol, String identityId, String jumpHostId,
                      String groupId, List<String> tags, String colorTagHex, String snippetId,
                      List<String> autoRunCommands,
                      String customFont, int fontSizeSp, String colorSchemeName,
                      int keepAliveIntervalSeconds, BackspaceMode backspaceMode,
                      String extraKeysProfileId, String highlightGroupName, String notes,
                      long createdAtEpochMs, boolean legacyAlgorithmsEnabled,
                      SerialConfig serialConfig, TelnetConfig telnetConfig, MoshConfig moshConfig,
                      AntiIdleMode antiIdleMode, Integer antiIdleIntervalSeconds, String antiIdleCustomString) {
        this.id = id;
        this.label = label;
        this.hostname = hostname;
        this.port = port;
        this.protocol = protocol;
        this.identityId = identityId;
        this.jumpHostId = jumpHostId;
        this.groupId = groupId;
        this.tags = tags != null ? tags : Collections.emptyList();
        this.colorTagHex = colorTagHex;
        this.snippetId = snippetId;
        this.autoRunCommands = autoRunCommands != null ? autoRunCommands : Collections.emptyList();
        this.customFont = customFont;
        this.fontSizeSp = fontSizeSp;
        this.colorSchemeName = colorSchemeName;
        this.keepAliveIntervalSeconds = keepAliveIntervalSeconds;
        this.backspaceMode = backspaceMode != null ? backspaceMode : BackspaceMode.DEL_ASCII_127;
        this.extraKeysProfileId = extraKeysProfileId;
        this.highlightGroupName = highlightGroupName;
        this.notes = notes != null ? notes : "";
        this.createdAtEpochMs = createdAtEpochMs;
        this.legacyAlgorithmsEnabled = legacyAlgorithmsEnabled;
        this.serialConfig = serialConfig;
        this.telnetConfig = telnetConfig;
        this.moshConfig = moshConfig;
        this.antiIdleMode = antiIdleMode;
        this.antiIdleIntervalSeconds = antiIdleIntervalSeconds;
        this.antiIdleCustomString = antiIdleCustomString;
    }

    public Host toDomain() {
        return new Host(
            id, label, hostname, port, protocol, identityId, jumpHostId, groupId,
            tags != null ? tags : Collections.emptyList(),
            colorTagHex,
            snippetId,
            autoRunCommands != null ? autoRunCommands : Collections.emptyList(),
            customFont, fontSizeSp, colorSchemeName,
            keepAliveIntervalSeconds,
            backspaceMode != null ? backspaceMode : BackspaceMode.DEL_ASCII_127,
            extraKeysProfileId, highlightGroupName, notes != null ? notes : "", createdAtEpochMs,
            legacyAlgorithmsEnabled, serialConfig, telnetConfig, moshConfig,
            antiIdleMode, antiIdleIntervalSeconds, antiIdleCustomString
        );
    }

    public static HostEntity fromDomain(Host host) {
        return new HostEntity(
            host.getId(), host.getLabel(), host.getHostname(), host.getPort(),
            host.getProtocol(), host.getIdentityId(), host.getJumpHostId(), host.getGroupId(),
            host.getTags(), host.getColorTagHex(), host.getSnippetId(), host.getAutoRunCommands(),
            host.getCustomFont(), host.getFontSizeSp(), host.getColorSchemeName(),
            host.getKeepAliveIntervalSeconds(), host.getBackspaceMode(),
            host.getExtraKeysProfileId(), host.getHighlightGroupName(), host.getNotes(),
            host.getCreatedAtEpochMs(), host.getLegacyAlgorithmsEnabled(),
            host.getSerialConfig(), host.getTelnetConfig(), host.getMoshConfig(),
            host.getAntiIdleMode(), host.getAntiIdleIntervalSeconds(), host.getAntiIdleCustomString()
        );
    }
}
