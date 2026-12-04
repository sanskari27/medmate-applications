package in.medmate.pharmacy_server.riders.store;

import in.medmate.pharmacy_server.riders.RiderWorkRates;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@Profile({"local", "prod", "identity-it"})
public class RiderWorkRatesStore {

    private final JdbcClient jdbc;

    public RiderWorkRatesStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public RiderWorkRates.Amounts read() {
        return jdbc.sql(
                        """
                        SELECT per_order_rupees, per_km_rupees, daily_bonus_rupees
                        FROM rider_work_rates
                        WHERE id = TRUE
                        """)
                .query(RiderWorkRatesStore::amounts)
                .optional()
                .orElseGet(RiderWorkRates::empty);
    }

    public void save(RiderWorkRates.Amounts amounts, Instant now) {
        jdbc.sql(
                        """
                        INSERT INTO rider_work_rates (
                            id, per_order_rupees, per_km_rupees, daily_bonus_rupees, updated_at)
                        VALUES (TRUE, :perOrder, :perKm, :dailyBonus, :now)
                        ON CONFLICT (id) DO UPDATE
                        SET per_order_rupees = EXCLUDED.per_order_rupees,
                            per_km_rupees = EXCLUDED.per_km_rupees,
                            daily_bonus_rupees = EXCLUDED.daily_bonus_rupees,
                            updated_at = EXCLUDED.updated_at
                        """)
                .param("perOrder", amounts.perOrderRupees(), Types.INTEGER)
                .param("perKm", amounts.perKmRupees(), Types.INTEGER)
                .param("dailyBonus", amounts.dailyBonusRupees(), Types.INTEGER)
                .param("now", Timestamp.from(now))
                .update();
    }

    private static RiderWorkRates.Amounts amounts(ResultSet rs, int row) throws SQLException {
        return new RiderWorkRates.Amounts(
                rs.getObject("per_order_rupees", Integer.class),
                rs.getObject("per_km_rupees", Integer.class),
                rs.getObject("daily_bonus_rupees", Integer.class));
    }
}
