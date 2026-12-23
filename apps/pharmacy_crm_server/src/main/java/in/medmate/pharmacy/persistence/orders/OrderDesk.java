package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderLine;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.orders.OrderRules.DeskQuery;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class OrderDesk {

  @PersistenceContext private EntityManager entities;

  public Hit search(DeskQuery desk) {
    CriteriaBuilder builder = entities.getCriteriaBuilder();
    CriteriaQuery<CustomerOrder> query = builder.createQuery(CustomerOrder.class);
    Root<CustomerOrder> root = query.from(CustomerOrder.class);
    query.where(filters(builder, query, root, desk, true));
    if ("oldest".equals(desk.sort())) {
      String since = OrderRules.STUCK.equals(desk.status()) ? "updatedAt" : "createdAt";
      query.orderBy(builder.asc(root.get(since)), builder.asc(root.get("id")));
    } else if ("payable".equals(desk.sort())) {
      query.orderBy(builder.desc(root.get("payable")), builder.desc(root.get("id")));
    } else {
      query.orderBy(builder.desc(root.get("createdAt")), builder.desc(root.get("id")));
    }
    List<CustomerOrder> rows =
        entities
            .createQuery(query)
            .setFirstResult((desk.page() - 1) * desk.size())
            .setMaxResults(desk.size())
            .getResultList();

    CriteriaQuery<Long> counted = builder.createQuery(Long.class);
    Root<CustomerOrder> countRoot = counted.from(CustomerOrder.class);
    counted
        .select(builder.count(countRoot))
        .where(filters(builder, counted, countRoot, desk, true));
    long total = entities.createQuery(counted).getSingleResult();

    CriteriaQuery<Tuple> grouped = builder.createTupleQuery();
    Root<CustomerOrder> bucket = grouped.from(CustomerOrder.class);
    grouped.multiselect(bucket.get("status"), builder.count(bucket));
    grouped.where(filters(builder, grouped, bucket, desk, false));
    grouped.groupBy(bucket.get("status"));
    Map<String, Long> counts = new LinkedHashMap<>();
    for (Tuple tuple : entities.createQuery(grouped).getResultList()) {
      counts.put(tuple.get(0, String.class), tuple.get(1, Long.class));
    }
    return new Hit(rows, total, counts);
  }

  public List<BillRow> bills(UUID orderId) {
    List<Tuple> rows =
        entities
            .createQuery(
                """
                select bill.pharmacyId as pharmacyId, bill.number as number,
                       bill.payable as payable, bill.soldAt as soldAt
                from Bill bill
                where bill.orderId = :id and bill.channel = :channel
                order by bill.soldAt asc
                """,
                Tuple.class)
            .setParameter("id", orderId)
            .setParameter("channel", "online")
            .getResultList();
    List<BillRow> out = new ArrayList<>();
    for (Tuple row : rows) {
      out.add(
          new BillRow(
              row.get("pharmacyId", UUID.class),
              row.get("number", String.class),
              row.get("payable", BigDecimal.class),
              row.get("soldAt", Instant.class)));
    }
    return out;
  }

  private static Predicate[] filters(
      CriteriaBuilder builder,
      CriteriaQuery<?> query,
      Root<CustomerOrder> order,
      DeskQuery desk,
      boolean status) {
    List<Predicate> predicates = new ArrayList<>();
    if (status && OrderRules.STUCK.equals(desk.status())) {
      predicates.add(builder.not(order.get("status").in(OrderRules.finished())));
      predicates.add(
          builder.lessThan(
              order.<Instant>get("updatedAt"), Instant.now().minus(OrderRules.STUCK_AFTER)));
    } else if (status && desk.status() != null) {
      predicates.add(builder.equal(order.get("status"), desk.status()));
    }
    if (desk.paymentStatus() != null) {
      predicates.add(builder.equal(order.get("paymentStatus"), desk.paymentStatus()));
    }
    if (desk.paymentMethod() != null) {
      predicates.add(builder.equal(order.get("paymentMethod"), desk.paymentMethod()));
    }
    if (desk.deliveryType() != null) {
      predicates.add(builder.equal(order.get("deliveryType"), desk.deliveryType()));
    }
    if (desk.from() != null) {
      predicates.add(builder.greaterThanOrEqualTo(order.get("createdAt"), desk.from()));
    }
    if (desk.to() != null) {
      predicates.add(builder.lessThanOrEqualTo(order.get("createdAt"), desk.to()));
    }
    if ("required".equals(desk.prescription()) || "none".equals(desk.prescription())) {
      Subquery<UUID> lines = query.subquery(UUID.class);
      Root<CustomerOrderLine> line = lines.from(CustomerOrderLine.class);
      lines.select(line.get("id"));
      lines.where(
          builder.equal(line.get("orderId"), order.get("id")),
          builder.isTrue(line.get("requiresPrescription")));
      Predicate exists = builder.exists(lines);
      predicates.add("required".equals(desk.prescription()) ? exists : builder.not(exists));
    }
    if (desk.query() != null) {
      String pattern = OrderRules.like(desk.query());
      Subquery<Integer> shops = query.subquery(Integer.class);
      Root<CustomerOrderPharmacy> shop = shops.from(CustomerOrderPharmacy.class);
      shops.select(builder.literal(1));
      shops.where(
          builder.equal(shop.get("orderId"), order.get("id")),
          builder.like(builder.lower(shop.get("name")), pattern, '\\'));
      predicates.add(
          builder.or(
              builder.like(
                  builder.lower(builder.function("text", String.class, order.get("id"))),
                  pattern,
                  '\\'),
              builder.like(builder.lower(order.get("patientPhone")), pattern, '\\'),
              builder.like(builder.lower(order.get("patientName")), pattern, '\\'),
              builder.like(
                  builder.lower(builder.coalesce(order.get("couponCode"), builder.literal(""))),
                  pattern,
                  '\\'),
              builder.exists(shops),
              builder.like(
                  builder.lower(
                      builder.coalesce(
                          order.get("shipTo").get("receiverPhone"), builder.literal(""))),
                  pattern,
                  '\\')));
    }
    return predicates.toArray(Predicate[]::new);
  }

  public record Hit(List<CustomerOrder> orders, long total, Map<String, Long> counts) {}

  public record BillRow(UUID pharmacyId, String number, BigDecimal payable, Instant soldAt) {}
}
