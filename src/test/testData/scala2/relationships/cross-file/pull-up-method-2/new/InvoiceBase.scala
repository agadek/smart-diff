abstract class InvoiceBase {
  def currency: String = "currency"

  def countOverdue(invoices: List[Invoice], today: LocalDate): Int = {
    var count = 0
    for (invoice <- invoices) {
      if (!invoice.paid && invoice.due.isBefore(today)) count += 1
    }
    count
  }
}
