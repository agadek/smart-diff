<?php

function sum(array $values): int
{
    $sum = 0;
    foreach ($values as $v) {
        $sum += $v;
    }
    return $sum;
}

function report(array $values): int
{
    return sum($values) * 2;
}
