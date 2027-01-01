class InvoiceService:
  def currency: String = "currency"

  def describe(invoice: Invoice): String =
    val text = StringBuilder()
    text.append(invoice.number).append(" for ").append(invoice.customer)
    if invoice.paid then text.append(" (paid)")
    text.toString()
