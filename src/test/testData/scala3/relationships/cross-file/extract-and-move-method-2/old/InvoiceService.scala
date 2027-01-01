class InvoiceService:
  def currency: String = "currency"

  def summary(invoices: List[Invoice], today: LocalDate): String =
    var count = 0
    for invoice <- invoices do
      if !invoice.paid && invoice.due.isBefore(today) then count += 1
    "Summary: " + count
