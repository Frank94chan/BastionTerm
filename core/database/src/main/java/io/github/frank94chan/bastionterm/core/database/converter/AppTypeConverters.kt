package io.github.frank94chan.bastionterm.core.database.converter

import androidx.room.TypeConverter
import io.github.frank94chan.bastionterm.core.model.AntiIdleMode
import io.github.frank94chan.bastionterm.core.model.AuthType
import io.github.frank94chan.bastionterm.core.model.BackspaceMode
import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.ForwardType
import io.github.frank94chan.bastionterm.core.model.KeyType
import io.github.frank94chan.bastionterm.core.model.MoshConfig
import io.github.frank94chan.bastionterm.core.model.SerialConfig
import io.github.frank94chan.bastionterm.core.model.TelnetConfig
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Room 数据库类型转换器 (TypeConverters)
 * 基于 kotlinx.serialization 实现，彻底杜绝 JVM 单元测试下 org.json.JSONArray 的 Android Stub 异常
 */
object AppTypeConverters {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @TypeConverter
    @JvmStatic
    fun fromStringList(list: List<String?>?): String {
        if (list.isNullOrEmpty()) return "[]"
        return try {
            val nonNull = list.filterNotNull()
            json.encodeToString(nonNull)
        } catch (_: Exception) {
            "[]"
        }
    }

    @TypeConverter
    @JvmStatic
    fun toStringList(value: String?): List<String> {
        if (value.isNullOrBlank()) return emptyList()
        val trimmed = value.trim()
        if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
            try {
                return json.decodeFromString<List<String>>(trimmed)
            } catch (_: Exception) {
                // 回退到逗号分隔解析
            }
        }
        return trimmed.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    @TypeConverter
    @JvmStatic
    fun fromProtocol(protocol: ConnectionProtocol?): String {
        return protocol?.name ?: ConnectionProtocol.SSH2.name
    }

    @TypeConverter
    @JvmStatic
    fun toProtocol(value: String?): ConnectionProtocol {
        return try {
            ConnectionProtocol.valueOf(value ?: ConnectionProtocol.SSH2.name)
        } catch (_: Exception) {
            ConnectionProtocol.SSH2
        }
    }

    @TypeConverter
    @JvmStatic
    fun fromAuthType(authType: AuthType?): String {
        return authType?.name ?: AuthType.PASSWORD.name
    }

    @TypeConverter
    @JvmStatic
    fun toAuthType(value: String?): AuthType {
        return try {
            AuthType.valueOf(value ?: AuthType.PASSWORD.name)
        } catch (_: Exception) {
            AuthType.PASSWORD
        }
    }

    @TypeConverter
    @JvmStatic
    fun fromKeyType(keyType: KeyType?): String {
        return keyType?.name ?: KeyType.ED25519.name
    }

    @TypeConverter
    @JvmStatic
    fun toKeyType(value: String?): KeyType {
        return try {
            KeyType.valueOf(value ?: KeyType.ED25519.name)
        } catch (_: Exception) {
            KeyType.ED25519
        }
    }

    @TypeConverter
    @JvmStatic
    fun fromForwardType(forwardType: ForwardType?): String {
        return forwardType?.name ?: ForwardType.LOCAL.name
    }

    @TypeConverter
    @JvmStatic
    fun toForwardType(value: String?): ForwardType {
        return try {
            ForwardType.valueOf(value ?: ForwardType.LOCAL.name)
        } catch (_: Exception) {
            ForwardType.LOCAL
        }
    }

    @TypeConverter
    @JvmStatic
    fun fromBackspaceMode(mode: BackspaceMode?): String {
        return mode?.name ?: BackspaceMode.DEL_ASCII_127.name
    }

    @TypeConverter
    @JvmStatic
    fun toBackspaceMode(value: String?): BackspaceMode {
        return try {
            BackspaceMode.valueOf(value ?: BackspaceMode.DEL_ASCII_127.name)
        } catch (_: Exception) {
            BackspaceMode.DEL_ASCII_127
        }
    }

    @TypeConverter
    @JvmStatic
    fun fromSerialConfig(config: SerialConfig?): String? {
        if (config == null) return null
        return try {
            json.encodeToString(config)
        } catch (_: Exception) {
            null
        }
    }

    @TypeConverter
    @JvmStatic
    fun toSerialConfig(value: String?): SerialConfig? {
        if (value.isNullOrBlank()) return null
        return try {
            json.decodeFromString<SerialConfig>(value)
        } catch (_: Exception) {
            null
        }
    }

    @TypeConverter
    @JvmStatic
    fun fromTelnetConfig(config: TelnetConfig?): String? {
        if (config == null) return null
        return try {
            json.encodeToString(config)
        } catch (_: Exception) {
            null
        }
    }

    @TypeConverter
    @JvmStatic
    fun toTelnetConfig(value: String?): TelnetConfig? {
        if (value.isNullOrBlank()) return null
        return try {
            json.decodeFromString<TelnetConfig>(value)
        } catch (_: Exception) {
            null
        }
    }

    @TypeConverter
    @JvmStatic
    fun fromMoshConfig(config: MoshConfig?): String? {
        if (config == null) return null
        return try {
            json.encodeToString(config)
        } catch (_: Exception) {
            null
        }
    }

    @TypeConverter
    @JvmStatic
    fun toMoshConfig(value: String?): MoshConfig? {
        if (value.isNullOrBlank()) return null
        return try {
            json.decodeFromString<MoshConfig>(value)
        } catch (_: Exception) {
            null
        }
    }

    @TypeConverter
    @JvmStatic
    fun fromAntiIdleMode(mode: AntiIdleMode?): String? {
        return mode?.name
    }

    @TypeConverter
    @JvmStatic
    fun toAntiIdleMode(value: String?): AntiIdleMode? {
        if (value.isNullOrBlank()) return null
        return try {
            AntiIdleMode.valueOf(value)
        } catch (_: Exception) {
            null
        }
    }
}

