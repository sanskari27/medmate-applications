package in.medmate.pharmacy.persistence.notifications;

import in.medmate.pharmacy.domain.notifications.DevicePushToken;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DevicePushTokenRepository extends JpaRepository<DevicePushToken, UUID> {

  Optional<DevicePushToken> findByAccountIdAndPlatform(UUID accountId, String platform);

  List<DevicePushToken> findByAccountIdAndAudience(UUID accountId, String audience);

  void deleteByAccountId(UUID accountId);

  void deleteByAccountIdAndAudienceAndPlatformAndToken(
      UUID accountId, String audience, String platform, String token);
}
