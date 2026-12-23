package vn.personal.sochitieu.domain

import java.io.OutputStream
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Ghi file Excel tối giản, không cần thư viện. Chữ luôn là chuỗi, nên nội dung chuyển khoản không thể thành công thức. */
object Xlsx {
    sealed interface Cell
    data class Text(val value: String, val bold: Boolean = false) : Cell
    data class Money(val value: Long, val bold: Boolean = false) : Cell
    data class Percent(val value: Double) : Cell
    data class Time(val value: LocalDateTime) : Cell

    class Sheet(val name: String, val widths: List<Int>, val rows: List<List<Cell?>>, /** Số dòng đầu giữ cố định khi cuộn. */ val frozen: Int = 0)

    fun write(out: OutputStream, sheets: List<Sheet>) = ZipOutputStream(out).use { zip ->
        fun entry(name: String, body: String) {
            zip.putNextEntry(ZipEntry(name))
            zip.write((HEAD + body).toByteArray())
            zip.closeEntry()
        }
        entry("[Content_Types].xml", """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""" +
            sheets.indices.joinToString("") { """<Override PartName="/xl/worksheets/sheet${it + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""" } + "</Types>")
        entry("_rels/.rels", """<Relationships xmlns="$PKG_REL"><Relationship Id="rId1" Type="$DOC_REL/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
        entry("xl/workbook.xml", """<workbook xmlns="$MAIN" xmlns:r="$DOC_REL"><sheets>""" +
            sheets.mapIndexed { i, s -> """<sheet name="${escape(s.name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""" }.joinToString("") + "</sheets></workbook>")
        entry("xl/_rels/workbook.xml.rels", """<Relationships xmlns="$PKG_REL">""" +
            sheets.indices.joinToString("") { """<Relationship Id="rId${it + 1}" Type="$DOC_REL/worksheet" Target="worksheets/sheet${it + 1}.xml"/>""" } +
            """<Relationship Id="rId${sheets.size + 1}" Type="$DOC_REL/styles" Target="styles.xml"/></Relationships>""")
        entry("xl/styles.xml", STYLES)
        sheets.forEachIndexed { i, s -> entry("xl/worksheets/sheet${i + 1}.xml", sheetXml(s)) }
    }

    private fun sheetXml(sheet: Sheet) = buildString {
        append("""<worksheet xmlns="$MAIN">""")
        if (sheet.frozen > 0) {
            append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="${sheet.frozen}" topLeftCell="A${sheet.frozen + 1}" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        }
        append("<cols>")
        sheet.widths.forEachIndexed { i, w -> append("""<col min="${i + 1}" max="${i + 1}" width="$w" customWidth="1"/>""") }
        append("</cols><sheetData>")
        sheet.rows.forEachIndexed { r, row ->
            append("""<row r="${r + 1}">""")
            row.forEachIndexed { c, cell ->
                val ref = "${'A' + c}${r + 1}"
                when (cell) {
                    null -> Unit
                    is Text -> append("""<c r="$ref" t="inlineStr" s="${if (cell.bold) 1 else 0}"><is><t xml:space="preserve">${escape(cell.value)}</t></is></c>""")
                    is Money -> append("""<c r="$ref" s="${if (cell.bold) 3 else 2}"><v>${cell.value}</v></c>""")
                    is Percent -> append("""<c r="$ref" s="4"><v>${cell.value}</v></c>""")
                    is Time -> append("""<c r="$ref" s="5"><v>${serial(cell.value)}</v></c>""")
                }
            }
            append("</row>")
        }
        append("</sheetData></worksheet>")
    }

    /** Số ngày từ 30/12/1899, cách Excel lưu thời gian. */
    private fun serial(t: LocalDateTime): Double = ChronoUnit.SECONDS.between(EPOCH, t) / 86_400.0

    internal fun escape(s: String) = buildString {
        s.forEach { ch ->
            when {
                ch == '&' -> append("&amp;")
                ch == '<' -> append("&lt;")
                ch == '>' -> append("&gt;")
                ch == '"' -> append("&quot;")
                // XML 1.0 không cho phép ký tự điều khiển và surrogate lẻ được xử lý như ký tự thường bởi UTF-8.
                ch < ' ' && ch != '\n' && ch != '\t' || ch == '\uFFFE' || ch == '\uFFFF' -> append(' ')
                else -> append(ch)
            }
        }
    }

    private val EPOCH = LocalDateTime.of(1899, 12, 30, 0, 0)
    private const val HEAD = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>"""
    private const val MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val DOC_REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val PKG_REL = "http://schemas.openxmlformats.org/package/2006/relationships"
    private const val STYLES = """<styleSheet xmlns="$MAIN"><numFmts count="2"><numFmt numFmtId="164" formatCode="#,##0"/><numFmt numFmtId="165" formatCode="dd/mm/yyyy hh:mm"/></numFmts><fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts><fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border/></borders><cellStyleXfs count="1"><xf/></cellStyleXfs><cellXfs count="6"><xf/><xf fontId="1" applyFont="1"/><xf numFmtId="164" applyNumberFormat="1"/><xf numFmtId="164" fontId="1" applyNumberFormat="1" applyFont="1"/><xf numFmtId="10" applyNumberFormat="1"/><xf numFmtId="165" applyNumberFormat="1"/></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""
}
