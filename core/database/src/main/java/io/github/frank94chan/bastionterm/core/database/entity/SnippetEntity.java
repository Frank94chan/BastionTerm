package io.github.frank94chan.bastionterm.core.database.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

import io.github.frank94chan.bastionterm.core.model.Snippet;

import java.util.Collections;
import java.util.List;

@Entity(tableName = "snippets")
public class SnippetEntity {
    @PrimaryKey @NonNull
    public String id;
    public String title;
    public String command;
    public String description;
    public List<String> tags;
    public boolean isMacro;

    public SnippetEntity() {}

    @Ignore
    public SnippetEntity(@NonNull String id, String title, String command, String description,
                         List<String> tags, boolean isMacro) {
        this.id = id;
        this.title = title;
        this.command = command;
        this.description = description != null ? description : "";
        this.tags = tags != null ? tags : Collections.emptyList();
        this.isMacro = isMacro;
    }

    public Snippet toDomain() {
        return new Snippet(id, title, command, description != null ? description : "", tags != null ? tags : Collections.emptyList(), isMacro);
    }

    public static SnippetEntity fromDomain(Snippet s) {
        return new SnippetEntity(s.getId(), s.getTitle(), s.getCommand(), s.getDescription(), s.getTags(), s.isMacro());
    }
}
