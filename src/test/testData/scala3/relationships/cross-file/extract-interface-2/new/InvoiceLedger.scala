class InvoiceLedger extends InvoiceCounter:
  def office2: String = "office2"

  def countOverdue(invoices: List[Invoice], today: LocalDate): Int =
    var count = 0
    for invoice <- invoices do
      if !invoice.paid && invoice.due.isBefore(today) then count += 1
    count
