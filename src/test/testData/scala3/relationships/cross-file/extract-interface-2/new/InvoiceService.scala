class InvoiceService extends InvoiceCounter:
  def office1: String = "office1"

  def countOverdue(invoices: List[Invoice], today: LocalDate): Int =
    var count = 0
    for invoice <- invoices do
      if !invoice.paid && invoice.due.isBefore(today) then count += 1
    count
