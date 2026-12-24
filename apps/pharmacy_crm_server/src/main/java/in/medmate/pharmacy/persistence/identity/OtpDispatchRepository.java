package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.OtpDispatch;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OtpDispatchRepository extends JpaRepository<OtpDispatch, String> {

  /**
   * Counts one send. Returns 0 when the window is already full. The row stays locked until commit.
   */
  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      value =
          """
          insert into otp_dispatch as d (scope_key, window_started, send_count)
          values (:key, :now, 1)
          on conflict (scope_key) do update set
            window_started = case when d.window_started <= :stale then :now else d.window_started end,
            send_count = case when d.window_started <= :stale then 1 else d.send_count + 1 end
          where d.window_started <= :stale or d.send_count < :cap
          """,
      nativeQuery = true)
  int admit(
      @Param("key") String key,
      @Param("now") Instant now,
      @Param("stale") Instant stale,
      @Param("cap") int cap);

  @Modifying(flushAutomatically = true)
  @Query("delete from OtpDispatch d where d.scopeKey = :key")
  int forget(@Param("key") String key);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query("delete from OtpDispatch d where d.windowStarted < :before")
  int deleteStarted(@Param("before") Instant before);
}
