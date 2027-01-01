class InvoiceLedger : InvoiceCounter {
    fun office2(): String = "office2"

    override fun countOverdue(invoices: List<Invoice>, today: LocalDate): Int {
        var count = 0
        for (invoice in invoices) {
            if (!invoice.paid && invoice.due.isBefore(today)) count++
        }
        return count
    }
}
