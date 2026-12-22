package com.goelinfosys.tuitionmanager.feature.reports

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.core.Money
import com.goelinfosys.tuitionmanager.core.Photos
import com.goelinfosys.tuitionmanager.data.settings.Settings
import com.goelinfosys.tuitionmanager.domain.report.Cell
import com.goelinfosys.tuitionmanager.domain.report.Report
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

fun Cell.text(): String = when (this) {
    is Cell.Text -> value
    is Cell.Money -> Money.rupees(paise)
    is Cell.Number -> value.toString()
}

/**
 * RP-01 to RP-04 as files. PDF uses Android's own PdfDocument and Excel is written as a plain .xlsx, so no
 * extra library is needed. Paper and ink colours are fixed (black on white) because the file is printed.
 */
object ReportExport {
    private const val W = 595 // A4 in points
    private const val H = 842
    private const val M = 36f

    fun pdf(c: Context, r: Report, s: Settings, out: OutputStream) {
        val doc = PdfDocument()
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8.5f; color = Color.BLACK }
        val bold = Paint(text).apply { typeface = Typeface.DEFAULT_BOLD }
        val grey = Paint(text).apply { color = Color.DKGRAY; textSize = 8f }
        val line = Paint().apply { color = Color.LTGRAY; strokeWidth = 0.6f }
        val band = Paint().apply { color = Color.rgb(238, 238, 242) }
        val usable = W - 2 * M
        val total = r.weights.sum()
        val widths = r.weights.map { it / total * usable }
        val rowH = 15f
        val lineH = 10.5f
        var page: PdfDocument.Page? = null
        var y = 0f
        var number = 0
        val logo = Photos.file(c, Photos.LOGO)?.let { BitmapFactory.decodeFile(it.path) }

        fun cut(value: String, w: Float, paint: Paint): String {
            var s = value
            while (s.isNotEmpty() && paint.measureText(s) > w) s = s.dropLast(1)
            return if (s.length < value.length && s.length > 1) s.dropLast(1) + "…" else s
        }

        // Long text goes on to the next line, so the dates of a fee are never cut off (BR-28).
        fun wrap(cell: Cell, w: Float, paint: Paint): List<String> {
            if (cell !is Cell.Text) return listOf(cut(cell.text(), w, paint))
            val lines = mutableListOf("")
            cell.text().split(' ').forEach { word ->
                val longer = if (lines.last().isEmpty()) word else lines.last() + " " + word
                if (lines.last().isEmpty() || paint.measureText(longer) <= w) lines[lines.lastIndex] = longer else lines += word
            }
            return lines.map { cut(it, w, paint) }
        }

        fun height(row: List<Cell>, paint: Paint): Float =
            rowH + (row.indices.maxOf { wrap(row[it], widths[it] - 4, paint).size } - 1) * lineH

        fun cells(row: List<Cell>, paint: Paint) {
            var x = M
            row.forEachIndexed { i, cell ->
                val w = widths[i]
                val right = cell !is Cell.Text
                wrap(cell, w - 4, paint).forEachIndexed { n, s ->
                    page!!.canvas.drawText(s, if (right) x + w - 2 - paint.measureText(s) else x + 2, y + 10.5f + n * lineH, paint)
                }
                x += w
            }
        }

