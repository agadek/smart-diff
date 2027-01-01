class InvoiceService {
    fun currency(): String = "currency"

    fun summary(invoices: List<Invoice>, today: LocalDate): String {
        val count = reports.countOverdue(invoices, today)
        return "Summary: " + count
    }
}
