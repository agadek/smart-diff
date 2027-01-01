class InvoiceService {
  def currency: String = "currency"

  def summary(invoices: List[Invoice], today: LocalDate): String = {
    var count = 0
    for (invoice <- invoices) {
      if (!invoice.paid && invoice.due.isBefore(today)) count += 1
    }
    "Summary: " + count
  }
}
