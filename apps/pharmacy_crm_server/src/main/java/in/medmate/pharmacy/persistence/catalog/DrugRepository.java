package in.medmate.pharmacy.persistence.catalog;

import in.medmate.pharmacy.domain.catalog.Drug;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DrugRepository extends JpaRepository<Drug, String> {

  String WHERE =
      """
      where (:hasText = false
          or lower(d.productId) = :exact
          or d.productName ilike :contains escape '\\'
          or d.displayName ilike :contains escape '\\'
          or d.marketerName ilike :contains escape '\\'
          or lower(coalesce(d.productForm, '')) like :prefix escape '\\'
          or lower(coalesce(d.medicineType, '')) like :prefix escape '\\')
        and (:display = 'any'
          or (:display = 'missing' and d.displayName is null)
          or (:display = 'present' and d.displayName is not null))
        and (:prescription = 'any'
          or (:prescription = 'yes' and d.prescriptionRequired = true)
          or (:prescription = 'no' and d.prescriptionRequired = false))
        and (:formLike is null
          or d.productForm ilike :formLike escape '\\')
        and (:typeLike is null
          or d.medicineType ilike :typeLike escape '\\')
        and (:marketerLike is null
          or d.marketerName ilike :marketerLike escape '\\')
      """;

  String SEARCH_IDS =
      """
      select product_id from drugs where lower(product_id) = :exact
      union
      select product_id from drugs where product_name ilike :contains escape '\\'
      union
      select product_id from drugs where display_name ilike :contains escape '\\'
      union
      select product_id from drugs where marketer_name ilike :contains escape '\\'
      union
      select product_id from drugs where lower(product_form) like :prefix escape '\\'
      union
      select product_id from drugs where lower(medicine_type) like :prefix escape '\\'
      """;

  String LIST_FILTERS =
      """
       and (:display = 'any'
         or (:display = 'missing' and d.display_name is null)
         or (:display = 'present' and d.display_name is not null))
       and (:prescription = 'any'
         or (:prescription = 'yes' and d.prescription_required = true)
         or (:prescription = 'no' and d.prescription_required = false))
       and (:formLike is null or d.product_form ilike :formLike escape '\\')
       and (:typeLike is null or d.medicine_type ilike :typeLike escape '\\')
       and (:marketerLike is null or d.marketer_name ilike :marketerLike escape '\\')
      """;

  List<Drug> findByProductIdIn(Collection<String> ids);

  @Query(
      value = "select d from Drug d " + WHERE,
      countQuery = "select count(d) from Drug d " + WHERE)
  Page<Drug> list(
      @Param("hasText") boolean hasText,
      @Param("exact") String exact,
      @Param("contains") String contains,
      @Param("prefix") String prefix,
      @Param("display") String display,
      @Param("prescription") String prescription,
      @Param("formLike") String formLike,
      @Param("typeLike") String typeLike,
      @Param("marketerLike") String marketerLike,
      Pageable pageable);

  @Query(
      value =
          "select d.product_id from unnest(array(select product_id from ("
              + SEARCH_IDS
              + ") hits)) as hit(product_id) join drugs d on d.product_id = hit.product_id order by "
              + " d.pictured desc, d.product_name asc, d.product_id asc",
      nativeQuery = true)
  List<String> hitIds(
      @Param("exact") String exact,
      @Param("contains") String contains,
      @Param("prefix") String prefix,
      Pageable pageable);

  @Query(
      value =
          "select d.product_id from unnest(array(select product_id from ("
              + SEARCH_IDS
              + ") hits)) as hit(product_id) join drugs d on d.product_id = hit.product_id"
              + " where d.product_id in :ids order by "
              + " d.pictured desc, d.product_name asc, d.product_id asc",
      nativeQuery = true)
  List<String> hitIdsAmong(
      @Param("exact") String exact,
      @Param("contains") String contains,
      @Param("prefix") String prefix,
      @Param("ids") Collection<String> ids,
      Pageable pageable);

  @Query(
      value =
          "select distinct d from Drug d join d.categories category where lower(category) = lower(:category)",
      countQuery =
          "select count(distinct d) from Drug d join d.categories category where lower(category) = lower(:category)")
  Page<Drug> byCategory(@Param("category") String category, Pageable pageable);

  @Query(
      "select count(distinct d) from Drug d join d.categories category where lower(category) = lower(:category)")
  long countByCategory(@Param("category") String category);

  @Query(
      """
      select count(distinct d) from Drug d join d.categories category
      where lower(category) = lower(:category) and d.pictured = true
      """)
  long countPicturedByCategory(@Param("category") String category);

  @Query(
      value =
          "select d.* from unnest(array(select product_id from ("
              + SEARCH_IDS
              + ") hits)) as hit(product_id) join drugs d on d.product_id = hit.product_id where true "
              + LIST_FILTERS
              + " order by d.product_name asc, d.product_id asc",
      countQuery =
          "select count(*) from unnest(array(select product_id from ("
              + SEARCH_IDS
              + ") hits)) as hit(product_id) join drugs d on d.product_id = hit.product_id where true "
              + LIST_FILTERS,
      nativeQuery = true)
  Page<Drug> listSearch(
      @Param("exact") String exact,
      @Param("contains") String contains,
      @Param("prefix") String prefix,
      @Param("display") String display,
      @Param("prescription") String prescription,
      @Param("formLike") String formLike,
      @Param("typeLike") String typeLike,
      @Param("marketerLike") String marketerLike,
      Pageable pageable);

  @Query(
      value = "select d from Drug d " + WHERE + " and d.productId in :ids",
      countQuery = "select count(d) from Drug d " + WHERE + " and d.productId in :ids")
  Page<Drug> listAmong(
      @Param("hasText") boolean hasText,
      @Param("exact") String exact,
      @Param("contains") String contains,
      @Param("prefix") String prefix,
      @Param("display") String display,
      @Param("prescription") String prescription,
      @Param("formLike") String formLike,
      @Param("typeLike") String typeLike,
      @Param("marketerLike") String marketerLike,
      @Param("ids") Collection<String> ids,
      Pageable pageable);

  @Query(
      value =
          """
          select distinct d from Drug d join d.categories category
          where lower(category) = lower(:category) and d.productId in :ids
          """,
      countQuery =
          """
          select count(distinct d) from Drug d join d.categories category
          where lower(category) = lower(:category) and d.productId in :ids
          """)
  Page<Drug> byCategoryAmong(
      @Param("category") String category, @Param("ids") Collection<String> ids, Pageable pageable);

  @Query(
      """
      select count(distinct d) from Drug d join d.categories category
      where lower(category) = lower(:category) and d.productId in :ids
      """)
  long countByCategoryAmong(
      @Param("category") String category, @Param("ids") Collection<String> ids);

  @Query(
      """
      select count(distinct d) from Drug d join d.categories category
      where lower(category) = lower(:category) and d.pictured = true and d.productId in :ids
      """)
  long countPicturedByCategoryAmong(
      @Param("category") String category, @Param("ids") Collection<String> ids);

  @Query(
      value =
          """
          select min(segment)
          from (
            (
              select distinct on (lower(segment)) segment
              from drug_categories
              where length(btrim(segment)) between 1 and 80
                and (:from = '' or starts_with(lower(segment), :from))
              order by lower(segment), segment
              limit :limit
            )
            union all
            (
              select distinct on (lower(segment)) segment
              from otc_fmcg_categories
              where length(btrim(segment)) between 1 and 80
                and (:from = '' or starts_with(lower(segment), :from))
              order by lower(segment), segment
              limit :limit
            )
          ) labels
          group by lower(segment)
          order by lower(min(segment)), min(segment)
          limit :limit
          """,
      nativeQuery = true)
  List<String> categoryLabels(@Param("from") String from, @Param("limit") int limit);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select d from Drug d where d.productId = :id")
  Optional<Drug> lockById(@Param("id") String id);
}
