package in.medmate.pharmacy.domain.crm;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "crm_campaign")
public class CrmCampaign {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, columnDefinition = "text")
  private String name;

  @Column(nullable = false, columnDefinition = "text")
  private String segment;

  @Column(nullable = false, columnDefinition = "text")
  private String channel;

  @Column(nullable = false, columnDefinition = "text")
  private String message;

  @Column(name = "offer_label", columnDefinition = "text")
  private String offerLabel;

  @Column(nullable = false)
  private int reach;

  @Column(nullable = false, columnDefinition = "text")
  private String audience;

  @Column(name = "run_at", nullable = false)
  private Instant runAt;

  @Column(nullable = false, columnDefinition = "text")
  private String status;

  @Column(name = "sent_at")
  private Instant sentAt;

  protected CrmCampaign() {}

  public static CrmCampaign create(
      UUID pharmacyId,
      String name,
      String segment,
      String channel,
      String message,
      String offerLabel,
      List<String> phones,
      Instant runAt,
      String status) {
    CrmCampaign row = new CrmCampaign();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.name = name;
    row.segment = segment;
    row.channel = channel;
    row.message = message;
    row.offerLabel = offerLabel;
    row.reach = phones.size();
    List<String> ordered = new ArrayList<>(phones);
    ordered.sort(String::compareTo);
    row.audience = String.join(",", ordered);
    row.runAt = runAt;
    row.status = status;
    return row;
  }

  public UUID getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public String getSegment() {
    return segment;
  }

  public String getChannel() {
    return channel;
  }

  public String getMessage() {
    return message;
  }

  public String getOfferLabel() {
    return offerLabel;
  }

  public int getReach() {
    return reach;
  }

  public Instant getRunAt() {
    return runAt;
  }

  public String getStatus() {
    return status;
  }

  public Instant getSentAt() {
    return sentAt;
  }

  public List<String> audience() {
    if (audience == null || audience.isBlank()) {
      return List.of();
    }
    return List.copyOf(Arrays.asList(audience.split(",", -1)));
  }
}
