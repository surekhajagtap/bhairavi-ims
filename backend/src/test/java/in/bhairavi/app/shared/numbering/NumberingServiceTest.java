package in.bhairavi.app.shared.numbering;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.LongStream;

import in.bhairavi.app.shared.numbering.NumberingService.IssuedNumber;
import in.bhairavi.app.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * TRD 6.2 / INVT-04 and the PRD acceptance criterion "two users saving at the same second get different numbers;
 * numbers never skip or repeat". Each test uses its own far-future year so tests do not share rows.
 */
@TestPropertySource(properties = "bhairavi.numbering.start.FTIN-2093=42")
class NumberingServiceTest extends IntegrationTest {

    @Autowired
    NumberingService numbering;

    @Autowired
    TransactionTemplate tx;

    IssuedNumber take(SequenceKey key, int year) {
        return tx.execute(s -> numbering.next(key, LocalDate.of(year, 6, 1)));
    }

    @Test
    void formatsAndCountsPerSeriesAndYear() {
        assertThat(take(SequenceKey.MOIN, 2090).text()).isEqualTo("MOIN001/2090");
        assertThat(take(SequenceKey.MOIN, 2090).text()).isEqualTo("MOIN002/2090");
        assertThat(take(SequenceKey.FTIN, 2090).text()).isEqualTo("FTIN001/2090");
        // A new calendar year restarts at 1.
        assertThat(take(SequenceKey.MOIN, 2091).text()).isEqualTo("MOIN001/2091");
        assertThat(take(SequenceKey.MOIN, 2090).text()).isEqualTo("MOIN003/2090");
    }

    @Test
    void periodIsTheCalendarYearOfTheBusinessDate() {
        IssuedNumber dec31 = tx.execute(s -> numbering.next(SequenceKey.MOIN, LocalDate.of(2092, 12, 31)));
        IssuedNumber jan1 = tx.execute(s -> numbering.next(SequenceKey.MOIN, LocalDate.of(2093, 1, 1)));
        assertThat(dec31.period()).isEqualTo("2092");
        assertThat(jan1.text()).isEqualTo("MOIN001/2093");
    }

    @Test
    void startsFromTheConfiguredNumber() {
        assertThat(take(SequenceKey.FTIN, 2093).text()).isEqualTo("FTIN042/2093");
        assertThat(take(SequenceKey.FTIN, 2093).text()).isEqualTo("FTIN043/2093");
    }

    @Test
    void rolledBackSaveGivesItsNumberBack() {
        assertThat(take(SequenceKey.MOIN, 2094).value()).isEqualTo(1);
        tx.executeWithoutResult(s -> {
            assertThat(numbering.next(SequenceKey.MOIN, LocalDate.of(2094, 1, 1)).value()).isEqualTo(2);
            s.setRollbackOnly();
        });
        assertThat(take(SequenceKey.MOIN, 2094).value()).isEqualTo(2);
    }

    @Test
    void refusesToRunOutsideTheSavingTransaction() {
        assertThatThrownBy(() -> numbering.next(SequenceKey.MOIN, LocalDate.of(2095, 1, 1)))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void parallelSavesGetDistinctGapFreeNumbers() throws Exception {
        int users = 16;
        int perUser = 5;
        CountDownLatch start = new CountDownLatch(1);
        List<Future<List<Long>>> futures = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(users)) {
            for (int u = 0; u < users; u++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    List<Long> mine = new ArrayList<>();
                    for (int i = 0; i < perUser; i++) {
                        mine.add(take(SequenceKey.MOIN, 2096).value());
                    }
                    return mine;
                }));
            }
            start.countDown();
            List<Long> all = new ArrayList<>();
            for (Future<List<Long>> f : futures) {
                all.addAll(f.get());
            }
            // Every number 1..80 exactly once: no repeats and no gaps.
            assertThat(all).containsExactlyInAnyOrderElementsOf(
                    LongStream.rangeClosed(1, (long) users * perUser).boxed().toList());
        }
    }
}
