package io.github.frank94chan.bastionterm.core.database.dao;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Query;
import androidx.room.Upsert;

import io.github.frank94chan.bastionterm.core.database.entity.KeyPairEntity;

import java.util.List;
import kotlinx.coroutines.flow.Flow;

@Dao
public interface KeyPairDao {
    @Query("SELECT * FROM key_pairs ORDER BY alias ASC")
    Flow<List<KeyPairEntity>> getAllKeyPairsFlow();

    @Query("SELECT * FROM key_pairs WHERE id = :id")
    KeyPairEntity getKeyPairById(String id);

    @Upsert
    void insertKeyPair(KeyPairEntity keyPair);

    @Upsert
    void insertKeyPairs(List<KeyPairEntity> keyPairs);

    @Delete
    void deleteKeyPair(KeyPairEntity keyPair);
}
