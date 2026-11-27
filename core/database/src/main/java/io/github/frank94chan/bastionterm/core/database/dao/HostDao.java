package io.github.frank94chan.bastionterm.core.database.dao;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Query;
import androidx.room.Update;
import androidx.room.Upsert;

import io.github.frank94chan.bastionterm.core.database.entity.HostEntity;

import java.util.List;
import kotlinx.coroutines.flow.Flow;

@Dao
public interface HostDao {
    @Query("SELECT * FROM hosts ORDER BY label ASC")
    Flow<List<HostEntity>> getAllHostsFlow();

    @Query("SELECT * FROM hosts WHERE id = :id")
    HostEntity getHostById(String id);

    @Query("SELECT * FROM hosts WHERE groupId = :groupId")
    Flow<List<HostEntity>> getHostsByGroupFlow(String groupId);

    @Upsert
    void insertHost(HostEntity host);

    @Upsert
    void insertHosts(List<HostEntity> hosts);

    @Update
    void updateHost(HostEntity host);

    @Update
    void updateHosts(List<HostEntity> hosts);

    @Delete
    void deleteHost(HostEntity host);

    @Delete
    void deleteHosts(List<HostEntity> hosts);

    @Query("DELETE FROM hosts WHERE id = :id")
    void deleteHostById(String id);
}
