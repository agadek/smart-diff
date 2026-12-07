package svc

func Sum(values []int) int {
	sum := 0
	for _, v := range values {
		sum += v
	}
	return sum
}

func Report(values []int) int {
	return Sum(values) * 2
}
