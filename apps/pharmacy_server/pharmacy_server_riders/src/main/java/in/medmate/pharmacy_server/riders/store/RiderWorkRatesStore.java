package in.medmate.pharmacy_server.riders.store;

import in.medmate.pharmacy_server.riders.RiderWorkRates;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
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
        RiderWorkRates.Amounts amounts = jdbc.sql(
                        """
                        SELECT per_order_rupees, per_km_rupees
                        FROM rider_work_rates
                        WHERE id = TRUE
                        """)
                .query(RiderWorkRatesStore::amounts)
                .optional()
                .orElseGet(RiderWorkRates::empty);
        List<RiderWorkRates.Stage> stages = jdbc.sql(
                        """
                        SELECT order_count, bonus_rupees
                        FROM rider_daily_bonus_stage
                        ORDER BY order_count
                        """)
                .query(RiderWorkRatesStore::stage)
                .list();
        return new RiderWorkRates.Amounts(amounts.perOrderRupees(), amounts.perKmRupees(), List.copyOf(stages));
    }

    public void save(RiderWorkRates.Amounts amounts, Instant now) {
        jdbc.sql(
                        """
                        INSERT INTO rider_work_rates (id, per_order_rupees, per_km_rupees, updated_at)
                        VALUES (TRUE, :perOrder, :perKm, :now)
                        ON CONFLICT (id) DO UPDATE
                        SET per_order_rupees = EXCLUDED.per_order_rupees,
                            per_km_rupees = EXCLUDED.per_km_rupees,
                            updated_at = EXCLUDED.updated_at
                        """)
                .param("perOrder", amounts.perOrderRupees(), Types.INTEGER)
                .param("perKm", amounts.perKmRupees(), Types.INTEGER)
                .param("now", Timestamp.from(now))
                .update();
        jdbc.sql("DELETE FROM rider_daily_bonus_stage").update();
        for (RiderWorkRates.Stage stage : amounts.dailyBonuses()) {
            jdbc.sql(
                            """
                            INSERT INTO rider_daily_bonus_stage (order_count, bonus_rupees)
                            VALUES (:orders, :bonus)
                            """)
                    .param("orders", stage.orderCount())
                    .param("bonus", stage.bonusRupees())
                    .update();
        }
    }

    private static RiderWorkRates.Amounts amounts(ResultSet rs, int row) throws SQLException {
        return new RiderWorkRates.Amounts(
                rs.getObject("per_order_rupees", Integer.class),
                rs.getObject("per_km_rupees", Integer.class),
                List.of());
    }

    private static RiderWorkRates.Stage stage(ResultSet rs, int row) throws SQLException {
        return new RiderWorkRates.Stage(rs.getInt("order_count"), rs.getInt("bonus_rupees"));
    }
}
