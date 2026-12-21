package in.medmate.pharmacy.persistence.catalog;

import in.medmate.pharmacy.domain.catalog.Drug;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DrugRepository extends JpaRepository<Drug, String> {

  String WHERE =
      """
      where (:hasText = false
          or lower(d.productId) = :exact
          or lower(d.productName) like :contains escape '\\'
          or lower(coalesce(d.displayName, '')) like :contains escape '\\'
          or lower(coalesce(d.marketerName, '')) like :contains escape '\\'
          or lower(coalesce(d.productForm, '')) like :prefix escape '\\'
          or lower(coalesce(d.medicineType, '')) like :prefix escape '\\')
        and (:display = 'any'
          or (:display = 'missing' and d.displayName is null)
          or (:display = 'present' and d.displayName is not null))
        and (:prescription = 'any'
          or (:prescription = 'yes' and d.prescriptionRequired = true)
          or (:prescription = 'no' and d.prescriptionRequired = false))
        and (:formLike is null
          or lower(coalesce(d.productForm, '')) like :formLike escape '\\')
        and (:typeLike is null
          or lower(coalesce(d.medicineType, '')) like :typeLike escape '\\')
        and (:marketerLike is null
          or lower(coalesce(d.marketerName, '')) like :marketerLike escape '\\')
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
            select segment from drug_categories
            union all
            select segment from otc_fmcg_categories
          ) labels
          group by lower(segment)
          order by lower(min(segment)), min(segment)
          """,
      nativeQuery = true)
  List<String> categoryLabels();
}
