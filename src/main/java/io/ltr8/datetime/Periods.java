package io.ltr8.datetime;

import java.time.Period;

/**
 * The {@link Period} of a period's months: {@link #of}, the {@link PeriodValue} that {@link PeriodFormat#readPeriod}
 * makes its value with. A period is read and written by {@link PeriodFormat}, {@link PeriodFormat#STANDARD} where no
 * option is set.
 */
public final class Periods {

    private static final int MONTHS_PER_YEAR = 12;

    private Periods() {
    }

    /**
     * The period of {@code months} in years and months, each of the sign of the whole: the {@link PeriodValue} of
     * {@link PeriodFormat#readPeriod}. {@link Period#ofMonths} is another, which keeps the
     * months as months, so {@code Period.ofMonths(18)} is {@code P18M} where this is {@code P1Y6M}, and the two are not
     * equal.
     */
    public static Period of(int months) {
        return Period.of(months / MONTHS_PER_YEAR, months % MONTHS_PER_YEAR, 0);
    }
}
