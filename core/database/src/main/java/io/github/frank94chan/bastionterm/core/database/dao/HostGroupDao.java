package io.github.frank94chan.bastionterm.core.database.dao;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Query;
import androidx.room.Update;
import androidx.room.Upsert;

import io.github.frank94chan.bastionterm.core.database.entity.HostGroupEntity;

import java.util.List;
import kotlinx.coroutines.flow.Flow;

@Dao
public interface HostGroupDao {
    @Query("SELECT * FROM host_groups ORDER BY name ASC")
    Flow<List<HostGroupEntity>> getAllGroupsFlow();

    @Upsert
    void insertGroup(HostGroupEntity group);

    @Upsert
    void insertGroups(List<HostGroupEntity> groups);

    @Update
    void updateGroup(HostGroupEntity group);

    @Delete
    void deleteGroup(HostGroupEntity group);

    @Query("DELETE FROM host_groups WHERE id = :id")
    void deleteGroupById(String id);
}
