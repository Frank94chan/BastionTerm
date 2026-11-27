package io.github.frank94chan.bastionterm.feature.sync.importer

import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecureCrtXmlParserTest {

    private val parser = SecureCrtXmlParser()

    @Test
    fun testParseStandardTagBasedXml() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <VanDyke version="1.0">
              <Sessions>
                <Session name="MyRouter">
                  <Protocol>SSH2</Protocol>
                  <Hostname>192.168.1.1</Hostname>
                  <Port>22</Port>
                  <Username>admin</Username>
                  <Description>Primary Core Router</Description>
                </Session>
                <Session name="UbuntuServer">
                  <Hostname>10.0.0.5</Hostname>
                  <Port>2222</Port>
                  <Username>ubuntu</Username>
                </Session>
              </Sessions>
            </VanDyke>
        """.trimIndent()

        val results = parser.parse(xml)
        assertEquals(2, results.size)

        val router = results[0]
        assertEquals("MyRouter", router.label)
        assertEquals("192.168.1.1", router.hostname)
        assertEquals(22, router.port)
        assertEquals("admin", router.username)
        assertEquals(ConnectionProtocol.SSH2, router.protocol)
        assertEquals("Primary Core Router", router.description)
        assertTrue(router.folderPath.isEmpty())

        val ubuntu = results[1]
        assertEquals("UbuntuServer", ubuntu.label)
        assertEquals("10.0.0.5", ubuntu.hostname)
        assertEquals(2222, ubuntu.port)
        assertEquals("ubuntu", ubuntu.username)
    }

    @Test
    fun testParseNestedFolders() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <VanDyke version="1.0">
              <Sessions>
                <Folder name="Production">
                  <Session name="Web-01">
                    <Hostname>172.16.0.10</Hostname>
                    <Username>deploy</Username>
                    <Port>22</Port>
                  </Session>
                  <Folder name="Database">
                    <Session name="MySQL-Primary">
                      <Hostname>172.16.0.20</Hostname>
                      <Username>dba</Username>
                      <Port>3306</Port>
                      <Protocol>SSH2</Protocol>
                    </Session>
                  </Folder>
                </Folder>
              </Sessions>
            </VanDyke>
        """.trimIndent()

        val results = parser.parse(xml)
        assertEquals(2, results.size)

        val web = results[0]
        assertEquals("Web-01", web.label)
        assertEquals(listOf("Production"), web.folderPath)
        assertEquals("Production", web.fullFolderPath)

        val db = results[1]
        assertEquals("MySQL-Primary", db.label)
        assertEquals(listOf("Production", "Database"), db.folderPath)
        assertEquals("Production / Database", db.fullFolderPath)
    }

    @Test
    fun testParseEntryBasedXmlWithHexPort() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <VanDyke version="1.0">
              <Sessions>
                <Session name="CentOS-Node">
                  <entry name="Hostname" type="string">192.168.10.100</entry>
                  <entry name="[SSH2] Port" type="dword">00000016</entry>
                  <entry name="Username" type="string">centos</entry>
                  <entry name="Protocol Name" type="string">SSH2</entry>
                  <entry name="Description" type="string">Test Node</entry>
                </Session>
                <Session name="Telnet-Switch">
                  <entry name="Hostname" type="string">192.168.1.254</entry>
                  <entry name="Port" type="dword">00000017</entry>
                  <entry name="Username" type="string">admin</entry>
                  <entry name="Protocol Name" type="string">Telnet</entry>
                </Session>
              </Sessions>
            </VanDyke>
        """.trimIndent()

        val results = parser.parse(xml)
        assertEquals(2, results.size)

        val centos = results[0]
        assertEquals("CentOS-Node", centos.label)
        assertEquals("192.168.10.100", centos.hostname)
        assertEquals(22, centos.port) // 0x16 == 22
        assertEquals("centos", centos.username)
        assertEquals(ConnectionProtocol.SSH2, centos.protocol)
        assertEquals("Test Node", centos.description)

        val telnet = results[1]
        assertEquals("Telnet-Switch", telnet.label)
        assertEquals("192.168.1.254", telnet.hostname)
        assertEquals(23, telnet.port) // 0x17 == 23
        assertEquals(ConnectionProtocol.TELNET, telnet.protocol)
    }

    @Test
    fun testParseOfficialVanDykeKeyStringDwordXml() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <VanDyke version="1.0">
              <key name="Sessions">
                <key name="Router-Core">
                  <string name="Hostname">192.168.1.1</string>
                  <dword name="[SSH2] Port">00000016</dword>
                  <string name="Username">admin</string>
                  <string name="Protocol Name">SSH2</string>
                  <string name="Description">Core Router Device</string>
                </key>
                <key name="Datacenter">
                  <key name="Web-Cluster">
                    <key name="Nginx-01">
                      <string name="Hostname">10.0.0.101</string>
                      <dword name="Port">000008ae</dword> <!-- 2222 in hex -->
                      <string name="Username">ubuntu</string>
                      <string name="Protocol Name">SSH2</string>
                    </key>
                  </key>
                </key>
              </key>
            </VanDyke>
        """.trimIndent()

        val results = parser.parse(xml)
        assertEquals(2, results.size)

        val router = results[0]
        assertEquals("Router-Core", router.label)
        assertEquals("192.168.1.1", router.hostname)
        assertEquals(22, router.port)
        assertEquals("admin", router.username)
        assertEquals("Core Router Device", router.description)
        assertTrue(router.folderPath.isEmpty())

        val nginx = results[1]
        assertEquals("Nginx-01", nginx.label)
        assertEquals("10.0.0.101", nginx.hostname)
        assertEquals(2222, nginx.port)
        assertEquals("ubuntu", nginx.username)
        assertEquals(listOf("Datacenter", "Web-Cluster"), nginx.folderPath)
        assertEquals("Datacenter / Web-Cluster", nginx.fullFolderPath)
    }

    @Test
    fun testParseXmlWithBom() {
        val xmlText = """
            <VanDyke version="1.0">
              <key name="Sessions">
                <key name="BomServer">
                  <string name="Hostname">192.168.99.1</string>
                  <string name="Username">root</string>
                </key>
              </key>
            </VanDyke>
        """.trimIndent()
        // Prepend UTF-8 BOM
        val bomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + xmlText.toByteArray(Charsets.UTF_8)
        val results = parser.parse(java.io.ByteArrayInputStream(bomBytes))
        assertEquals(1, results.size)
        assertEquals("BomServer", results[0].label)
        assertEquals("192.168.99.1", results[0].hostname)
    }

    @Test
    fun testMaliciousXxeAttemptIsDefended() {
        // XXE 攻击载荷尝试通过 SYSTEM 实体读取系统文件
        val xxePayload = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE test [
              <!ENTITY xxe SYSTEM "file:///etc/passwd">
            ]>
            <VanDyke version="1.0">
              <Sessions>
                <Session name="AttackNode">
                  <Hostname>&xxe;</Hostname>
                  <Port>22</Port>
                  <Username>hacker</Username>
                </Session>
              </Sessions>
            </VanDyke>
        """.trimIndent()

        // 经加固后解析器应忽略/置空实体或过滤掉非法主机名，绝对不能读取出系统敏感文件内容
        val results = try {
            parser.parse(xxePayload)
        } catch (_: Exception) {
            emptyList()
        }
        if (results.isNotEmpty()) {
            assertTrue("实体不能展开为包含 root 的系统文件内容", !results[0].hostname.contains("root:"))
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun testXmlFileOversizeThrows() {
        val oversizeBytes = ByteArray(10 * 1024 * 1024 + 1)
        parser.parse(java.io.ByteArrayInputStream(oversizeBytes))
    }
}

