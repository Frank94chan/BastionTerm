package io.github.frank94chan.bastionterm.core.database.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import io.github.frank94chan.bastionterm.core.model.ForwardType;
import io.github.frank94chan.bastionterm.core.model.PortForwardRule;

@Entity(
    tableName = "port_forwards",
    foreignKeys = {
        @ForeignKey(
            entity = HostEntity.class,
            parentColumns = "id",
            childColumns = "hostId",
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.CASCADE
        )
    },
    indices = {
        @Index("hostId")
    }
)
public class PortForwardEntity {
    @PrimaryKey @NonNull
    public String id;
    public String hostId;
    public String name;
    public ForwardType forwardType;
    public String bindAddress;
    public int bindPort;
    public String targetHost;
    public int targetPort;
    public boolean autoStart;

    public PortForwardEntity() {}

    @Ignore
    public PortForwardEntity(@NonNull String id, String hostId, String name, ForwardType forwardType,
                             String bindAddress, int bindPort, String targetHost, int targetPort, boolean autoStart) {
        this.id = id;
        this.hostId = hostId;
        this.name = name;
        this.forwardType = forwardType;
        this.bindAddress = bindAddress;
        this.bindPort = bindPort;
        this.targetHost = targetHost;
        this.targetPort = targetPort;
        this.autoStart = autoStart;
    }

    public PortForwardRule toDomain() {
        return new PortForwardRule(id, hostId, name, forwardType, bindAddress, bindPort, targetHost, targetPort, autoStart);
    }

    public static PortForwardEntity fromDomain(PortForwardRule p) {
        return new PortForwardEntity(p.getId(), p.getHostId(), p.getName(), p.getForwardType(),
                p.getBindAddress(), p.getBindPort(), p.getTargetHost(), p.getTargetPort(), p.getAutoStart());
    }
}
