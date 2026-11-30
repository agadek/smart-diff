fn calculate_total(values: &[i32]) -> i32 {
    values.iter().sum()
}

fn report(values: &[i32]) -> i32 {
    calculate_total(values) * 2
}
