package in.medmate.pharmacy.persistence.catalog;

import in.medmate.pharmacy.domain.catalog.Fmcg;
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

public interface FmcgRepository extends JpaRepository<Fmcg, String> {

  String WHERE =
      """
      where (:hasText = false
          or lower(f.productId) = :exact
          or f.productName ilike :contains escape '\\'
          or f.displayName ilike :contains escape '\\'
          or f.marketerName ilike :contains escape '\\'
          or f.marketingCompany ilike :contains escape '\\'
          or lower(coalesce(f.productForm, '')) like :prefix escape '\\'
          or lower(coalesce(f.type, '')) like :prefix escape '\\')
        and (:display = 'any'
          or (:display = 'missing' and f.displayName is null)
          or (:display = 'present' and f.displayName is not null))
        and (:formLike is null
          or f.productForm ilike :formLike escape '\\')
        and (:typeLike is null
          or f.type ilike :typeLike escape '\\')
        and (:marketerLike is null
          or f.marketerName ilike :marketerLike escape '\\'
          or f.marketingCompany ilike :marketerLike escape '\\')
      """;

  String SEARCH_IDS =
      """
      select product_id from otc_fmcg where lower(product_id) = :exact
      union
      select product_id from otc_fmcg where product_name ilike :contains escape '\\'
      union
      select product_id from otc_fmcg where display_name ilike :contains escape '\\'
      union
      select product_id from otc_fmcg where marketer_name ilike :contains escape '\\'
      union
      select product_id from otc_fmcg where marketing_company ilike :contains escape '\\'
      union
      select product_id from otc_fmcg where lower(product_form) like :prefix escape '\\'
      union
      select product_id from otc_fmcg where lower(type) like :prefix escape '\\'
      """;

  String LIST_FILTERS =
      """
       and (:display = 'any'
         or (:display = 'missing' and f.display_name is null)
         or (:display = 'present' and f.display_name is not null))
       and (:formLike is null or f.product_form ilike :formLike escape '\\')
       and (:typeLike is null or f.type ilike :typeLike escape '\\')
       and (:marketerLike is null
         or f.marketer_name ilike :marketerLike escape '\\'
         or f.marketing_company ilike :marketerLike escape '\\')
      """;

  List<Fmcg> findByProductIdIn(Collection<String> ids);

  @Query(
      value = "select f from Fmcg f " + WHERE,
      countQuery = "select count(f) from Fmcg f " + WHERE)
  Page<Fmcg> list(
      @Param("hasText") boolean hasText,
      @Param("exact") String exact,
      @Param("contains") String contains,
      @Param("prefix") String prefix,
      @Param("display") String display,
      @Param("formLike") String formLike,
      @Param("typeLike") String typeLike,
      @Param("marketerLike") String marketerLike,
      Pageable pageable);

  @Query(
      value =
          "select f.product_id from unnest(array(select product_id from ("
              + SEARCH_IDS
              + ") hits)) as hit(product_id) join otc_fmcg f on f.product_id = hit.product_id order by "
              + " f.pictured desc, f.product_name asc nulls last, f.product_id asc",
      nativeQuery = true)
  List<String> hitIds(
      @Param("exact") String exact,
      @Param("contains") String contains,
      @Param("prefix") String prefix,
      Pageable pageable);

  @Query(
      value =
          "select f.product_id from unnest(array(select product_id from ("
              + SEARCH_IDS
              + ") hits)) as hit(product_id) join otc_fmcg f on f.product_id = hit.product_id"
              + " where f.product_id in :ids order by "
              + " f.pictured desc, f.product_name asc nulls last, f.product_id asc",
      nativeQuery = true)
  List<String> hitIdsAmong(
      @Param("exact") String exact,
      @Param("contains") String contains,
      @Param("prefix") String prefix,
      @Param("ids") Collection<String> ids,
      Pageable pageable);

  @Query(
      value =
          "select distinct f from Fmcg f join f.categories category where lower(category) = lower(:category)",
      countQuery =
          "select count(distinct f) from Fmcg f join f.categories category where lower(category) = lower(:category)")
  Page<Fmcg> byCategory(@Param("category") String category, Pageable pageable);

  @Query(
      "select count(distinct f) from Fmcg f join f.categories category where lower(category) = lower(:category)")
  long countByCategory(@Param("category") String category);

  @Query(
      """
      select count(distinct f) from Fmcg f join f.categories category
      where lower(category) = lower(:category) and f.pictured = true
      """)
  long countPicturedByCategory(@Param("category") String category);

  @Query(
      value =
          "select f.* from unnest(array(select product_id from ("
              + SEARCH_IDS
              + ") hits)) as hit(product_id) join otc_fmcg f on f.product_id = hit.product_id where true "
              + LIST_FILTERS
              + " order by f.product_name asc nulls last, f.product_id asc",
      countQuery =
          "select count(*) from unnest(array(select product_id from ("
              + SEARCH_IDS
              + ") hits)) as hit(product_id) join otc_fmcg f on f.product_id = hit.product_id where true "
              + LIST_FILTERS,
      nativeQuery = true)
  Page<Fmcg> listSearch(
      @Param("exact") String exact,
      @Param("contains") String contains,
      @Param("prefix") String prefix,
      @Param("display") String display,
      @Param("formLike") String formLike,
      @Param("typeLike") String typeLike,
      @Param("marketerLike") String marketerLike,
      Pageable pageable);

  @Query(
      value = "select f from Fmcg f " + WHERE + " and f.productId in :ids",
      countQuery = "select count(f) from Fmcg f " + WHERE + " and f.productId in :ids")
  Page<Fmcg> listAmong(
      @Param("hasText") boolean hasText,
      @Param("exact") String exact,
      @Param("contains") String contains,
      @Param("prefix") String prefix,
      @Param("display") String display,
      @Param("formLike") String formLike,
      @Param("typeLike") String typeLike,
      @Param("marketerLike") String marketerLike,
      @Param("ids") Collection<String> ids,
      Pageable pageable);

  @Query(
      value =
          """
          select distinct f from Fmcg f join f.categories category
          where lower(category) = lower(:category) and f.productId in :ids
          """,
      countQuery =
          """
          select count(distinct f) from Fmcg f join f.categories category
          where lower(category) = lower(:category) and f.productId in :ids
          """)
  Page<Fmcg> byCategoryAmong(
      @Param("category") String category, @Param("ids") Collection<String> ids, Pageable pageable);

  @Query(
      """
      select count(distinct f) from Fmcg f join f.categories category
      where lower(category) = lower(:category) and f.productId in :ids
      """)
  long countByCategoryAmong(
      @Param("category") String category, @Param("ids") Collection<String> ids);

  @Query(
      """
      select count(distinct f) from Fmcg f join f.categories category
      where lower(category) = lower(:category) and f.pictured = true and f.productId in :ids
      """)
  long countPicturedByCategoryAmong(
      @Param("category") String category, @Param("ids") Collection<String> ids);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select f from Fmcg f where f.productId = :id")
  Optional<Fmcg> lockById(@Param("id") String id);
}
