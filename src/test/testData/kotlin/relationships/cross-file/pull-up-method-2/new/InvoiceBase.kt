abstract class InvoiceBase {
    fun currency(): String = "currency"

    fun countOverdue(invoices: List<Invoice>, today: LocalDate): Int {
        var count = 0
        for (invoice in invoices) {
            if (!invoice.paid && invoice.due.isBefore(today)) count++
        }
        return count
    }
}
