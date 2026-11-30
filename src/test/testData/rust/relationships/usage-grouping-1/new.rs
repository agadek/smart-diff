fn compute_sum(values: &[i32]) -> i32 {
    values.iter().sum()
}

fn report(values: &[i32]) -> i32 {
    compute_sum(values) * 2
}
