class InvoiceLedger {
    fun office(): String = "office"

    fun describe(invoice: Invoice): String {
        val state = if (invoice.paid) "settled" else "open"
        return invoice.number + " / " + invoice.total.toPlainString() + " " + state
    }
}
