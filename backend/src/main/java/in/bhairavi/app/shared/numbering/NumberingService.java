package in.bhairavi.app.shared.numbering;

import java.time.LocalDate;

import in.bhairavi.app.shared.id.UuidV7;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gap-free human numbers (TRD 6.2). The period's {@code number_sequence} row is locked with
 * {@code SELECT … FOR UPDATE} inside the caller's transaction, so two users saving at the same second wait for each
 * other and get different numbers, and a rolled-back save gives its number back. Never max()+1.
 *
 * <p>Must be called inside the transaction that saves the numbered record ({@code MANDATORY}); the lock is held
 * until that transaction ends, so keep the rest of it short.
 */
@Service
public class NumberingService {

    private final JdbcClient jdbc;
    private final NumberingProperties props;

    public NumberingService(JdbcClient jdbc, NumberingProperties props) {
        this.jdbc = jdbc;
        this.props = props;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public IssuedNumber next(SequenceKey key, LocalDate businessDate) {
        String period = key.period(businessDate);
        // First number of a period: create the row. A concurrent creator waits on the unique key, then does nothing.
        jdbc.sql("""
                INSERT INTO number_sequence (id, seq_key, period, next_value)
                VALUES (:id, :key, :period, :start)
                ON CONFLICT (seq_key, period) DO NOTHING
                """)
                .param("id", UuidV7.next())
                .param("key", key.name())
                .param("period", period)
                .param("start", props.startFor(key, period))
                .update();
        long value = jdbc.sql("SELECT next_value FROM number_sequence WHERE seq_key = :key AND period = :period FOR UPDATE")
                .param("key", key.name())
                .param("period", period)
                .query(Long.class)
                .single();
        jdbc.sql("""
                UPDATE number_sequence SET next_value = next_value + 1, version = version + 1, updated_at = now()
                WHERE seq_key = :key AND period = :period
                """)
                .param("key", key.name())
                .param("period", period)
                .update();
        return new IssuedNumber(key, period, value, key.format(value, period));
    }

    /**
     * After importing paper notes: the series continues after {@code used} (e.g. MOIN, 2025, 27 → next MOIN028/2025).
     * Never moves a series back.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void continueAfter(SequenceKey key, String period, long used) {
        long next = Math.max(props.startFor(key, period), used + 1);
        jdbc.sql("""
                INSERT INTO number_sequence (id, seq_key, period, next_value)
                VALUES (:id, :key, :period, :next)
                ON CONFLICT (seq_key, period) DO UPDATE
                   SET next_value = GREATEST(number_sequence.next_value, EXCLUDED.next_value),
                       version = number_sequence.version + 1, updated_at = now()
                """)
                .param("id", UuidV7.next()).param("key", key.name()).param("period", period).param("next", next)
                .update();
    }

    /** A number taken from a series: e.g. MOIN, 2026, 27, "MOIN027/2026". */
    public record IssuedNumber(SequenceKey key, String period, long value, String text) {
    }
}
