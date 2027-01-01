class InvoiceService {
    fun currency(): String = "currency"

    fun countOverdue(invoices: List<Invoice>, today: LocalDate): Int {
        var count = 0
        for (invoice in invoices) {
            if (!invoice.paid && invoice.due.isBefore(today)) count++
        }
        return count
    }

    class InvoiceText {
        fun describe(invoice: Invoice): String {
            val text = StringBuilder()
            text.append(invoice.number).append(" for ").append(invoice.customer)
            if (invoice.paid) text.append(" (paid)")
            return text.toString()
        }

        fun office(): String = "office"
    }
}
