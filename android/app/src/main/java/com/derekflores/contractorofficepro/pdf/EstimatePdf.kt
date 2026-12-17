package com.derekflores.contractorofficepro.pdf

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.derekflores.contractorofficepro.R
import com.derekflores.contractorofficepro.domain.unitLabel
import com.derekflores.contractorofficepro.model.AppLanguage
import com.derekflores.contractorofficepro.model.Client
import com.derekflores.contractorofficepro.model.Estimate
import com.derekflores.contractorofficepro.model.Job
import com.derekflores.contractorofficepro.model.LineItem
import com.derekflores.contractorofficepro.model.Organization
import com.derekflores.contractorofficepro.util.nilIfBlank
import java.io.File
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Customer-facing PDF, same layout as the iPhone app. Allowlist only: business details, client, line descriptions in
 * the chosen language, quantities, prices, totals, exclusions. Never: private notes, AI questions, price sources,
 * preliminary flags, photos.
 */
object EstimatePdf {
    data class Input(
        val businessName: String, val cslb: String?, val phone: String?, val email: String?, val address: String?,
        val clientName: String?, val clientAddress: String?, val number: String, val date: LocalDate,
        val lines: List<Row>, val subtotal: BigDecimal, val tax: BigDecimal, val total: BigDecimal, val exclusions: List<String>,
    )

    data class Row(val description: String, val qty: BigDecimal, val unit: String, val unitPrice: BigDecimal, val total: BigDecimal)

    fun input(estimate: Estimate, lines: List<LineItem>, org: Organization?, client: Client?, job: Job?, language: AppLanguage) = Input(
        businessName = org?.name.orEmpty(), cslb = org?.cslbLicense, phone = org?.phone, email = org?.email, address = org?.address,
        clientName = client?.name, clientAddress = job?.address ?: client?.address,
        number = estimate.id.take(8).uppercase(), date = LocalDate.now(),
        lines = lines.map { Row(it.description(language), it.qty, unitLabel(it.unit, language), it.unitPrice, it.lineTotal) },
        subtotal = estimate.subtotal, tax = estimate.tax, total = estimate.total,
        exclusions = estimate.exclusions?.lines()?.filter { it.isNotBlank() }.orEmpty(),
    )

