package com.iky.dsmgr.agent

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class AgentMarkdownParserTest {

    @Test
    fun parsesGfmTablesWithAlignmentsAndSurroundingText() {
        val md = """
            ## 资源与温度

            | 检查项 | 实时数据 | 判断 |
            |---|---|---|
            | CPU | 总使用率 **0%** | 正常 |
            | 温度 | `64°C` | 建议核对硬盘 |

            设备为 Hush SA6400。

            ### 存储卷

            | 存储卷 | 已用 / 总容量 | 使用率 | 估算剩余 | 状态 |
            |---|---:|:---:|---:|---|
            | 卷 8 | 13,869 / 14,772 GB | 93% | 903 GB | normal |
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(5, blocks.size)

        val h1 = assertIs<MarkdownBlock.Heading>(blocks[0])
        assertEquals(2, h1.level)
        assertEquals("资源与温度", h1.text)

        val t1 = assertIs<MarkdownBlock.Table>(blocks[1])
        assertEquals(listOf("检查项", "实时数据", "判断"), t1.headers)
        assertEquals(2, t1.rows.size)
        assertEquals("CPU", t1.rows[0][0])
        assertEquals("`64°C`", t1.rows[1][1])

        val p = assertIs<MarkdownBlock.Paragraph>(blocks[2])
        assertEquals("设备为 Hush SA6400。", p.text)

        val h2 = assertIs<MarkdownBlock.Heading>(blocks[3])
        assertEquals(3, h2.level)
        assertEquals("存储卷", h2.text)

        val t2 = assertIs<MarkdownBlock.Table>(blocks[4])
        assertEquals(
            listOf(
                TableColumnAlign.LEFT,
                TableColumnAlign.RIGHT,
                TableColumnAlign.CENTER,
                TableColumnAlign.RIGHT,
                TableColumnAlign.LEFT,
            ),
            t2.alignments,
        )
        assertEquals(1, t2.rows.size)
        assertEquals("93%", t2.rows[0][2])
    }

    @Test
    fun parsesCodeBlockBlockquoteListsAndHr() {
        val md = """
            > 提示：请先检查 `docker-compose.yml`
            > 再执行重启。

            ---

            1. 检查状态
            2. 重启容器

            - 项目 A
              - 子项 A1

            ```bash
            docker ps -a
            ```
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertIs<MarkdownBlock.Blockquote>(blocks[0])
        assertIs<MarkdownBlock.HorizontalRule>(blocks[1])
        assertIs<MarkdownBlock.OrderedListItem>(blocks[2])
        assertIs<MarkdownBlock.OrderedListItem>(blocks[3])
        val b1 = assertIs<MarkdownBlock.BulletListItem>(blocks[4])
        val b2 = assertIs<MarkdownBlock.BulletListItem>(blocks[5])
        assertEquals(0, b1.indent)
        assertEquals(1, b2.indent)
        val code = assertIs<MarkdownBlock.CodeBlock>(blocks[6])
        assertEquals("bash", code.language)
        assertEquals("docker ps -a", code.code)
    }

    @Test
    fun buildsInlineMarkdownStylesWithoutLeakingSyntax() {
        val annotated = buildInlineMarkdown(
            text = "检查 **运行 `nginx -t`** 与 __init__ 并查看 [文档](https://example.com) 和 ~~旧配置~~",
            linkColor = Color.Blue,
            inlineCodeBg = Color.LightGray,
            inlineCodeFg = Color.Black,
        )
        assertEquals("检查 运行 nginx -t 与 __init__ 并查看 文档 和 旧配置", annotated.text)
        assertTrue(annotated.spanStyles.size >= 3)
        assertTrue(annotated.getLinkAnnotations(0, annotated.length).isNotEmpty())
    }

    @Test
    fun handlesSingleDashSeparatorInlineCodePipesAndPlainTextBeforeHr() {
        val md = """
            nginx | running
            ---

            | 命令 | 说明 |
            |-|-|
            | `ps aux | grep nginx` | 查看进程 |
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(3, blocks.size)
        assertIs<MarkdownBlock.Paragraph>(blocks[0])
        assertIs<MarkdownBlock.HorizontalRule>(blocks[1])
        val table = assertIs<MarkdownBlock.Table>(blocks[2])
        assertEquals(listOf("命令", "说明"), table.headers)
        assertEquals("`ps aux | grep nginx`", table.rows[0][0])
        assertEquals("查看进程", table.rows[0][1])
    }
}
