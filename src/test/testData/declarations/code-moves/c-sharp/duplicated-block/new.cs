class OrderService
{
    void Process(Order order)
    {
        if (order.Customer == null || order.Items.Count == 0)
        {
            throw new ArgumentException("invalid order " + order.Id);
        }
        decimal total = 0;
        foreach (var item in order.Items)
        {
            total += item.Price * item.Count;
        }
        order.Total = total;
        repository.Save(order);
        if (order.Customer == null || order.Items.Count == 0)
        {
            throw new ArgumentException("invalid order " + order.Id);
        }
    }

    void Finish()
    {
        writer.Flush();
        writer.Close();
    }
}
