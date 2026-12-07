<?php

function total(array $values): int
{
    $sum = 0;
    foreach ($values as $v) {
        $sum += $v;
    }
    return $sum;
}

function report(array $values): int
{
    return total($values) * 2;
}