    /** Strings in the customer's language, not the phone's. */
    private fun localized(context: Context, language: AppLanguage): Context {
        val config = Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(language.code)) }
        return context.createConfigurationContext(config)
    }

    fun render(context: Context, input: Input, language: AppLanguage): ByteArray {
        val t = localized(context, language)
        val locale = if (language == AppLanguage.ES) Locale.forLanguageTag("es-US") else Locale.US
        val money = NumberFormat.getCurrencyInstance(Locale.US)
        val qtyFormat = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 3 }
        val doc = PdfDocument()
        val pageW = 612; val pageH = 792
        val left = 50f; val width = 512f
        var pageNumber = 0
        var page: PdfDocument.Page? = null
        var y = 0f

        fun paint(size: Float, bold: Boolean = false, color: Int = Color.BLACK) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        fun newPage() {
            page?.let(doc::finishPage)
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, ++pageNumber).create())
            y = 50f
        }
        fun layout(text: String, p: TextPaint, w: Float, align: Layout.Alignment) =
            StaticLayout.Builder.obtain(text, 0, text.length, p, w.toInt()).setAlignment(align).build()
        fun ensure(h: Float) { if (y + h > pageH - 60) newPage() }
        fun text(s: String, p: TextPaint, x: Float = left, w: Float = width,
                 align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL, advance: Boolean = true): Float {
            val l = layout(s, p, w, align)
            ensure(l.height.toFloat())
            val canvas = page!!.canvas
            canvas.save(); canvas.translate(x, y); l.draw(canvas); canvas.restore()
            if (advance) y += l.height
            return l.height.toFloat()
        }
        fun rule(gray: Int = 0xD9) {
            page!!.canvas.drawRect(left, y, left + width, y + 0.75f, Paint().apply { color = Color.rgb(gray, gray, gray) })
        }
        val dark = Color.DKGRAY
        val right = Layout.Alignment.ALIGN_OPPOSITE

        newPage()
        text(input.businessName, paint(20f, bold = true), advance = false)
        text(t.getString(R.string.pdf_title), paint(14f, bold = true, color = dark), x = left + width / 2, w = width / 2, align = right)
        y += 4
        val details = listOfNotNull(input.cslb?.let { "${t.getString(R.string.pdf_cslb)} $it" }, input.phone, input.email, input.address)
            .mapNotNull { it.nilIfBlank() }
        if (details.isNotEmpty()) text(details.joinToString("  ·  "), paint(9.5f, color = dark))
        y += 14; rule(0x33); y += 14

        val leftBlock = listOfNotNull(t.getString(R.string.pdf_for), input.clientName, input.clientAddress).mapNotNull { it.nilIfBlank() }
            .joinToString("\n")
        val date = input.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale))
        val rightBlock = "${t.getString(R.string.pdf_date)} $date\n${t.getString(R.string.pdf_number)} ${input.number}"
        val top = y
        val hl = text(leftBlock, paint(11f), w = width * 0.6f, advance = false)
        val hr = text(rightBlock, paint(10f, color = dark), x = left + width * 0.6f, w = width * 0.4f, align = right, advance = false)
        y = top + maxOf(hl, hr) + 20

        val colQty = left + width * 0.58f; val colPrice = left + width * 0.72f; val colTotal = left + width * 0.86f
        fun row(a: String, b: String, c: String, d: String, p: TextPaint) {
            val h = layout(a, p, width * 0.56f, Layout.Alignment.ALIGN_NORMAL).height.toFloat()
            ensure(h)
            val rowTop = y
            text(a, p, w = width * 0.56f, advance = false)
            text(b, p, x = colQty, w = width * 0.13f, align = right, advance = false)
            text(c, p, x = colPrice, w = width * 0.13f, align = right, advance = false)
            text(d, p, x = colTotal, w = width * 0.14f, align = right, advance = false)
            y = rowTop + h + 7
        }
        row(t.getString(R.string.pdf_description), t.getString(R.string.pdf_qty), t.getString(R.string.pdf_unit_price),
            t.getString(R.string.pdf_amount), paint(9.5f, bold = true, color = dark))
        rule(); y += 7
        input.lines.forEach { row(it.description, "${qtyFormat.format(it.qty)} ${it.unit}", money.format(it.unitPrice), money.format(it.total), paint(10.5f)) }
        rule(); y += 10

        fun total(label: String, value: BigDecimal, bold: Boolean = false) {
            val p = if (bold) paint(14f, bold = true) else paint(11f)
            val rowTop = y
            text(label, p, x = colPrice - 80, w = 150f, align = right, advance = false)
            val h = text(money.format(value), p, x = colTotal, w = width * 0.14f, align = right, advance = false)
            y = rowTop + h + 6
        }
        total(t.getString(R.string.pdf_subtotal), input.subtotal)
        if (input.tax.signum() > 0) total(t.getString(R.string.pdf_tax), input.tax)
        total(t.getString(R.string.pdf_total), input.total, bold = true)
        y += 16
        if (input.exclusions.isNotEmpty()) {
            text(t.getString(R.string.pdf_not_included), paint(11f, bold = true)); y += 4
            input.exclusions.forEach { text("•  $it", paint(10f)); y += 2 }
            y += 12
        }
        text(t.getString(R.string.pdf_validity), paint(9.5f, color = dark)); y += 6
        text(t.getString(R.string.pdf_disclaimer), paint(9f, color = Color.GRAY))
        page?.let(doc::finishPage)
        return java.io.ByteArrayOutputStream().use { out -> doc.writeTo(out); doc.close(); out.toByteArray() }
    }

    /** Writes the PDF to the share cache and returns a share intent (text, email, WhatsApp, etc.). */
    /** Subject + short message in the customer's language (not the phone's). */
    fun message(context: Context, language: AppLanguage, business: String, clientName: String?): Pair<String, String> {
        val t = localized(context, language)
        val body = clientName?.substringBefore(" ")?.takeIf { it.isNotBlank() }
            ?.let { t.getString(R.string.send_message_body, it, business) } ?: t.getString(R.string.send_message_body_no_name, business)
        return t.getString(R.string.send_message_subject, business) to body
    }

    fun shareIntent(context: Context, data: ByteArray, language: AppLanguage, number: String,
                    subject: String? = null, body: String? = null): Intent {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, (if (language == AppLanguage.ES) "Presupuesto" else "Estimate") + "-$number.pdf")
        file.writeBytes(data)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            subject?.let { putExtra(Intent.EXTRA_SUBJECT, it) }
            body?.let { putExtra(Intent.EXTRA_TEXT, it) }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, null)
    }
}
