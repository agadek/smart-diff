class InvoiceService {
    fun currency(): String = "currency"

    fun summary(invoices: List<Invoice>, today: LocalDate): String {
        var count = 0
        for (invoice in invoices) {
            if (!invoice.paid && invoice.due.isBefore(today)) count++
        }
        return "Summary: " + count
    }
}
