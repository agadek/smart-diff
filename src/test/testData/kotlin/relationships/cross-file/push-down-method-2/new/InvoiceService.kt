class InvoiceService : InvoiceBase() {
    fun office1(): String = "office1"

    fun countOverdue(invoices: List<Invoice>, today: LocalDate): Int {
        var count = 0
        for (invoice in invoices) {
            if (!invoice.paid && invoice.due.isBefore(today)) count++
        }
        return count
    }
}
