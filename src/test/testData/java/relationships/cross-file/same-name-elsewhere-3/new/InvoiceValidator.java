class InvoiceValidator {
    void validate(Invoice invoice) {
        if (invoice.total().signum() < 0) throw new IllegalStateException("negative total " + invoice.number());
        if (invoice.due() == null) throw new IllegalStateException("no due date on " + invoice.number());
    }
}
