package io.github.frank94chan.bastionterm.core.database.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

import io.github.frank94chan.bastionterm.core.model.KeyPair;
import io.github.frank94chan.bastionterm.core.model.KeyType;

@Entity(tableName = "key_pairs")
public class KeyPairEntity {
    @PrimaryKey @NonNull
    public String id;
    public String alias;
    public KeyType keyType;
    public String encryptedPrivateKey;
    public String publicKeyOpenSsh;
    public String fingerprintSha256;
    public String encryptedPassphrase;
    public long createdAtEpochMs;

    public KeyPairEntity() {}

    @Ignore
    public KeyPairEntity(@NonNull String id, String alias, KeyType keyType, String encryptedPrivateKey,
                         String publicKeyOpenSsh, String fingerprintSha256, String encryptedPassphrase, long createdAtEpochMs) {
        this.id = id;
        this.alias = alias;
        this.keyType = keyType;
        this.encryptedPrivateKey = encryptedPrivateKey;
        this.publicKeyOpenSsh = publicKeyOpenSsh;
        this.fingerprintSha256 = fingerprintSha256;
        this.encryptedPassphrase = encryptedPassphrase;
        this.createdAtEpochMs = createdAtEpochMs;
    }

    public KeyPair toDomain() {
        return toDomain(encryptedPrivateKey, encryptedPassphrase);
    }

    public KeyPair toDomain(String plainPrivateKey, String plainPassphrase) {
        return new KeyPair(id, alias, keyType, plainPrivateKey != null ? plainPrivateKey : "",
                publicKeyOpenSsh != null ? publicKeyOpenSsh : "", fingerprintSha256 != null ? fingerprintSha256 : "",
                plainPassphrase, createdAtEpochMs);
    }

    public static KeyPairEntity fromDomain(KeyPair kp) {
        return new KeyPairEntity(
            kp.getId(),
            kp.getAlias(),
            kp.getKeyType(),
            kp.getPrivateKeyOpenSsh(),
            kp.getPublicKeyOpenSsh(),
            kp.getFingerprintSha256(),
            kp.getPassphrase(),
            kp.getCreatedAtEpochMs()
        );
    }
}
