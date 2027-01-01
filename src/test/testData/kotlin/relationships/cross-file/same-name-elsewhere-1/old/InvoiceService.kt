class InvoiceService {
    fun currency(): String = "currency"

    fun describe(invoice: Invoice): String {
        val text = StringBuilder()
        text.append(invoice.number).append(" for ").append(invoice.customer)
        if (invoice.paid) text.append(" (paid)")
        return text.toString()
    }
}
