package io.github.frank94chan.bastionterm.core.database;

import android.content.Context;
import android.util.Log;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.TypeConverters;

import io.github.frank94chan.bastionterm.core.database.converter.AppTypeConverters;
import io.github.frank94chan.bastionterm.core.database.dao.HostDao;
import io.github.frank94chan.bastionterm.core.database.dao.HostGroupDao;
import io.github.frank94chan.bastionterm.core.database.dao.IdentityDao;
import io.github.frank94chan.bastionterm.core.database.dao.KeyPairDao;
import io.github.frank94chan.bastionterm.core.database.dao.PortForwardDao;
import io.github.frank94chan.bastionterm.core.database.dao.SnippetDao;
import io.github.frank94chan.bastionterm.core.database.entity.HostEntity;
import io.github.frank94chan.bastionterm.core.database.entity.HostGroupEntity;
import io.github.frank94chan.bastionterm.core.database.entity.IdentityEntity;
import io.github.frank94chan.bastionterm.core.database.entity.KeyPairEntity;
import io.github.frank94chan.bastionterm.core.database.entity.PortForwardEntity;
import io.github.frank94chan.bastionterm.core.database.entity.SnippetEntity;

import net.zetetic.database.sqlcipher.SupportOpenHelperFactory;

import java.io.File;
import java.util.Arrays;

@Database(
    entities = {
        HostEntity.class,
        IdentityEntity.class,
        KeyPairEntity.class,
        HostGroupEntity.class,
        PortForwardEntity.class,
        SnippetEntity.class
    },
    version = 1,
    exportSchema = true
)
@TypeConverters({AppTypeConverters.class})
public abstract class AppDatabase extends RoomDatabase {

    private static final String TAG = "AppDatabase";
    public abstract HostDao hostDao();
    public abstract IdentityDao identityDao();
    public abstract KeyPairDao keyPairDao();
    public abstract HostGroupDao hostGroupDao();
    public abstract PortForwardDao portForwardDao();
    public abstract SnippetDao snippetDao();

    public static final String DB_NAME = "bastionterm.db";
    private static volatile AppDatabase INSTANCE;

    /**
     * 加密数据库无法解开或已损坏异常（严禁静默覆盖丢库，交由上层 UI 提示用户隔离或从 .btvault 备份恢复）。
     */
    public static class DatabaseCorruptedException extends IllegalStateException {
        public final String databasePath;

        public DatabaseCorruptedException(String message, String databasePath, Throwable cause) {
            super(message, cause);
            this.databasePath = databasePath;
        }
    }

