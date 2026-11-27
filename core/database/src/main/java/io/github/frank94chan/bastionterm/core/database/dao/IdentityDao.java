package io.github.frank94chan.bastionterm.core.database.dao;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Query;
import androidx.room.Upsert;

import io.github.frank94chan.bastionterm.core.database.entity.IdentityEntity;

import java.util.List;
import kotlinx.coroutines.flow.Flow;

@Dao
public interface IdentityDao {
    @Query("SELECT * FROM identities ORDER BY title ASC")
    Flow<List<IdentityEntity>> getAllIdentitiesFlow();

    @Query("SELECT * FROM identities WHERE id = :id")
    IdentityEntity getIdentityById(String id);

    @Upsert
    void insertIdentity(IdentityEntity identity);

    @Upsert
    void insertIdentities(List<IdentityEntity> identities);

    @Delete
    void deleteIdentity(IdentityEntity identity);
}
