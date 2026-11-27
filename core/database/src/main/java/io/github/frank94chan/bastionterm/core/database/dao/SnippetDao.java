package io.github.frank94chan.bastionterm.core.database.dao;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Query;
import androidx.room.Upsert;

import io.github.frank94chan.bastionterm.core.database.entity.SnippetEntity;

import java.util.List;
import kotlinx.coroutines.flow.Flow;

@Dao
public interface SnippetDao {
    @Query("SELECT * FROM snippets ORDER BY title ASC")
    Flow<List<SnippetEntity>> getAllSnippetsFlow();

    @Query("SELECT * FROM snippets WHERE id = :id LIMIT 1")
    SnippetEntity getSnippetById(String id);

    @Query("SELECT * FROM snippets ORDER BY title ASC")
    List<SnippetEntity> getAllSnippets();

    @Upsert
    void insertSnippet(SnippetEntity snippet);

    @Upsert
    void insertSnippets(List<SnippetEntity> snippets);

    @Delete
    void deleteSnippet(SnippetEntity snippet);
}
