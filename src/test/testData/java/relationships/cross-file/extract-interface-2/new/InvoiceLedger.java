class InvoiceLedger implements InvoiceCounter {
    String office2() { return "office2"; }

    int countOverdue(List<Invoice> invoices, LocalDate today) {
        int count = 0;
        for (Invoice invoice : invoices) {
            if (!invoice.paid() && invoice.due().isBefore(today)) count++;
        }
        return count;
    }
}
