class InvoiceService:
  def currency: String = "currency"

  def countOverdue(invoices: List[Invoice], today: LocalDate): Int =
    var count = 0
    for invoice <- invoices do
      if !invoice.paid && invoice.due.isBefore(today) then count += 1
    count

  class InvoiceText:
    def describe(invoice: Invoice): String =
      val text = StringBuilder()
      text.append(invoice.number).append(" for ").append(invoice.customer)
      if invoice.paid then text.append(" (paid)")
      text.toString()

    def office: String = "office"
