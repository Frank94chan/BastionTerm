package io.github.frank94chan.bastionterm.core.terminal

import kotlinx.coroutines.delay

/**
 * 登录后自动化脚本 (Logon Script) 高级解析与调度执行引擎
 *
 * 针对交换机、路由器 (Cisco/Huawei/H3C/Ruijie/Juniper/Mikrotik) 及 Linux/Unix 服务器深度优化：
 * 1. 支持空行直接发送回车 (\r)
 * 2. 支持纯空格行直接发送空格 (不带额外回车，完美匹配网络设备分页 --More-- 翻页需求)
 * 3. 支持宏控制标签：
 *    - [SPACE] / <SPACE> : 发送单个空格 (用于交换机分页)
 *    - [ENTER] / <ENTER> / [CR] : 发送回车 (\r)
 *    - [DELAY:1000] / [WAIT:1s] / [SLEEP:2s] : 暂停等待指定毫秒/秒数 (给设备留足慢速命令生成与提示符就绪时间)
 *    - [TAB] : 发送制表符 (\t)
 *    - [CTRL+C] / ^C : 发送中断信号 (\u0003)
 *    - [CTRL+Z] / ^Z : 发送退出配置信号 (\u001A)
 *    - [RAW:text] : 发送原生文本 (不自动追加回车)
 * 4. 普通命令行默认按行发送并自动追加回车 (\r)
 */
object LogonScriptExecutor {

    sealed class ScriptAction {
        data class SendData(val data: String) : ScriptAction()
        data class Delay(val millis: Long) : ScriptAction()
    }

    /**
     * 将原始多行脚本解析为结构化的执行动作序列
     */
    fun parseScript(lines: List<String>): List<ScriptAction> {
        val actions = mutableListOf<ScriptAction>()

        for (rawLine in lines) {
            val line = rawLine.trimEnd('\r')

            // 1. 空行 -> 发送单独回车 (\r)
            if (line.isEmpty()) {
                actions.add(ScriptAction.SendData("\r"))
                actions.add(ScriptAction.Delay(350))
                continue
            }

            // 2. 纯空格行 -> 发送纯空格数据 (不加回车，适配交换机 --More-- 翻页)
            if (line.all { it == ' ' }) {
                actions.add(ScriptAction.SendData(line))
                actions.add(ScriptAction.Delay(350))
                continue
            }

            val trimmed = line.trim()

            // 3. 延时宏标签解析：[DELAY:1000] / [WAIT:2s] / [SLEEP:500ms]
            val delayRegex = Regex("""^\[(?:DELAY|WAIT|SLEEP):(\d+)(ms|s)?\]$""", RegexOption.IGNORE_CASE)
            val delayMatch = delayRegex.find(trimmed)
            if (delayMatch != null) {
                val num = delayMatch.groupValues[1].toLongOrNull() ?: 1000L
                val unit = delayMatch.groupValues[2].lowercase()
                val millis = if (unit == "s") num * 1000L else num
                actions.add(ScriptAction.Delay(millis))
                continue
            }

            // 4. 原生不加回车文本宏：[RAW:some text]
            val rawRegex = Regex("""^\[RAW:(.*)\]$""", RegexOption.IGNORE_CASE)
            val rawMatch = rawRegex.find(trimmed)
            if (rawMatch != null) {
                val rawContent = rawMatch.groupValues[1]
                actions.add(ScriptAction.SendData(rawContent))
                actions.add(ScriptAction.Delay(250))
                continue
            }

            // 5. 特殊独立控制宏
            when (trimmed.uppercase()) {
                "[SPACE]", "<SPACE>", "\\S" -> {
                    actions.add(ScriptAction.SendData(" "))
                    actions.add(ScriptAction.Delay(350))
                    continue
                }
                "[ENTER]", "<ENTER>", "[CR]", "<CR>", "\\R", "\\N" -> {
                    actions.add(ScriptAction.SendData("\r"))
                    actions.add(ScriptAction.Delay(350))
                    continue
                }
                "[TAB]", "\\T" -> {
                    actions.add(ScriptAction.SendData("\t"))
                    actions.add(ScriptAction.Delay(250))
                    continue
                }
                "[CTRL+C]", "[CTRL-C]", "^C" -> {
                    actions.add(ScriptAction.SendData("\u0003"))
                    actions.add(ScriptAction.Delay(350))
                    continue
                }
                "[CTRL+Z]", "[CTRL-Z]", "^Z" -> {
                    actions.add(ScriptAction.SendData("\u001A"))
                    actions.add(ScriptAction.Delay(350))
                    continue
                }
            }

            // 6. 普通命令行：替换内嵌宏并追加回车
            val processedLine = line
                .replace("[SPACE]", " ", ignoreCase = true)
                .replace("<SPACE>", " ", ignoreCase = true)
                .replace("[ENTER]", "\r", ignoreCase = true)
                .replace("<ENTER>", "\r", ignoreCase = true)
                .replace("[CR]", "\r", ignoreCase = true)
                .replace("[TAB]", "\t", ignoreCase = true)
                .replace("^C", "\u0003")
                .replace("^Z", "\u001A")

            val finalData = if (processedLine.endsWith("\r") || processedLine.endsWith("\n")) {
                processedLine
            } else {
                "$processedLine\r"
            }

            actions.add(ScriptAction.SendData(finalData))
            actions.add(ScriptAction.Delay(350))
        }

        return actions
    }

    /**
     * 异步执行解析出的脚本动作序列
     */
    suspend fun executeScript(
        lines: List<String>,
        initialDelayMs: Long = 800L,
        onSend: (String) -> Unit,
        isSessionConnected: () -> Boolean
    ) {
        if (lines.isEmpty()) return
        delay(initialDelayMs)

        val actions = parseScript(lines)
        for (action in actions) {
            if (!isSessionConnected()) break
            when (action) {
                is ScriptAction.SendData -> {
                    onSend(action.data)
                }
                is ScriptAction.Delay -> {
                    delay(action.millis)
                }
            }
        }
    }
}
