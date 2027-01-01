class InvoiceService {
    String currency() { return "currency"; }

    String summary(List<Invoice> invoices, LocalDate today) {
        int count = reports.countOverdue(invoices, today);
        return "Summary: " + count;
    }
}
