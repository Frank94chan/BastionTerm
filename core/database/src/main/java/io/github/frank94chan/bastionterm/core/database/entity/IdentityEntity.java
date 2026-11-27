package io.github.frank94chan.bastionterm.core.database.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import io.github.frank94chan.bastionterm.core.model.AuthType;
import io.github.frank94chan.bastionterm.core.model.Identity;

@Entity(
    tableName = "identities",
    foreignKeys = {
        @ForeignKey(
            entity = KeyPairEntity.class,
            parentColumns = "id",
            childColumns = "keyId",
            onDelete = ForeignKey.SET_NULL,
            onUpdate = ForeignKey.CASCADE
        )
    },
    indices = {
        @Index("keyId")
    }
)
public class IdentityEntity {
    @PrimaryKey @NonNull
    public String id;
    public String title;
    public String username;
    public AuthType authType;
    public String encryptedPassword;
    public String keyId;
    public String encryptedPassphrase;
    public boolean isDefault;

    public IdentityEntity() {}

    @Ignore
    public IdentityEntity(@NonNull String id, String title, String username, AuthType authType,
                          String encryptedPassword, String keyId, String encryptedPassphrase, boolean isDefault) {
        this.id = id;
        this.title = title;
        this.username = username;
        this.authType = authType;
        this.encryptedPassword = encryptedPassword;
        this.keyId = keyId;
        this.encryptedPassphrase = encryptedPassphrase;
        this.isDefault = isDefault;
    }

    public Identity toDomain() {
        return toDomain(encryptedPassword, encryptedPassphrase);
    }

    public Identity toDomain(String plainPassword, String plainPassphrase) {
        return new Identity(id, title, username, authType, plainPassword, keyId, plainPassphrase, isDefault);
    }

    public static IdentityEntity fromDomain(Identity identity) {
        return new IdentityEntity(
            identity.getId(),
            identity.getTitle(),
            identity.getUsername(),
            identity.getAuthType(),
            identity.getPlainPassword(),
            identity.getKeyId(),
            identity.getPassphrase(),
            identity.isDefault()
        );
    }
}
