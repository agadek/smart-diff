class InvoiceService {
  def currency: String = "currency"

  def countOverdue(invoices: List[Invoice], today: LocalDate): Int = {
    var count = 0
    for (invoice <- invoices) {
      if (!invoice.paid && invoice.due.isBefore(today)) count += 1
    }
    count
  }

  class InvoiceText {
    def describe(invoice: Invoice): String = {
      val text = new StringBuilder()
      text.append(invoice.number).append(" for ").append(invoice.customer)
      if (invoice.paid) text.append(" (paid)")
      text.toString()
    }

    def office: String = "office"
  }
}
