class Orders
{
    void Process(int id)
    {
        if (store.Customer(id) == null || store.Items(id).Count == 0)
        {
            throw new ArgumentException("invalid order " + id);
        }
        decimal total = 0;
        foreach (var item in store.Items(id))
        {
            total += item.Price * item.Count;
        }
        store.Save(id, total);
        if (store.Customer(id) == null || store.Items(id).Count == 0)
        {
            throw new ArgumentException("invalid order " + id);
        }
    }

    void Finish(int id)
    {
        writer.Flush();
        writer.Close();
    }
}
