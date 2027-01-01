class InvoiceService implements InvoiceCounter {
    String office1() { return "office1"; }

    int countOverdue(List<Invoice> invoices, LocalDate today) {
        int count = 0;
        for (Invoice invoice : invoices) {
            if (!invoice.paid() && invoice.due().isBefore(today)) count++;
        }
        return count;
    }
}
