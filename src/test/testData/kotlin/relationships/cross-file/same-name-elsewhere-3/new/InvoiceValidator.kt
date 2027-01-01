class InvoiceValidator {
    fun validate(invoice: Invoice) {
        check(invoice.total.signum() >= 0) { "negative total ${invoice.number}" }
        check(invoice.due != null) { "no due date on ${invoice.number}" }
    }
}
