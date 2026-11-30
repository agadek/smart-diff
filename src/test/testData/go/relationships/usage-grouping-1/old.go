package svc

func Total(values []int) int {
	sum := 0
	for _, v := range values {
		sum += v
	}
	return sum
}

func Report(values []int) int {
	return Total(values) * 2
}