    public static AppDatabase getInstance(Context context) {
        if (INSTANCE != null) {
            return INSTANCE;
        }
        byte[] key;
        try {
            key = DatabaseKeyProvider.INSTANCE.getOrCreateDatabaseKey(context.getApplicationContext());
        } catch (Throwable t) {
            if (t instanceof DatabaseKeyException) {
                throw (DatabaseKeyException) t;
            }
            throw new DatabaseKeyException("无法获取或解密数据库主密钥，已阻止降级为明文数据库", t);
        }
        if (key == null || key.length != 32) {
            if (key != null) Arrays.fill(key, (byte) 0);
            throw new DatabaseKeyException("数据库主密钥缺失或长度非法，已阻止降级为明文数据库", null);
        }
        try {
            return getInstance(context, key);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    public static AppDatabase getInstance(Context context, byte[] dbKey) {
        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = openAndVerifyDatabase(context.getApplicationContext(), dbKey);
                }
            }
        }
        return INSTANCE;
    }

    /**
     * 当且仅当用户在容灾恢复弹窗显式确认“隔离损坏库并重建空库”后调用，确保任何正常异常均不默默丢数据。
     */
    public static synchronized AppDatabase quarantineAndReset(Context context) {
        return quarantineAndReset(context, false);
    }

    public static synchronized AppDatabase quarantineAndReset(Context context, boolean resetMasterKey) {
        Context appCtx = context.getApplicationContext();
        if (INSTANCE != null) {
            try {
                INSTANCE.close();
            } catch (Throwable ignored) {}
            INSTANCE = null;
        }
        File dbFile = appCtx.getDatabasePath(DB_NAME);
        File parentDir = dbFile.getParentFile();
        if (dbFile.exists() && parentDir != null) {
            File corrupted = new File(parentDir, dbFile.getName() + ".corrupted." + System.currentTimeMillis());
            dbFile.renameTo(corrupted);
            new File(parentDir, dbFile.getName() + "-wal").delete();
            new File(parentDir, dbFile.getName() + "-shm").delete();
            new File(parentDir, dbFile.getName() + "-journal").delete();
        }
        if (resetMasterKey) {
            DatabaseKeyProvider.INSTANCE.resetCorruptedKey(appCtx);
        }
        return getInstance(appCtx);
    }

    public static synchronized File getDatabaseFile(Context context) {
        return context.getApplicationContext().getDatabasePath(DB_NAME);
    }

    private static AppDatabase openAndVerifyDatabase(Context context, byte[] dbKey) {
        File dbFile = context.getDatabasePath(DB_NAME);
        if (dbKey == null || dbKey.length != 32) {
            throw new DatabaseKeyException("未提供合法的 256-bit 数据库加密主密钥", null);
        }

        // 若是旧版未加密明文库，先使用统一 Raw Key 规格导出为密文库
        if (SqlCipherMigrator.isPlaintextDatabase(dbFile)) {
            boolean migrated = SqlCipherMigrator.tryMigratePlaintextToEncrypted(context, dbFile, dbKey);
            if (!migrated) {
                throw new DatabaseCorruptedException(
                    "旧版明文数据库向 SQLCipher 迁移失败，已保留原文件以防数据丢失",
                    dbFile.getAbsolutePath(),
                    null
                );
            }
        }

        AppDatabase candidate = buildRoomWithRawKey(context, dbKey);
        try {
            candidate.getOpenHelper().getWritableDatabase();
            return candidate;
        } catch (Throwable firstErr) {
            Log.w(TAG, "Raw Key 初次探测打开数据库失败，检测是否需要从旧版 PBKDF2 升级: " + firstErr.getMessage());
            try {
                candidate.close();
            } catch (Throwable ignored) {}

            // 尝试兼容旧版 32B PBKDF2 加密库并在打开成功后立即 PRAGMA rekey 为标准 Raw Key
            if (dbFile.exists() && SqlCipherMigrator.tryRekeyLegacyBinaryPassphraseToRawKey(context, dbFile, dbKey)) {
                AppDatabase rekeyedDb = buildRoomWithRawKey(context, dbKey);
                try {
                    rekeyedDb.getOpenHelper().getWritableDatabase();
                    return rekeyedDb;
                } catch (Throwable secondErr) {
                    try {
                        rekeyedDb.close();
                    } catch (Throwable ignored) {}
                    throw new DatabaseCorruptedException(
                        "数据库在 Rekey 升级后仍无法打开: " + secondErr.getLocalizedMessage(),
                        dbFile.getAbsolutePath(),
                        secondErr
                    );
                }
            }

            throw new DatabaseCorruptedException(
                "加密数据库无法解锁或文件已损坏 (" + firstErr.getLocalizedMessage() + ")，已保护现场未覆盖",
                dbFile.getAbsolutePath(),
                firstErr
            );
        }
    }

    private static AppDatabase buildRoomWithRawKey(Context context, byte[] dbKey) {
        try {
            System.loadLibrary("sqlcipher");
        } catch (Throwable ignored) {}

        byte[] rawSqlCipherKey = SqlCipherMigrator.formatRawKey(dbKey);
        SupportOpenHelperFactory factory = new SupportOpenHelperFactory(rawSqlCipherKey);

        return Room.databaseBuilder(context, AppDatabase.class, DB_NAME)
            .fallbackToDestructiveMigration(false)
            .openHelperFactory(factory)
            .build();
    }
}
