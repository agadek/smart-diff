interface InvoiceCounter {
    int countOverdue(List<Invoice> invoices, LocalDate today);
}
