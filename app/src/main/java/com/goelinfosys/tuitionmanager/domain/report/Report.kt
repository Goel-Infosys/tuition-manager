package com.goelinfosys.tuitionmanager.domain.report

/** One cell: text, money (paise) or a plain number. */
sealed interface Cell {
    data class Text(val value: String) : Cell
    data class Money(val paise: Long) : Cell
    data class Number(val value: Long) : Cell
}

/**
 * RP-01 to RP-04: a report as a plain table, so the screen, the PDF and the Excel file all show the same thing.
 * [weights] are relative column widths for the screen and PDF.
 */
data class Report(
    val title: String,
    val subtitle: String,
    val columns: List<String>,
    val weights: List<Float>,
    val rows: List<List<Cell>>,
    val totals: List<Cell>? = null,
)
