package io.github.frank94chan.bastionterm.feature.sync.importer

import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.StringReader
import java.nio.charset.Charset
import javax.xml.parsers.DocumentBuilderFactory

/**
 * SecureCRT XML 格式会话配置解析引擎
 * 支持 SecureCRT 官方 VanDyke <key>/<string>/<dword> 格式、Element 标签式、Entry 键值对式与 Attribute 属性式等全形态变体
 * 内置 UTF-8 BOM 自动剥离与 GBK/GB2312/GB18030/UTF-16 编码自适应
 * 具备健壮的 XXE 实体防御、文件体积边读边限流与多级目录递归防爆栈保护
 */
class SecureCrtXmlParser {

    companion object {
        const val MAX_XML_SIZE = 10 * 1024 * 1024 // 10MB 硬上限
        const val MAX_FOLDER_DEPTH = 32 // XML 树递归层级上限，防爆栈
    }

    /**
     * 从字符串解析 SecureCRT XML 会话列表
     */
    fun parse(xmlContent: String): List<ImportedSessionItem> {
        val inputStream = ByteArrayInputStream(xmlContent.toByteArray(Charsets.UTF_8))
        return parse(inputStream)
    }

    /**
     * 从输入流解析 SecureCRT XML 会话列表 (流式边读边截断限制 + 自动探测编码 + XXE 防护)
     */
    fun parse(inputStream: InputStream): List<ImportedSessionItem> {
        val rawBytes = readBoundedBytes(inputStream, MAX_XML_SIZE)
        if (rawBytes.isEmpty()) return emptyList()

        // 1. 探测编码并移除 UTF-8 / UTF-16 BOM
        val (cleanedBytes, charset) = detectCharsetAndStripBom(rawBytes)
        val xmlString = String(cleanedBytes, charset)

        // 2. 使用安全加固的 DOM Parser 解析 (修复 HIGH-D03: 独立 try-catch 特性注入，防止 Android Expat 抛出异常后短路跳过后续防护)
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isIgnoringComments = true
            isExpandEntityReferences = false
            try { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) } catch (_: Throwable) {}
            try { setFeature("http://xml.org/sax/features/external-general-entities", false) } catch (_: Throwable) {}
            try { setFeature("http://xml.org/sax/features/external-parameter-entities", false) } catch (_: Throwable) {}
            try { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) } catch (_: Throwable) {}
            try { isXIncludeAware = false } catch (_: Throwable) {}
        }

        val builder = factory.newDocumentBuilder().apply {
            // 阻断任何外部 DTD/实体网络解析
            setEntityResolver { _, _ -> InputSource(StringReader("")) }
        }

        // 修复 HIGH-D03: 必须使用根据探测编码解码后的 xmlString 构造 InputSource 解析，严禁将 cleanedBytes 裸传给 ByteArrayInputStream 导致非 UTF-8 乱码
        val doc: Document = builder.parse(InputSource(StringReader(xmlString)))
        val root = doc.documentElement

        val resultList = mutableListOf<ImportedSessionItem>()
        traverseNodes(root, emptyList(), resultList, 0)
        return resultList
    }

    private fun readBoundedBytes(inputStream: InputStream, maxBytes: Int): ByteArray {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        var totalRead = 0
        while (true) {
            val read = inputStream.read(chunk)
            if (read == -1) break
            totalRead += read
            require(totalRead <= maxBytes) {
                "XML 文件大小超过了最大允许上限 (${maxBytes / 1024 / 1024} MB)"
            }
            buffer.write(chunk, 0, read)
        }
        return buffer.toByteArray()
    }

    private fun detectCharsetAndStripBom(bytes: ByteArray): Pair<ByteArray, Charset> {
        // UTF-8 BOM: EF BB BF
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return Pair(bytes.copyOfRange(3, bytes.size), Charsets.UTF_8)
        }
        // UTF-16LE BOM: FF FE
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return Pair(bytes.copyOfRange(2, bytes.size), Charsets.UTF_16LE)
        }
        // UTF-16BE BOM: FE FF
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return Pair(bytes.copyOfRange(2, bytes.size), Charsets.UTF_16BE)
        }

        // 检查头部 encoding 声明
        val headerPrefix = String(bytes.take(120).toByteArray(), Charsets.ISO_8859_1)
        val encodingMatch = Regex("""encoding=["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(headerPrefix)
        if (encodingMatch != null) {
            val encName = encodingMatch.groupValues[1].trim()
            try {
                val foundCharset = Charset.forName(encName)
                return Pair(bytes, foundCharset)
            } catch (_: Exception) {
            }
        }

        // 尝试优先 UTF-8，若包含非法 UTF-8 序列则降级为 GB18030 / GBK (Windows 常见中文导出)
        return try {
            val decoder = Charsets.UTF_8.newDecoder()
            decoder.decode(java.nio.ByteBuffer.wrap(bytes))
            Pair(bytes, Charsets.UTF_8)
        } catch (_: Exception) {
            try {
                Pair(bytes, Charset.forName("GB18030"))
            } catch (_: Exception) {
                Pair(bytes, Charsets.UTF_8)
            }
        }
    }

    private fun traverseNodes(
        element: Element,
        currentFolderPath: List<String>,
        resultList: MutableList<ImportedSessionItem>,
        currentDepth: Int
    ) {
        if (currentDepth > MAX_FOLDER_DEPTH) {
            return // 达到递归深度上限，停止深入防止 StackOverflowError
        }

        val childNodes = element.childNodes
        for (i in 0 until childNodes.length) {
            val node = childNodes.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val childElem = node as Element

            val tagName = childElem.tagName.lowercase()

            when (tagName) {
                // SecureCRT 官方标准格式: <key name="...">
                "key" -> {
                    val keyName = childElem.getAttribute("name").ifBlank { "未命名" }
                    if (keyName.equals("Sessions", ignoreCase = true) || keyName.equals("VanDyke", ignoreCase = true)) {
                        // 顶层 Sessions 根容器，不作为分组名加入路径
                        traverseNodes(childElem, currentFolderPath, resultList, currentDepth + 1)
                    } else {
                        // 判断此 <key> 是一个 Session 还是一个 Folder
                        val hasChildKey = hasChildElementWithTag(childElem, "key")
                        val isSession = hasSessionProperties(childElem)

                        if (isSession) {
                            val sessionItem = parseSessionElement(childElem, currentFolderPath)
                            if (sessionItem != null) {
                                resultList.add(sessionItem)
                            }
                        } else if (hasChildKey) {
                            // 是一个文件夹
                            val newPath = currentFolderPath + keyName
                            traverseNodes(childElem, newPath, resultList, currentDepth + 1)
                        } else {
                            // 尝试作为会话解析
                            val sessionItem = parseSessionElement(childElem, currentFolderPath)
                            if (sessionItem != null) {
                                resultList.add(sessionItem)
                            }
                        }
                    }
                }

                // 常见 XML 结构: <folder> / <group>
                "folder", "group", "category", "directory" -> {
                    val folderName = childElem.getAttribute("name").ifBlank {
                        childElem.getAttribute("label").ifBlank { "未命名文件夹" }
                    }
                    val newPath = currentFolderPath + folderName
                    traverseNodes(childElem, newPath, resultList, currentDepth + 1)
                }

                // 显式会话标签: <session> / <host>
                "session", "host", "connection", "item" -> {
                    val sessionItem = parseSessionElement(childElem, currentFolderPath)
                    if (sessionItem != null) {
                        resultList.add(sessionItem)
                    }
                }

                // 常见容器根节点: <sessions>, <vandyke>, <root>
                "sessions", "vandyke", "vandyke_config", "root", "config", "export" -> {
                    traverseNodes(childElem, currentFolderPath, resultList, currentDepth + 1)
                }

                else -> {
                    // 若节点包含 session / key / folder 子节点，继续向下探索
                    if (hasChildElementWithTag(childElem, "session") ||
                        hasChildElementWithTag(childElem, "key") ||
                        hasChildElementWithTag(childElem, "folder") ||
                        hasChildElementWithTag(childElem, "host")
                    ) {
                        traverseNodes(childElem, currentFolderPath, resultList, currentDepth + 1)
                    }
                }
            }
        }
    }

    private fun hasChildElementWithTag(element: Element, tagName: String): Boolean {
        val childNodes = element.childNodes
        for (i in 0 until childNodes.length) {
            val node = childNodes.item(i)
            if (node.nodeType == Node.ELEMENT_NODE) {
                if ((node as Element).tagName.equals(tagName, ignoreCase = true)) {
                    return true
                }
            }
        }
        return false
    }

    private fun hasSessionProperties(element: Element): Boolean {
        // 检查是否有直接属性
        if (element.hasAttribute("hostname") || element.hasAttribute("host") || element.hasAttribute("Hostname")) {
            return true
        }

        // 检查子元素中的属性名称 (string name="Hostname", entry name="Hostname", dword name="Port", etc.)
        val childNodes = element.childNodes
        for (i in 0 until childNodes.length) {
            val node = childNodes.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val elem = node as Element
            val nameAttr = elem.getAttribute("name").lowercase()
            if (nameAttr == "hostname" || nameAttr == "host" || nameAttr == "ip" ||
                nameAttr == "protocol name" || nameAttr.contains("port")
            ) {
                return true
            }
            val tagName = elem.tagName.lowercase()
            if (tagName == "hostname" || tagName == "host" || tagName == "ip") {
                return true
            }
        }
        return false
    }

    private fun parseSessionElement(
        sessionElem: Element,
        folderPath: List<String>
    ): ImportedSessionItem? {
        val nameAttr = sessionElem.getAttribute("name").ifBlank {
            sessionElem.getAttribute("label").ifBlank {
                sessionElem.getAttribute("session_name")
            }
        }

        // 收集所有子标签值与 <string name="..."> / <dword name="..."> / <entry name="..."> 键值对
        val tagValues = mutableMapOf<String, String>()
        val propValues = mutableMapOf<String, String>()

        val childNodes = sessionElem.childNodes
        for (i in 0 until childNodes.length) {
            val node = childNodes.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val elem = node as Element

            val tagName = elem.tagName.lowercase()
            val nameProp = elem.getAttribute("name").lowercase()
            val textContent = elem.textContent?.trim() ?: ""

            if (nameProp.isNotBlank()) {
                propValues[nameProp] = textContent
            }
            tagValues[tagName] = textContent
        }

        // 1. 提取主机别名 (Label / Session Name)
        val label = nameAttr.ifBlank {
            propValues["session name"] ?: propValues["name"] ?: tagValues["name"] ?: tagValues["label"] ?: "新建会话"
        }

        // 2. 提取主机地址 (Hostname / IP)
        val hostname = sessionElem.getAttribute("hostname").ifBlank {
            sessionElem.getAttribute("host").ifBlank {
                propValues["hostname"] ?: propValues["host"] ?: propValues["ip"] ?:
                tagValues["hostname"] ?: tagValues["host"] ?: tagValues["ip"] ?: ""
            }
        }

        if (hostname.isBlank()) {
            return null // 过滤无有效主机地址的空模板项 (如 Default Session)
        }

        // 3. 提取协议 (Protocol) 与对应默认端口
        val rawProtocol = sessionElem.getAttribute("protocol").ifBlank {
            propValues["protocol name"] ?: propValues["protocol"] ?:
            tagValues["protocol"] ?: "SSH2"
        }
        val protocol = when (rawProtocol.uppercase()) {
            "TELNET", "TELNET/SSL" -> ConnectionProtocol.TELNET
            "SERIAL" -> ConnectionProtocol.SERIAL
            "MOSH" -> ConnectionProtocol.MOSH
            else -> ConnectionProtocol.SSH2
        }

        // 4. 提取端口 (Port) - 支持十六进制 dword 与十进制
        val defaultPortString = when {
            rawProtocol.equals("TELNET/SSL", ignoreCase = true) -> "992"
            protocol == ConnectionProtocol.TELNET -> "23"
            protocol == ConnectionProtocol.SERIAL -> "0"
            else -> "22"
        }
        val rawPort = sessionElem.getAttribute("port").ifBlank {
            propValues["[ssh2] port"] ?: propValues["[ssh1] port"] ?:
            propValues["port"] ?: propValues["[telnet] port"] ?:
            tagValues["port"] ?: defaultPortString
        }
        val port = if (protocol == ConnectionProtocol.SERIAL) 0 else parsePort(rawPort)

        // 5. 提取用户名 (Username)
        val username = sessionElem.getAttribute("username").ifBlank {
            sessionElem.getAttribute("user").ifBlank {
                propValues["username"] ?: propValues["user"] ?:
                tagValues["username"] ?: tagValues["user"] ?: "root"
            }
        }.ifBlank { "root" }

        // 6. 提取描述备注 (Description)
        val description = sessionElem.getAttribute("description").ifBlank {
            propValues["description"] ?: propValues["comment"] ?:
            tagValues["description"] ?: tagValues["comment"] ?: ""
        }.takeIf { it.isNotBlank() }

        return ImportedSessionItem(
            label = label,
            hostname = hostname.trim(),
            port = port,
            username = username.trim(),
            folderPath = folderPath,
            protocol = protocol,
            description = description
        )
    }

    private fun parsePort(raw: String): Int {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return 22

        // 尝试按十六进制解析 (例如 SecureCRT dword 导出的 00000016 = 22)
        if (trimmed.startsWith("0x", ignoreCase = true)) {
            trimmed.substring(2).toIntOrNull(16)?.let { if (it in 1..65535) return it }
        }

        // 若全部为数字且长度为 8 (典型 SecureCRT dword 格式)，先尝试 16 进制
        if (trimmed.length == 8 && trimmed.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            trimmed.toIntOrNull(16)?.let { if (it in 1..65535) return it }
        }

        // 尝试十进制
        trimmed.toIntOrNull()?.let { if (it in 1..65535) return it }

        return 22
    }
}
