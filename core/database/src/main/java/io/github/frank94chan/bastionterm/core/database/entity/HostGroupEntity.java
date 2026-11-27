package io.github.frank94chan.bastionterm.core.database.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import io.github.frank94chan.bastionterm.core.model.HostGroup;

@Entity(
    tableName = "host_groups",
    foreignKeys = {
        @ForeignKey(
            entity = HostGroupEntity.class,
            parentColumns = "id",
            childColumns = "parentId",
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.CASCADE
        )
    },
    indices = {
        @Index("parentId")
    }
)
public class HostGroupEntity {
    @PrimaryKey @NonNull
    public String id;
    public String name;
    public String parentId;
    public String colorHex;

    public HostGroupEntity() {}

    @Ignore
    public HostGroupEntity(@NonNull String id, String name, String parentId, String colorHex) {
        this.id = id;
        this.name = name;
        this.parentId = parentId;
        this.colorHex = colorHex;
    }

    public HostGroup toDomain() {
        return new HostGroup(id, name, parentId, colorHex);
    }

    public static HostGroupEntity fromDomain(HostGroup g) {
        return new HostGroupEntity(g.getId(), g.getName(), g.getParentId(), g.getColorHex());
    }
}