        fun header() {
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, ++number).create())
            val cv = page!!.canvas
            y = M
            var left = M
            if (logo != null) {
                val h = 40f
                val w = h * logo.width / logo.height
                cv.drawBitmap(logo, null, RectF(M, y, M + w, y + h), null)
                left = M + w + 10
            }
            val name = s.instituteName.ifBlank { s.teacherName }
            cv.drawText(name, left, y + 14, Paint(bold).apply { textSize = 14f })
            val sub = listOf(s.teacherName.takeIf { s.instituteName.isNotBlank() }, s.phone, s.address.replace("\n", ", "))
                .filter { !it.isNullOrBlank() }.joinToString(" · ")
            cv.drawText(sub, left, y + 28, grey)
            y += 52
            cv.drawText(r.title, M, y, Paint(bold).apply { textSize = 12f })
            cv.drawText(r.subtitle, M, y + 14, grey)
            y += 24
            cv.drawRect(M, y, W - M, y + rowH, band)
            cells(r.columns.map { Cell.Text(it) }, bold)
            y += rowH
        }

        fun footer() {
            page!!.canvas.drawText("Made with Tuition Manager on ${Dates.show(Dates.today())} · Page $number", M, H - 20f, grey)
            doc.finishPage(page)
        }

        header()
        r.rows.forEach { row ->
            val h = height(row, text)
            if (y + h > H - 40) { footer(); header() }
            cells(row, text)
            y += h
            page!!.canvas.drawLine(M, y, W - M, y, line)
        }
        if (r.rows.isEmpty()) { page!!.canvas.drawText("Nothing to show for this choice.", M + 2, y + 12, grey); y += rowH }
        r.totals?.let { if (y + rowH > H - 40) { footer(); header() }; cells(it, bold) }
        footer()
        doc.writeTo(out)
        doc.close()
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
        .filter { it == '\t' || it == '\n' || it >= ' ' }

    private fun col(i: Int): String { var n = i + 1; var s = ""; while (n > 0) { val r = (n - 1) % 26; s = ('A' + r) + s; n = (n - 1) / 26 }; return s }

    /** A one-sheet .xlsx: title rows, a bold header, the rows and totals. Money is in rupees as numbers. */
    fun xlsx(r: Report, s: Settings, out: OutputStream) {
        val all = buildList {
            add(listOf<Cell>(Cell.Text(s.instituteName.ifBlank { s.teacherName })))
            add(listOf<Cell>(Cell.Text(r.title + " · " + r.subtitle)))
            add(emptyList())
            add(r.columns.map { Cell.Text(it) })
            addAll(r.rows)
            r.totals?.let { add(it) }
        }
        val headerRow = 4
        val sheet = StringBuilder("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><cols>""")
        r.weights.forEachIndexed { i, w -> sheet.append("""<col min="${i + 1}" max="${i + 1}" width="${(w * 12).toInt() + 4}" customWidth="1"/>""") }
        sheet.append("</cols><sheetData>")
        all.forEachIndexed { ri, row ->
            val n = ri + 1
            val boldRow = n == 1 || n == headerRow || (r.totals != null && ri == all.lastIndex)
            sheet.append("""<row r="$n">""")
            row.forEachIndexed { ci, cell ->
                val ref = col(ci) + n
                val style = when { cell is Cell.Money -> if (boldRow) 3 else 2; boldRow -> 1; else -> 0 }
                when (cell) {
                    is Cell.Text -> if (cell.value.isNotEmpty()) sheet.append("""<c r="$ref" t="inlineStr" s="$style"><is><t xml:space="preserve">${esc(cell.value)}</t></is></c>""")
                    is Cell.Money -> sheet.append("""<c r="$ref" s="$style"><v>${cell.paise / 100.0}</v></c>""")
                    is Cell.Number -> sheet.append("""<c r="$ref" s="$style"><v>${cell.value}</v></c>""")
                }
            }
            sheet.append("</row>")
        }
        sheet.append("</sheetData></worksheet>")
        val files = linkedMapOf(
            "[Content_Types].xml" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/></Types>""",
            "_rels/.rels" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""",
            "xl/workbook.xml" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="${esc(r.title.take(31))}" sheetId="1" r:id="rId1"/></sheets></workbook>""",
            "xl/_rels/workbook.xml.rels" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>""",
            "xl/styles.xml" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><numFmts count="1"><numFmt numFmtId="164" formatCode="#,##0"/></numFmts><fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts><fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border/></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="4"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/><xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="164" fontId="1" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyFont="1"/></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>""",
            "xl/worksheets/sheet1.xml" to sheet.toString(),
        )
        ZipOutputStream(out).use { z -> files.forEach { (name, body) -> z.putNextEntry(ZipEntry(name)); z.write(body.toByteArray()); z.closeEntry() } }
    }
}
