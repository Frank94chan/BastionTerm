package io.github.frank94chan.bastionterm.core.database.dao;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Query;
import androidx.room.Upsert;

import io.github.frank94chan.bastionterm.core.database.entity.PortForwardEntity;

import java.util.List;
import kotlinx.coroutines.flow.Flow;

@Dao
public interface PortForwardDao {
    @Query("SELECT * FROM port_forwards")
    Flow<List<PortForwardEntity>> getAllPortForwardsFlow();

    @Query("SELECT * FROM port_forwards WHERE hostId = :hostId")
    Flow<List<PortForwardEntity>> getPortForwardsForHostFlow(String hostId);

    @Query("SELECT * FROM port_forwards WHERE hostId = :hostId")
    List<PortForwardEntity> getPortForwardsForHostSync(String hostId);

    @Upsert
    void insertPortForward(PortForwardEntity rule);

    @Upsert
    void insertPortForwards(List<PortForwardEntity> rules);

    @Delete
    void deletePortForward(PortForwardEntity rule);

    @Query("DELETE FROM port_forwards WHERE hostId = :hostId")
    void deletePortForwardsByHostId(String hostId);
}
