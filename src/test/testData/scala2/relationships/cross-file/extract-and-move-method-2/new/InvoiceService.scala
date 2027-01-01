class InvoiceService {
  def currency: String = "currency"

  def summary(invoices: List[Invoice], today: LocalDate): String = {
    val count = reports.countOverdue(invoices, today)
    "Summary: " + count
  }
}
