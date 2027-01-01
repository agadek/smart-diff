interface InvoiceCounter {
    fun countOverdue(invoices: List<Invoice>, today: LocalDate): Int
}
