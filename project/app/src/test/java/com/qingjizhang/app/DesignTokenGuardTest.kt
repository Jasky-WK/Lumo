package com.qingjizhang.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * T09：设计令牌与动效规格去漂移守卫。
 *
 * 只允许清单里明确保留的例外继续出现字面量；新增页面/组件必须走 AppMotion、
 * Radius/ContShapes 与 TypeScale，否则这里会失败。
 */
class DesignTokenGuardTest {

    private val uiRoot: File = listOf(
        File("src/main/java/com/qingjizhang/app/ui"),
        File("app/src/main/java/com/qingjizhang/app/ui")
    ).firstOrNull { it.isDirectory }
        ?: error("找不到 ui 目录，CWD = ${File("").absolutePath}")

    private fun stripComments(text: String): String = text
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), " ")
        .replace(Regex("//[^\\n]*"), " ")

    private fun uiSources(): List<Pair<String, String>> =
        uiRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.path.replace('\\', '/').contains("/ui/") }
            .map { file ->
                val rel = file.relativeTo(uiRoot).path.replace('\\', '/')
                rel to stripComments(file.readText())
            }
            .toList()

    @Test
    fun `字面量动效只保留在清单列出的例外里`() {
        val allowed = setOf(
            "AccountCardsScreen.kt",
            "components/AccountDeck.kt",
            "components/GravityBubbleChart.kt",
            "components/MenuMotion.kt"
        )
        val regex = Regex("\\b(?:tween|spring|keyframes)\\s*(?:<[^>]*>)?\\s*\\(")
        val hits = mutableListOf<String>()
        uiSources().forEach { (rel, code) ->
            if (rel.startsWith("theme/")) return@forEach
            if (rel in allowed) return@forEach
            regex.findAll(code).forEach { m ->
                val line = code.substring(0, m.range.first).count { it == '\n' } + 1
                hits += "$rel:$line"
            }
        }
        assertTrue(
            "以下位置还在直接写字面量动效，应改用 LocalAppMotion.current：$hits",
            hits.isEmpty()
        )
    }

    @Test
    fun `字面量字号只保留首页月结摘要一处`() {
        val regex = Regex("fontSize\\s*=\\s*\\d+(?:\\.\\d+)?\\.sp")
        val hits = mutableListOf<String>()
        uiSources().forEach { (rel, code) ->
            if (rel.startsWith("theme/")) return@forEach
            regex.findAll(code).forEach { m ->
                val line = code.substring(0, m.range.first).count { it == '\n' } + 1
                hits += "$rel:$line=${m.value}"
            }
        }
        assertTrue(
            "字面量字号只允许 HomeMonthSummary.kt 的 10.sp 例外，实际：$hits",
            hits.size == 1 && hits.single().startsWith("HomeMonthSummary.kt:")
        )
    }

    @Test
    fun `裸 RoundedCornerShape 只保留单边或动态半径例外`() {
        val allowed = setOf(
            "components/AnchorMenu.kt",
            "OverviewTabs.kt",
            "UnassignedAccountScreen.kt"
        )
        val regex = Regex("RoundedCornerShape\\(")
        val hits = mutableListOf<String>()
        uiSources().forEach { (rel, code) ->
            if (rel.startsWith("theme/")) return@forEach
            if (rel in allowed) return@forEach
            regex.findAll(code).forEach { m ->
                val line = code.substring(0, m.range.first).count { it == '\n' } + 1
                hits += "$rel:$line"
            }
        }
        assertTrue("发现清单外的裸 RoundedCornerShape：$hits", hits.isEmpty())
    }
}
